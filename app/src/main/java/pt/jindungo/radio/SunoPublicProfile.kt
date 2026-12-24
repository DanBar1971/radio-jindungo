package pt.jindungo.radio

import org.json.JSONObject
import org.json.JSONArray
import java.net.URI
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

/**
 * Experimental read-only adapter for the anonymous public profile response.
 * Undocumented by Suno. No authentication, redirects, audio URLs, extraction
 * of private tracks, browser impersonation, or retry on access refusal.
 * Reference: github-readme-suno-cards (MIT), profile.ts / playlist.ts.
 */
object SunoPublicProfile {
    private const val BASE = "https://studio-api-prod.suno.com"
    private const val MAX_PAGES = 200
    private const val MAX_TRACKS = 10000
    private const val MAX_BYTES = 4000000
    data class Result(val entries: List<PublicCatalog.Entry>, val avatar: String?)
    data class Progress(val entries: List<PublicCatalog.Entry>, val avatar: String?, val loaded: Int, val total: Int)
    private fun text(o: JSONObject, k: String): String? =
        if(o.isNull(k)) null else o.optString(k).trim().takeIf { it.isNotEmpty() }
    private fun objects(a: JSONArray): List<JSONObject> =
        (0 until a.length()).mapNotNull { a.optJSONObject(it) }
    private fun artist(s: String): String =
        requireNotNull(RadioPreferences.artistHandle(s)).also { require(it != "@." && it != "@..") }
    private fun public(o: JSONObject): Boolean = o.opt("is_public") == true &&
        !o.optBoolean("is_hidden") && !o.optBoolean("is_trashed")
    private fun image(o: JSONObject, vararg fields: String): String? =
        fields.firstNotNullOfOrNull { key -> text(o,key)?.let(PublicCatalog::httpsUrl) }
    internal fun track(o: JSONObject, expected: String? = null): PublicCatalog.Track? {
        if(!public(o) || text(o,"status") != "complete") return null
        val id = text(o,"id") ?: return null
        if(SunoEmbed.url(id) == null) return null
        val handle = text(o,"handle")?.let(RadioPreferences::artistHandle) ?: return null
        if(expected != null && !handle.equals(expected,true)) return null
        val title = text(o,"title") ?: return null
        return PublicCatalog.Track(id,title,handle,null,image(o,"image_large_url","image_url"))
    }

    private fun encode(s: String) = URLEncoder.encode(s,"UTF-8")
    private fun profileUrl(handle: String,page: Int) =
        BASE + "/api/profiles/" + encode(handle.removePrefix("@")) +
        "?clips_sort_by=created_at&playlists_sort_by=created_at&page=" + page

    private fun read(url: String): JSONObject {
        check(!Thread.currentThread().isInterrupted) { "Cancelled" }
        val c = URI(url).toURL().openConnection() as HttpsURLConnection
        try {
            c.connectTimeout = 8000; c.readTimeout = 12000
            c.instanceFollowRedirects = false; c.useCaches = false
            c.setRequestProperty("Accept","application/json")
            c.setRequestProperty("Cache-Control","no-cache")
            c.setRequestProperty("User-Agent","RadioJindungo/0.3.9 (+https://github.com/DanBar1971/radio-jindungo)")
            check(c.responseCode == 200) { "Public profile HTTP " + c.responseCode }
            val raw = c.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while(true) {
                    check(!Thread.currentThread().isInterrupted) { "Cancelled" }
                    val n = input.read(buf)
                    if(n < 0) break
                    check(out.size()+n <= MAX_BYTES) { "Response too large" }
                    out.write(buf,0,n)
                }
                out.toString("UTF-8")
            }
            return JSONObject(raw)
        } finally { c.disconnect() }
    }
    fun load(handle: String, section: Int, progress: (Progress)->Unit = {}): Result =
        load(handle,section,::read,{ Thread.sleep(250) },progress)

    internal fun load(handle: String,section: Int,fetch: (String)->JSONObject,pace: ()->Unit = {},progress: (Progress)->Unit = {}): Result {
        require(section in 0..2)
        val who = artist(handle)
        val first = fetch(profileUrl(who,1))
        fun verifyProfile(o: JSONObject,page: Int) {
            check(text(o,"handle")?.let(RadioPreferences::artistHandle)?.equals(who,true) == true) { "Profile mismatch" }
            check(o.optInt("current_page",page) == page) { "Page mismatch" }
        }
        verifyProfile(first,1)
        val avatar = image(first,"avatar_image_url")
        if(section == 1) return Result(emptyList(),avatar) // official album membership not established
        if(section == 2) {
            val lists = objects(first.getJSONArray("playlists")).filter(::public)
            val entries = lists.distinctBy { it.optString("id") }.mapNotNull { item ->
                val id = text(item,"id") ?: return@mapNotNull null
                if(SunoEmbed.url(id) == null) return@mapNotNull null
                val name = text(item,"name") ?: return@mapNotNull null
                val members = LinkedHashMap<String,PublicCatalog.Track>()
                var consumed = 0
                var complete = false
                for(page in 1..MAX_PAGES) {
                    pace()
                    val data = fetch(BASE + "/api/playlist/" + id + "?page=" + page)
                    check(text(data,"id") == id && public(data)) { "Playlist not public" }
                    check(data.optInt("current_page",page) == page) { "Playlist page mismatch" }
                    val rows = data.getJSONArray("playlist_clips")
                    val total = data.getInt("num_total_results")
                    check(total in 0..MAX_TRACKS)
                    objects(rows).sortedBy { it.optInt("relative_index",Int.MAX_VALUE) }
                        .mapNotNull { it.optJSONObject("clip")?.let { c -> track(c) } }
                        .forEach { members[it.id] = it }
                    consumed += rows.length()
                    if(consumed >= total) { complete = true; break }
                    check(rows.length()>0) { "Incomplete playlist" }
                }
                check(complete) { "Playlist pagination limit" }
                if(members.isEmpty()) null else PublicCatalog.Entry(id,name,who,image(item,"image_url") ?: members.values.first().cover,members.values.toList())
            }
            return Result(entries,avatar)
        }
        val songs = LinkedHashMap<String,PublicCatalog.Track>()
        val dates = HashMap<String,String>()
        fun entries() = songs.values.sortedByDescending { dates[it.id].orEmpty() }.map { PublicCatalog.Entry(it.id,it.title,it.artist,it.cover,listOf(it)) }
        val pageKeys = HashSet<String>()
        var consumed = 0
        for(page in 1..MAX_PAGES) {
            val data = if(page == 1) first else { pace(); fetch(profileUrl(who,page)) }
            verifyProfile(data,page)
            val total = data.getInt("num_total_clips")
            check(total in 0..MAX_TRACKS)
            val rows = data.getJSONArray("clips")
            val key = objects(rows).joinToString(",") { it.optString("id") }
            check(rows.length()==0 || pageKeys.add(key)) { "Repeated profile page" }
            objects(rows).forEach { row ->
                track(row,who)?.let { songs[it.id] = it; dates[it.id] = text(row,"created_at").orEmpty() }
            }
            consumed += rows.length()
            val snapshot = entries()
            progress(Progress(snapshot,avatar,consumed.coerceAtMost(total),total))
            if(consumed >= total) return Result(snapshot,avatar)
            check(rows.length()>0) { "Incomplete profile" }
        }
        error("Profile pagination limit reached")
    }
}
