package com.example.application

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

object Versions {
    fun clean(v: String): String = v.trim().removePrefix("v").removePrefix("V")

    private fun parts(v: String): List<Int> =
        clean(v).substringBefore('-').substringBefore('+').split('.').map { p ->
            p.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }

    /** true ถ้า latest ใหม่กว่า installed (เทียบเป็นตัวเลขทีละส่วน เช่น 1.10.0 > 1.9.0) */
    fun isNewer(latest: String, installed: String): Boolean {
        val a = parts(latest)
        val b = parts(installed)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}

object Csv {
    /** อ่าน CSV รองรับเครื่องหมายคำพูด ลูกน้ำและขึ้นบรรทัดใหม่ในช่อง */
    fun parse(text: String): List<List<String>> {
        val s = text.removePrefix("﻿")
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val sb = StringBuilder()
        var quoted = false
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < s.length && s[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        quoted = false
                    }
                } else {
                    sb.append(c)
                }
            } else {
                when (c) {
                    '"' -> quoted = true
                    ',' -> {
                        row.add(sb.toString())
                        sb.clear()
                    }
                    '\n' -> {
                        row.add(sb.toString())
                        sb.clear()
                        rows.add(row)
                        row = mutableListOf()
                    }
                    '\r' -> {}
                    else -> sb.append(c)
                }
            }
            i++
        }
        if (sb.isNotEmpty() || row.isNotEmpty()) {
            row.add(sb.toString())
            rows.add(row)
        }
        return rows
    }

    /** รับได้ทั้ง owner/repo, https://github.com/owner/repo, .../Photo.git, .../releases ฯลฯ */
    fun normalizeRepo(raw: String): String {
        val s = raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
        val parts = s.split('/').filter { it.isNotBlank() }
        if (parts.size < 2) return ""
        return parts[0] + "/" + parts[1].removeSuffix(".git")
    }

    private val driveId = Regex("(?:/d/|[?&]id=)([A-Za-z0-9_-]{20,})")

    /** แปลงลิงก์แชร์ของ Google Drive เป็นลิงก์รูปตรง ๆ (ลิงก์อื่นใช้ตามเดิม) */
    fun imageUrl(raw: String): String {
        val u = raw.trim()
        if (u.contains("drive.google.com")) {
            val id = driveId.find(u)?.groupValues?.get(1)
            if (id != null) return "https://lh3.googleusercontent.com/d/$id"
        }
        return u
    }

    /** แปลงเป็นรายการแอป อ่านตามชื่อหัวคอลัมน์ (ลำดับคอลัมน์สลับได้) */
    fun entries(text: String): List<CatalogEntry> {
        val rows = parse(text).filter { r -> r.any { it.isNotBlank() } }
        if (rows.isEmpty()) return emptyList()
        val head = rows[0].map { it.trim().lowercase() }
        return rows.drop(1).mapNotNull { r ->
            fun g(name: String): String {
                val i = head.indexOf(name)
                return if (i >= 0 && i < r.size) r[i].trim() else ""
            }
            val pkg = g("package")
            if (pkg.isBlank()) {
                null
            } else {
                CatalogEntry(
                    name = g("name").ifBlank { pkg },
                    pkg = pkg,
                    repo = normalizeRepo(g("repo")),
                    category = g("category").ifBlank { "Other" },
                    description = g("description"),
                    iconUrl = imageUrl(g("icon_url")),
                    apkUrl = g("apk_url"),
                    version = g("version"),
                    // หลายรูปคั่นด้วยเครื่องหมาย | หรือเว้นวรรค/ขึ้นบรรทัดใหม่
                    screenshots = g("screenshots").split(Regex("[\\s|]+"))
                        .map { imageUrl(it) }
                        .filter { it.startsWith("http") },
                )
            }
        }.distinctBy { it.pkg }
    }
}

object Net {
    private fun open(url: String, readTimeoutMs: Int): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = readTimeoutMs
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "ApplicationStore/1.0")
        return c
    }

    fun getText(url: String, headers: Map<String, String> = emptyMap()): String {
        val c = open(url, 20_000)
        try {
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    fun download(url: String, dest: File, fallbackTotal: Long, onProgress: (Int) -> Unit) {
        val c = open(url, 30_000)
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
            val total = if (c.contentLengthLong > 0) c.contentLengthLong else fallbackTotal
            c.inputStream.use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var read = 0L
                    var last = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        read += n
                        if (total > 0) {
                            val p = ((read * 100) / total).toInt().coerceIn(0, 100)
                            if (p != last) {
                                last = p
                                onProgress(p)
                            }
                        }
                    }
                }
            }
        } finally {
            c.disconnect()
        }
    }

    fun onWifi(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}

object Sha {
    fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}

/**
 * จำไว้ว่าเพิ่งติดตั้ง Release เวอร์ชันไหนสำเร็จ
 * ถ้า versionName ที่อยู่ใน APK ต่ำกว่าเลขแท็กบน GitHub (เช่นลืมแก้เลขในโค้ด) จะไม่ขึ้นให้อัปเดตซ้ำวนไปเรื่อย ๆ
 * จนกว่าจะมีการติดตั้งใหม่ (versionCode เปลี่ยน)
 */
object InstalledVersions {
    private fun prefs(c: Context) = c.getSharedPreferences("installed_ack", Context.MODE_PRIVATE)

    @Suppress("DEPRECATION")
    private fun codeOf(c: Context, pkg: String): Long? = try {
        val i = c.packageManager.getPackageInfo(pkg, 0)
        if (android.os.Build.VERSION.SDK_INT >= 28) i.longVersionCode else i.versionCode.toLong()
    } catch (e: Exception) {
        null
    }

    /** เรียกก่อนเริ่มติดตั้ง */
    fun markPending(c: Context, pkg: String, tag: String) {
        prefs(c).edit().putString("pending_$pkg", tag + "|" + (codeOf(c, pkg) ?: -1L)).apply()
    }

    /** เรียกเมื่อยกเลิก/ล้มเหลว */
    fun clearPending(c: Context, pkg: String) {
        prefs(c).edit().remove("pending_$pkg").apply()
    }

    /** เวอร์ชันที่ใช้เทียบกับ Release: null ถ้าไม่ได้ติดตั้ง */
    @Suppress("DEPRECATION")
    fun effective(c: Context, pkg: String): String? {
        val name = try {
            c.packageManager.getPackageInfo(pkg, 0).versionName ?: ""
        } catch (e: Exception) {
            return null
        }
        val code = codeOf(c, pkg) ?: return name
        val p = prefs(c)
        p.getString("pending_$pkg", null)?.split("|")?.let { s ->
            if (s.size == 2 && s[1].toLongOrNull() != code) {
                // versionCode เปลี่ยนไปแล้ว = การติดตั้งที่รอไว้สำเร็จ (รวมถึงกรณีสโตร์อัปเดตตัวเองแล้วรีสตาร์ต)
                p.edit().putString("ack_$pkg", s[0] + "|" + code).remove("pending_$pkg").apply()
            }
        }
        val ack = p.getString("ack_$pkg", null)?.split("|")
        if (ack != null && ack.size == 2 && ack[1].toLongOrNull() == code && Versions.isNewer(ack[0], name)) {
            return ack[0]
        }
        return name
    }
}
