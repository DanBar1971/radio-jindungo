package pt.jindungo.radio

import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

/**
 * Radio Jindungo provider contract, NOT a Suno endpoint.
 * Only use a provider authorized to serve its catalog and media to this player.
 * No Suno login, cookies, credentials, guessed CDN addresses or page redirects.
 */
object PublicCatalog {
    data class Track(val id: String, val title: String, val artist: String, val audio: String?, val cover: String?)
    data class Entry(val id: String, val title: String, val artist: String, val cover: String?, val tracks: List<Track>)
    data class Page(val entries: List<Entry>, val next: String?)
    private const val MAX_BYTES = 2_000_000
    private const val MAX_PAGES = 100
    private const val MAX_ENTRIES = 10000

    fun httpsUrl(value: String): String? = runCatching {
        val u = URI(value)
        if (u.scheme == "https" && !u.host.isNullOrBlank() && u.userInfo == null &&
            u.fragment == null && (u.port == -1 || u.port == 443)) value else null
    }.getOrNull()

    fun endpoint(value: String): String? {
        val valid = httpsUrl(value.trim()) ?: return null
        val uri = URI(valid)
        return valid.takeIf { uri.rawQuery == null && !uri.host.equals("suno.com",true) && !uri.host.equals("www.suno.com",true) }
    }

    private fun mediaUrl(value: String): String? {
        val valid = httpsUrl(value) ?: return null
        val u = URI(valid)
        // Do not mistake ordinary web song/profile links for playable media.
        if (u.host.equals("suno.com", true) || u.host.equals("www.suno.com", true)) return null
        return valid
    }
    private fun nonempty(o: JSONObject, field: String): String? =
        o.optString(field).trim().takeIf { it.isNotEmpty() }

    private fun parseTrack(o: JSONObject, metadataOnly: Boolean): Track? {
        if (o.optString("visibility") != "public") return null
        val id = nonempty(o,"id") ?: return null
        val title = nonempty(o,"title") ?: return null
        val artist = nonempty(o,"artist") ?: return null
        val audio = if(metadataOnly) null else mediaUrl(o.optString("audio_url")) ?: return null
        return Track(id,title,artist,audio,mediaUrl(o.optString("cover_url")))
    }

    fun parsePage(json: String, section: Int, metadataOnly: Boolean = false): Page {
        require(section in 0..2)
        val root = JSONObject(json)
        require(root.getInt("schema") == 1)
        val rows = root.getJSONArray("items")
        val entries = (0 until rows.length()).mapNotNull { i ->
            val o = rows.getJSONObject(i)
            if(section == 0) parseTrack(o,metadataOnly)?.let { Entry(it.id,it.title,it.artist,it.cover,listOf(it)) }
            else {
                if(o.optString("visibility") != "public") return@mapNotNull null
                val id = nonempty(o,"id") ?: return@mapNotNull null
                val title = nonempty(o,"title") ?: return@mapNotNull null
                val artist = nonempty(o,"artist") ?: return@mapNotNull null
                val members = o.getJSONArray("tracks")
                val tracks = (0 until members.length()).mapNotNull { parseTrack(members.getJSONObject(it),metadataOnly) }.distinctBy { it.id }
                if(tracks.isEmpty()) null else Entry(id,title,artist,mediaUrl(o.optString("cover_url")) ?: tracks.first().cover,tracks)
            }
        }
        val next = if(root.isNull("next_cursor")) null else root.optString("next_cursor").takeIf { it.isNotBlank() }
        return Page(entries,next)
    }

    fun load(provider: String, handle: String, section: Int): List<Entry> {
        val endpoint = endpoint(provider) ?: error("No authorized catalog configured")
        val artist = RadioPreferences.artistHandle(handle) ?: error("Invalid artist")
        val type = listOf("songs","albums","playlists")[section]
        val output = LinkedHashMap<String,Entry>()
        val cursors = HashSet<String>()
        var cursor: String? = null
        fun enc(value: String) = URLEncoder.encode(value,"UTF-8")
        repeat(MAX_PAGES) {
            if(Thread.currentThread().isInterrupted) error("Cancelled")
            val url = endpoint + "?artist=" + enc(artist) + "&section=" + type + (cursor?.let { "&cursor=" + enc(it) } ?: "")
            val conn = URI(url).toURL().openConnection() as HttpsURLConnection
            val page = try {
                conn.connectTimeout = 8000; conn.readTimeout = 12000
                conn.instanceFollowRedirects = false
                conn.setRequestProperty("Accept","application/json")
                conn.setRequestProperty("Cache-Control","no-cache")
                check(conn.responseCode == 200) { "Catalog HTTP " + conn.responseCode }
                val content = conn.inputStream.use { input ->
                    val bytes = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while(true) {
                        val n = input.read(buffer)
                        if(n < 0) break
                        check(bytes.size() + n <= MAX_BYTES) { "Catalog page too large" }
                        bytes.write(buffer,0,n)
                    }
                    bytes.toString("UTF-8")
                }
                parsePage(content,section)
            } finally { conn.disconnect() }
            page.entries.forEach { output[it.id] = it }
            check(output.size <= MAX_ENTRIES) { "Catalog too large" }
            cursor = page.next
            if(cursor == null) return output.values.toList()
            check(cursors.add(cursor!!)) { "Repeated catalog cursor" }
        }
        error("Catalog pagination limit reached")
    }

    data class MetadataFeed(val entries: List<Entry>, val exportedAt: String)
    // Independently refreshed public metadata export, NOT a streaming source.
    fun loadArtistMetadata(handle: String, section: Int): MetadataFeed {
        require(handle.equals("@dj_jindungo",true) && section in listOf(0,2))
        val name = if(section == 0) "jindungo-songs.json" else "jindungo-playlists.json"
        val conn = URI("https://raw.githubusercontent.com/DanBar1971/radio-jindungo/public-catalog/catalog/" + name).toURL().openConnection() as HttpsURLConnection
        val json = try {
            conn.connectTimeout = 8000; conn.readTimeout = 12000; conn.instanceFollowRedirects = false
            conn.setRequestProperty("Cache-Control","no-cache")
            check(conn.responseCode == 200)
            conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while(true) {
                    val n = input.read(buf)
                    if(n < 0) break
                    check(out.size() + n <= MAX_BYTES)
                    out.write(buf,0,n)
                }
                out.toString("UTF-8")
            }
        } finally { conn.disconnect() }
        val root = JSONObject(json)
        require(root.getString("source") == "official-suno-mcp-public-metadata-export")
        val page = parsePage(json,section,true)
        check(page.next == null && page.entries.size <= MAX_ENTRIES)
        return MetadataFeed(page.entries.filter { it.artist.equals(handle,true) && it.tracks.all { t -> t.artist.equals(handle,true) } },root.getString("exported_at"))
    }
}
