package pt.jindungo.radio

import org.json.JSONObject

/**
 * Explicit album-only contract for an authorized metadata source.
 * Never infer albums from playlists or construct an audio URL.
 * Require every ordered member to be public and owned by the selected artist.
 */
object AlbumMetadata {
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
