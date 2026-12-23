package pt.jindungo.radio

import android.content.Context
import org.json.JSONArray
import java.net.URI
import java.util.Locale

/** Static snapshot of the owner's explicitly public songs. Not an anonymous Suno API. */
object PublicCatalog {
    data class Track(val title: String,val url: String,val handle: String)
    fun profileUrl(handle: String): String? =
        RadioPreferences.artistHandle(handle)?.let { "https://suno.com/" + it }
    fun isOfficialUrl(url: String): Boolean = runCatching {
        val parsed = URI(url)
        parsed.scheme == "https" && parsed.host == "suno.com" && parsed.userInfo == null &&
            parsed.port == -1 && parsed.query == null && parsed.fragment == null &&
            (parsed.path.matches(Regex("/song/[0-9a-fA-F-]{36}")) || parsed.path.matches(Regex("/@[A-Za-z0-9_.-]{1,64}")))
    }.getOrDefault(false)
    fun tracks(context: Context, handle: String): List<Track> = runCatching {
        val normalized = RadioPreferences.artistHandle(handle)?.lowercase(Locale.ROOT) ?: return emptyList()
        val raw = context.assets.open("catalog/public-jindungo.json").bufferedReader().use { it.readText() }
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { i ->
            val item = array.getJSONObject(i)
            val title = item.getString("title")
            val url = item.getString("url")
            val artist = item.getString("handle")
            if(title.isNotBlank() && artist.lowercase(Locale.ROOT) == normalized && isOfficialUrl(url)) Track(title,url,artist) else null
        }
    }.getOrDefault(emptyList())
}
