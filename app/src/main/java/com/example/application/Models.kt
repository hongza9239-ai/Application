package com.example.application

/** หนึ่งแถวในชีต */
data class CatalogEntry(
    val name: String,
    val pkg: String,
    val repo: String,
    val category: String,
    val description: String,
    val iconUrl: String,
    val apkUrl: String,
    val version: String,
    val screenshots: List<String> = emptyList(),
)

/** ข้อมูลเวอร์ชันล่าสุด (ได้จาก GitHub Release) */
data class ReleaseInfo(
    val version: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val sha256: String?,
    val notes: String,
    val published: String,
    /** เวลาเต็มที่ไฟล์ .apk ถูกอัปโหลดขึ้น Release (ISO 8601) ใช้เทียบกับเวลาที่ติดตั้งในเครื่อง */
    val publishedAt: String = "",
)

enum class Status { NOT_INSTALLED, INSTALLED, UPDATE }

data class StoreApp(
    val entry: CatalogEntry,
    val release: ReleaseInfo?,
    val installed: String?,
    val installedAt: Long = 0L,
) {
    val status: Status
        get() = when {
            installed == null -> Status.NOT_INSTALLED
            release != null && Versions.needsUpdate(release, installed, installedAt) -> Status.UPDATE
            else -> Status.INSTALLED
        }
}

/** สถานะระหว่างดาวน์โหลด/ติดตั้งของแต่ละแอป */
sealed interface Dl {
    data class Progress(val pct: Int) : Dl
    object Verifying : Dl
    object Installing : Dl
    data class Failed(val message: String) : Dl
}

sealed interface Route {
    data class Detail(val pkg: String) : Route
    data class Category(val name: String) : Route
    object Search : Route
    object Updates : Route
}
