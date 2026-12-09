package com.example.application

import org.json.JSONObject

/** ถาม GitHub ว่า repo ไหนมี Release ล่าสุดเวอร์ชันอะไร และไฟล์ .apk อยู่ที่ไหน */
object GitHub {
    // org.json บน Android คืนค่า "null" เป็นข้อความ ต้องเช็ก isNull ก่อน
    private fun JSONObject.str(k: String): String = if (isNull(k)) "" else optString(k, "")

    fun latest(repo: String): ReleaseInfo? {
        val body = Net.getText(
            "https://api.github.com/repos/$repo/releases/latest",
            mapOf(
                "Accept" to "application/vnd.github+json",
                "X-GitHub-Api-Version" to "2022-11-28",
            ),
        )
        val j = JSONObject(body)
        val assets = j.optJSONArray("assets") ?: return null
        var pick: JSONObject? = null
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.str("name").endsWith(".apk", ignoreCase = true)) {
                pick = a
                break
            }
        }
        val p = pick ?: return null
        val digest = p.str("digest") // GitHub ใส่ให้ในรูป "sha256:xxxx" ถ้ามี
        return ReleaseInfo(
            version = Versions.clean(j.str("tag_name")),
            apkUrl = p.str("browser_download_url"),
            sizeBytes = p.optLong("size", 0L),
            sha256 = if (digest.startsWith("sha256:")) digest.removePrefix("sha256:") else null,
            notes = j.str("body"),
            published = j.str("published_at").take(10),
            publishedAt = p.str("updated_at").ifBlank { j.str("published_at") },
        )
    }

    fun releasesToJson(m: Map<String, ReleaseInfo>): String {
        val o = JSONObject()
        m.forEach { (k, r) ->
            o.put(
                k,
                JSONObject()
                    .put("version", r.version)
                    .put("apkUrl", r.apkUrl)
                    .put("size", r.sizeBytes)
                    .put("sha256", r.sha256 ?: "")
                    .put("notes", r.notes)
                    .put("published", r.published)
                    .put("publishedAt", r.publishedAt),
            )
        }
        return o.toString()
    }

    fun releasesFromJson(s: String): Map<String, ReleaseInfo> = try {
        val o = JSONObject(s)
        val out = HashMap<String, ReleaseInfo>()
        o.keys().forEach { k ->
            val r = o.getJSONObject(k)
            out[k] = ReleaseInfo(
                version = r.str("version"),
                apkUrl = r.str("apkUrl"),
                sizeBytes = r.optLong("size", 0L),
                sha256 = r.str("sha256").ifBlank { null },
                notes = r.str("notes"),
                published = r.str("published"),
                publishedAt = r.str("publishedAt"),
            )
        }
        out
    } catch (e: Exception) {
        emptyMap()
    }
}
