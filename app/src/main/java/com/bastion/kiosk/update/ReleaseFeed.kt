package com.bastion.kiosk.update

import org.json.JSONException
import org.json.JSONObject

/** A published release that passed every rule in 004 data-model.md "Release". */
data class Release(val version: AppVersion, val notes: String, val apkUrl: String, val sha256Url: String)

/** Parses GitHub's `/releases/latest` (contracts/release-feed.md "Fields read"). Pure. */
object ReleaseFeed {
    const val MAX_NOTES = 4_000

    /** The release, or null if the response is not a valid, installable release. */
    fun parse(json: String): Release? = try {
        parseOrThrow(JSONObject(json))
    } catch (_: JSONException) {
        null
    }

    private fun parseOrThrow(o: JSONObject): Release? {
        if (o.optBoolean("draft", false) || o.optBoolean("prerelease", false)) return null
        val version = AppVersion.parse(o.optString("tag_name", "")) ?: return null
        val notes = if (o.isNull("body")) "" else o.optString("body", "").take(MAX_NOTES)

        val assets = o.optJSONArray("assets") ?: return null
        val byName = (0 until assets.length()).mapNotNull { i ->
            val a = assets.optJSONObject(i) ?: return@mapNotNull null
            a.optString("name", "") to a.optString("browser_download_url", "")
        }
        val apks = byName.filter { it.first.endsWith(".apk") }
        if (apks.size != 1) return null
        val (apkName, apkUrl) = apks.single()
        val sha256Url = byName.firstOrNull { it.first == "$apkName.sha256" }?.second ?: return null
        if (!apkUrl.startsWith("https://") || !sha256Url.startsWith("https://")) return null

        return Release(version, notes, apkUrl, sha256Url)
    }
}
