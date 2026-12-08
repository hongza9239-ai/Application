package com.example.application

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.flow.MutableSharedFlow
import java.io.File

data class InstallResult(val pkg: String, val status: Int, val message: String)

/** ช่องส่งผลการติดตั้งจาก BroadcastReceiver ไปยัง ViewModel */
object InstallEvents {
    val flow = MutableSharedFlow<InstallResult>(extraBufferCapacity = 16)
    fun emit(r: InstallResult) {
        flow.tryEmit(r)
    }
}

object Installer {
    fun canInstall(c: Context): Boolean = c.packageManager.canRequestPackageInstalls()

    /** เปิดหน้าตั้งค่า "ติดตั้งแอปที่ไม่รู้จัก" ของแอปนี้ */
    fun openPermissionSettings(c: Context) {
        val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
    }

    /** ส่งไฟล์ APK เข้า PackageInstaller (ระบบจะขึ้นหน้ายืนยันของ Android เอง) */
    fun install(c: Context, pkg: String, apk: File) {
        val installer = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        // บังคับให้ APK ต้องเป็นแพ็กเกจนี้เท่านั้น กันไฟล์ผิดตัว
        params.setAppPackageName(pkg)
        if (Build.VERSION.SDK_INT >= 31) {
            // Android 12+: ถ้าเป็นการอัปเดตแอปที่สโตร์นี้เคยติดตั้งเอง อาจข้ามหน้ายืนยันได้ (ขึ้นกับยี่ห้อเครื่อง)
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val intent = Intent(c, InstallReceiver::class.java)
            var flags = PendingIntent.FLAG_UPDATE_CURRENT
            if (Build.VERSION.SDK_INT >= 31) flags = flags or PendingIntent.FLAG_MUTABLE
            val pending = PendingIntent.getBroadcast(c, id, intent, flags)
            session.commit(pending.intentSender)
        }
    }

    fun explain(status: Int, msg: String): String = when (status) {
        PackageInstaller.STATUS_FAILURE_CONFLICT ->
            "ติดตั้งไม่ได้: ลายเซ็นไม่ตรงกับแอปที่ติดตั้งอยู่ (ต้องใช้ keystore เดิม หรือลบแอปเดิมก่อน)"
        PackageInstaller.STATUS_FAILURE_STORAGE -> "พื้นที่เก็บข้อมูลไม่พอ"
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "แอปนี้ใช้กับเครื่องนี้ไม่ได้"
        PackageInstaller.STATUS_FAILURE_INVALID -> "ไฟล์ APK ไม่ถูกต้อง หรือ package ในชีตไม่ตรงกับ APK"
        PackageInstaller.STATUS_FAILURE_BLOCKED -> "ถูกระบบบล็อก (เครื่อง Huawei อาจมีตัวตรวจสอบความปลอดภัย)"
        else -> "ติดตั้งไม่สำเร็จ: $msg"
    }
}

@Suppress("DEPRECATION")
private fun Intent.confirmIntent(): Intent? =
    if (Build.VERSION.SDK_INT >= 33) {
        getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
    } else {
        getParcelableExtra(Intent.EXTRA_INTENT)
    }

/** รับผลจาก PackageInstaller */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val pkg = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME) ?: ""
        val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirm = intent.confirmIntent()
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(confirm)
            }
        } else {
            InstallEvents.emit(InstallResult(pkg, status, msg))
        }
    }
}
