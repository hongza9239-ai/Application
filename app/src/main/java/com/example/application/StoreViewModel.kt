package com.example.application

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException

class StoreViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx: Context = app.applicationContext
    private val prefs = ctx.getSharedPreferences("store", Context.MODE_PRIVATE)

    val selfPkg: String = ctx.packageName

    // ---- สถานะหน้าจอ ----
    var tab by mutableIntStateOf(0)
    var resumeTick by mutableIntStateOf(0)
    /** รายการอัปเดตที่ผู้ใช้กด "ไว้ก่อน" ไปแล้วในรอบนี้ (ไม่เด้งซ้ำจนกว่ารายการจะเปลี่ยน) */
    var seenUpdateSig by mutableStateOf("")
    /** กด "ปิด" ตอนอัปเดตตัวสโตร์ไม่สำเร็จ (กันค้างหน้าจอ) */
    var selfSnoozed by mutableStateOf(false)
    val stack = mutableStateListOf<Route>()

    // ---- ข้อมูล ----
    val entries = MutableStateFlow<List<CatalogEntry>>(emptyList())
    val releases = MutableStateFlow<Map<String, ReleaseInfo>>(emptyMap())
    val installed = MutableStateFlow<Map<String, String>>(emptyMap())
    val installedAt = MutableStateFlow<Map<String, Long>>(emptyMap())
    val downloads = MutableStateFlow<Map<String, Dl>>(emptyMap())
    val releaseErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val loading = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)
    val lastSync = MutableStateFlow(prefs.getLong("last_sync", 0L))
    val wifiOnly = MutableStateFlow(prefs.getBoolean("wifi_only", true))
    val forceSelfUpdate = MutableStateFlow(prefs.getBoolean("force_self", true))
    val catalogUrl = MutableStateFlow(
        prefs.getString("catalog_url", null)?.takeIf { it.isNotBlank() } ?: BuildConfig.CATALOG_URL,
    )

    val apps: StateFlow<List<StoreApp>> =
        combine(entries, releases, installed, installedAt) { e, r, i, t ->
            e.map { StoreApp(it, r[it.pkg], i[it.pkg], t[it.pkg] ?: 0L) }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        prefs.getString("csv", null)?.let { entries.value = Csv.entries(it) }
        prefs.getString("releases", null)?.let { releases.value = GitHub.releasesFromJson(it) }
        refreshInstalled()
        viewModelScope.launch { InstallEvents.flow.collect { onInstallResult(it) } }
        val stale = System.currentTimeMillis() - lastSync.value > 30 * 60 * 1000L
        if (catalogUrl.value.isNotBlank() && stale) refresh()
    }

    fun back() {
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
    }

    // ---- ตั้งค่า ----
    fun setWifiOnly(v: Boolean) {
        wifiOnly.value = v
        prefs.edit().putBoolean("wifi_only", v).apply()
    }

    fun setForceSelfUpdate(v: Boolean) {
        forceSelfUpdate.value = v
        prefs.edit().putBoolean("force_self", v).apply()
    }

    fun saveCatalogUrl(u: String) {
        val url = u.trim()
        prefs.edit().putString("catalog_url", url).apply()
        catalogUrl.value = url.ifBlank { BuildConfig.CATALOG_URL }
        refresh()
    }

    // ---- โหลดรายการ ----
    private fun fetchRelease(e: CatalogEntry): Result<ReleaseInfo?> = runCatching {
        if (e.repo.isNotBlank()) {
            GitHub.latest(e.repo)
        } else if (e.apkUrl.isNotBlank() && e.version.isNotBlank()) {
            // ไม่ใช่ GitHub: ใช้ลิงก์และเวอร์ชันที่กรอกในชีตตรง ๆ
            ReleaseInfo(Versions.clean(e.version), e.apkUrl, 0L, null, "", "")
        } else {
            null
        }
    }

    private fun friendlyError(t: Throwable): String {
        val m = t.message ?: ""
        return when {
            m.contains("404") -> "ยังไม่มีเวอร์ชันให้ดาวน์โหลด"
            m.contains("403") || m.contains("429") -> "เซิร์ฟเวอร์จำกัดจำนวนครั้งการเรียก รอสักครู่แล้วดึงหน้าจอลงเพื่อรีเฟรชใหม่"
            else -> m.ifBlank { "โหลดข้อมูลไม่สำเร็จ" }
        }
    }

    fun refresh() {
        val url = catalogUrl.value.trim()
        if (url.isEmpty()) {
            message.value = "ยังไม่ได้ตั้งค่าลิงก์รายการแอป (ไปที่ Settings)"
            return
        }
        if (loading.value) return
        loading.value = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val csv = Net.getText(url)
                val list = Csv.entries(csv)
                if (list.isEmpty()) {
                    throw IOException("ไม่พบรายการแอป")
                }
                prefs.edit().putString("csv", csv).apply()
                entries.value = list
                refreshInstalled()

                val results = coroutineScope {
                    list.map { e -> async { e.pkg to fetchRelease(e) } }.awaitAll()
                }
                val merged = releases.value.toMutableMap()
                val errs = mutableMapOf<String, String>()
                var fails = 0
                var firstErr = ""
                for ((pkg, r) in results) {
                    r.onSuccess { rel ->
                        if (rel != null) {
                            merged[pkg] = rel
                        } else {
                            errs[pkg] = "ยังไม่มีไฟล์ให้ดาวน์โหลด"
                        }
                    }
                    r.onFailure {
                        fails++
                        val msg = friendlyError(it)
                        errs[pkg] = msg
                        if (firstErr.isEmpty()) firstErr = msg
                    }
                }
                releaseErrors.value = errs
                releases.value = merged
                val now = System.currentTimeMillis()
                lastSync.value = now
                prefs.edit()
                    .putString("releases", GitHub.releasesToJson(merged))
                    .putLong("last_sync", now)
                    .apply()
                message.value = if (fails == 0) {
                    "อัปเดตรายการแล้ว"
                } else {
                    "โหลดข้อมูลไม่ครบ $fails แอป ($firstErr) — ใช้ข้อมูลเดิมที่แคชไว้"
                }
            } catch (e: Exception) {
                message.value = "โหลดรายการไม่สำเร็จ: ${e.message}"
            } finally {
                loading.value = false
            }
        }
    }

    // ---- เช็กว่าแอปไหนติดตั้งอยู่ ----
    @Suppress("DEPRECATION")
    fun refreshInstalled() {
        val infos = entries.value.mapNotNull { e ->
            InstalledVersions.info(ctx, e.pkg)?.let { e.pkg to it }
        }.toMap()
        installedAt.value = infos.mapValues { it.value.second }
        installed.value = infos.mapValues { it.value.first }
    }

    // ---- ดาวน์โหลด + ติดตั้ง ----
    private fun setDl(pkg: String, s: Dl) = downloads.update { it + (pkg to s) }
    private fun clearDl(pkg: String) = downloads.update { it - pkg }

    private fun preflight(): Boolean {
        if (!Installer.canInstall(ctx)) {
            Installer.openPermissionSettings(ctx)
            message.value = "เปิดสิทธิ์ 'ติดตั้งแอปที่ไม่รู้จัก' ให้แอปนี้ แล้วกดอีกครั้ง"
            return false
        }
        if (wifiOnly.value && !Net.onWifi(ctx)) {
            message.value = "ตั้งไว้ให้โหลดผ่าน Wi-Fi เท่านั้น (เปลี่ยนได้ที่ Settings)"
            return false
        }
        return true
    }

    fun install(a: StoreApp) {
        if (!preflight()) return
        viewModelScope.launch(Dispatchers.IO) { runInstall(a) }
    }

    fun updateAll() {
        val todo = apps.value.filter { it.status == Status.UPDATE }
        if (todo.isEmpty() || !preflight()) return
        message.value = "เริ่มอัปเดต ${todo.size} แอป ทีละตัว"
        viewModelScope.launch(Dispatchers.IO) {
            for (a in todo) {
                runInstall(a)
                // รอจนผู้ใช้ยืนยันเสร็จหรือเกิดข้อผิดพลาด ก่อนทำตัวถัดไป
                withTimeoutOrNull(5 * 60_000L) {
                    while (true) {
                        val s = downloads.value[a.entry.pkg]
                        if (s == null || s is Dl.Failed) break
                        delay(500)
                    }
                }
            }
        }
    }

    private fun runInstall(a: StoreApp) {
        val rel = a.release ?: return
        val pkg = a.entry.pkg
        val cur = downloads.value[pkg]
        if (cur is Dl.Progress || cur is Dl.Verifying || cur is Dl.Installing) return
        try {
            setDl(pkg, Dl.Progress(0))
            val f = File(ctx.cacheDir, "apks/$pkg.apk")
            f.parentFile?.mkdirs()
            Net.download(rel.apkUrl, f, rel.sizeBytes) { setDl(pkg, Dl.Progress(it)) }
            setDl(pkg, Dl.Verifying)
            val want = rel.sha256
            if (want != null && !Sha.sha256(f).equals(want, ignoreCase = true)) {
                f.delete()
                throw IOException("ไฟล์ที่ดาวน์โหลดไม่ผ่านการตรวจสอบ")
            }
            setDl(pkg, Dl.Installing)
            Installer.install(ctx, pkg, f)
        } catch (e: Exception) {
            setDl(pkg, Dl.Failed(e.message ?: e.javaClass.simpleName))
            message.value = "ติดตั้งไม่สำเร็จ: ${e.message}"
        }
    }

    private fun onInstallResult(r: InstallResult) {
        val pkg = r.pkg
        when (r.status) {
            PackageInstaller.STATUS_SUCCESS -> {
                clearDl(pkg)
                File(ctx.cacheDir, "apks/$pkg.apk").delete()
                refreshInstalled()
                message.value = "ติดตั้งสำเร็จ"
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                clearDl(pkg)
                message.value = "ยกเลิกการติดตั้ง"
            }
            else -> {
                setDl(pkg, Dl.Failed(r.message))
                message.value = Installer.explain(r.status, r.message)
            }
        }
    }

    fun open(pkg: String) {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
        if (i != null) {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        } else {
            message.value = "เปิดแอปนี้ไม่ได้"
        }
    }

    fun uninstall(pkg: String) {
        val i = Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg"))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }
}
