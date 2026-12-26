package pt.jindungo.radio

import org.json.JSONObject

/**
 * Explicit album-only contract for an authorized metadata source.
 * Never infer albums from playlists or construct an audio URL.
 * Require every ordered member to be public and owned by the selected artist.
 */
object AlbumMetadata {
    const val MAX_MANIFEST_BYTES = 2_000_000

    fun readManifest(input: java.io.InputStream): String {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while(true) {
            val n = input.read(buffer)
            if(n < 0) break
            require(out.size() + n <= MAX_MANIFEST_BYTES) { "Album manifest too large" }
            out.write(buffer,0,n)
        }
        return out.toString("UTF-8")
    }

    /** Local, owner-provided complete manifest; never treat it as live discovery. */
    fun parseManifest(json: String, handle: String): List<PublicCatalog.Entry> {
        require(json.toByteArray(Charsets.UTF_8).size <= MAX_MANIFEST_BYTES)
        val rows = JSONObject(json).getJSONArray("items")
        require(rows.length() in 1..1000)
        val page = parsePage(json,handle)
        require(page.next == null && page.entries.size == rows.length())
        require(page.entries.map { it.id }.distinct().size == page.entries.size)
        require(page.entries.sumOf { it.tracks.size } <= 10000)
        return page.entries
    }

    fun parsePage(json: String, handle: String): PublicCatalog.Page {
        val artist = requireNotNull(RadioPreferences.artistHandle(handle))
        val root = JSONObject(json)
        require(root.getInt("schema") == 1)
        val rows = root.getJSONArray("items")
        val entries = (0 until rows.length()).mapNotNull { i ->
            val album = rows.optJSONObject(i) ?: return@mapNotNull null
            if (album.optString("visibility") != "public" || album.optString("kind") != "album") return@mapNotNull null
            if (!album.optString("artist").equals(artist,true)) return@mapNotNull null
            val id = album.optString("id")
            val title = album.optString("title").trim()
            if (SunoEmbed.url(id) == null || title.isEmpty()) return@mapNotNull null
            val members = album.optJSONArray("tracks") ?: return@mapNotNull null
            if (members.length() !in 1..10000) return@mapNotNull null
            val tracks = ArrayList<PublicCatalog.Track>()
            for (j in 0 until members.length()) {
                val track = members.optJSONObject(j) ?: return@mapNotNull null
                val trackId = track.optString("id")
                val trackTitle = track.optString("title").trim()
                if (track.optString("visibility") != "public" || !track.optString("artist").equals(artist,true)
                    || SunoEmbed.url(trackId) == null || trackTitle.isEmpty()) return@mapNotNull null
                tracks.add(PublicCatalog.Track(trackId,trackTitle,artist,null,
                    PublicCatalog.httpsUrl(track.optString("cover_url"))))
            }
            if (tracks.map { it.id }.distinct().size != tracks.size) return@mapNotNull null
            PublicCatalog.Entry(id,title,artist,PublicCatalog.httpsUrl(album.optString("cover_url"))
                ?: tracks.first().cover,tracks)
        }
        val next = if(root.isNull("next_cursor")) null else root.optString("next_cursor").takeIf { it.isNotBlank() }
        return PublicCatalog.Page(entries,next)
    }
}
