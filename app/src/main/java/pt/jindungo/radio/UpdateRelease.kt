package pt.jindungo.radio

import org.json.JSONObject

/** Only official, explicitly published releases from this project's repository. */
object UpdateRelease {
    const val API = "https://api.github.com/repos/DanBar1971/radio-jindungo/releases/latest"
    private const val PREFIX = "https://github.com/DanBar1971/radio-jindungo/releases/download/"
    const val MAX_APK = 150L * 1024 * 1024
    private val versionPattern = Regex("v?([0-9]{1,6})[.]([0-9]{1,6})[.]([0-9]{1,6})")
    data class Candidate(val version: String, val url: String, val sha256: String, val bytes: Long, val notes: String)
    fun versionParts(version: String): List<Int>? =
        versionPattern.matchEntire(version)?.groupValues?.drop(1)?.map { it.toInt() }
    fun newer(candidate: String, installed: String): Boolean {
        val a = versionParts(candidate) ?: return false
        val b = versionParts(installed) ?: return false
        for(i in a.indices) if(a[i] != b[i]) return a[i] > b[i]
        return false
    }
    fun parse(json: JSONObject, installed: String): Candidate? {
        check(!json.optBoolean("draft") && !json.optBoolean("prerelease"))
        val tag = json.getString("tag_name")
        check(versionParts(tag) != null)
        if(!newer(tag,installed)) return null
        val version = tag.removePrefix("v")
        val name = "RadioJindungo-" + version + ".apk"
        val expectedUrl = PREFIX + tag + "/" + name
        val assets = json.getJSONArray("assets")
        val matches = (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }
            .filter { it.optString("name") == name && it.optString("state") == "uploaded" }
        check(matches.size == 1) { "Release APK missing or ambiguous" }
        val asset = matches.single()
        check(asset.getString("browser_download_url") == expectedUrl)
        val digest = asset.getString("digest")
        check(Regex("sha256:[a-fA-F0-9]{64}").matches(digest))
        val bytes = asset.getLong("size")
        check(bytes in 1..MAX_APK)
        return Candidate(version,expectedUrl,digest.removePrefix("sha256:").lowercase(),bytes,json.optString("body").take(2500))
    }
}
