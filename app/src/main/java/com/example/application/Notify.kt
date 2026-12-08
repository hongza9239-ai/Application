package com.example.application

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** แจ้งเตือนของระบบ: "มี N แอปมีอัปเดต" */
object Notify {
    private const val CHANNEL = "updates"
    private const val ID = 1001

    fun canPost(c: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun ensureChannel(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
    }

    fun show(c: Context, names: List<String>) {
        if (!canPost(c)) return
        ensureChannel(c)
        val open = PendingIntent.getActivity(
            c,
            0,
            Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("มี ${names.size} แอปมีอัปเดต")
            .setContentText(names.joinToString(", "))
            .setStyle(NotificationCompat.BigTextStyle().bigText(names.joinToString("\n")))
            .setNumber(names.size)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(c).notify(ID, n)
        } catch (e: SecurityException) {
            // ผู้ใช้ปิดสิทธิ์แจ้งเตือนไว้
        }
    }

    fun clear(c: Context) {
        NotificationManagerCompat.from(c).cancel(ID)
    }

    /** เช็กอัปเดตเบื้องหลังทุก 6 ชั่วโมง (ต้องมีเน็ต) */
    fun schedule(c: Context) {
        val req = PeriodicWorkRequestBuilder<UpdateWorker>(6, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(c).enqueueUniquePeriodicWork("update-check", ExistingPeriodicWorkPolicy.KEEP, req)
    }
}

class UpdateWorker(private val ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    @Suppress("DEPRECATION")
    override suspend fun doWork(): Result {
        val prefs = ctx.getSharedPreferences("store", Context.MODE_PRIVATE)
        val url = prefs.getString("catalog_url", null)?.takeIf { it.isNotBlank() } ?: BuildConfig.CATALOG_URL
        if (url.isBlank()) return Result.success()
        return try {
            val csv = Net.getText(url)
            val entries = Csv.entries(csv)
            if (entries.isEmpty()) return Result.success()
            val merged = prefs.getString("releases", null)?.let { GitHub.releasesFromJson(it) }.orEmpty().toMutableMap()
            for (e in entries) {
                val rel = try {
                    if (e.repo.isNotBlank()) GitHub.latest(e.repo) else null
                } catch (ex: Exception) {
                    null
                }
                if (rel != null) merged[e.pkg] = rel
            }
            prefs.edit()
                .putString("csv", csv)
                .putString("releases", GitHub.releasesToJson(merged))
                .putLong("last_sync", System.currentTimeMillis())
                .apply()

            val pm = ctx.packageManager
            val ups = entries.mapNotNull { e ->
                val inst = try {
                    pm.getPackageInfo(e.pkg, 0).versionName ?: ""
                } catch (ex: Exception) {
                    return@mapNotNull null
                }
                val rel = merged[e.pkg] ?: return@mapNotNull null
                if (Versions.isNewer(rel.version, inst)) e.name to rel.version else null
            }
            val sig = ups.joinToString(",") { it.first + ":" + it.second }
            if (ups.isEmpty()) {
                Notify.clear(ctx)
                prefs.edit().putString("notified_sig", "").apply()
            } else if (sig != prefs.getString("notified_sig", "")) {
                // แจ้งใหม่เฉพาะเมื่อรายการอัปเดตเปลี่ยน ไม่เด้งซ้ำทุก 6 ชั่วโมง
                Notify.show(ctx, ups.map { it.first })
                prefs.edit().putString("notified_sig", sig).apply()
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
