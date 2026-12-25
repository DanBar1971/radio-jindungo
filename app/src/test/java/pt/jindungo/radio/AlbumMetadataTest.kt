package pt.jindungo.radio
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
class AlbumMetadataTest {
    private val artist = "@dj_jindungo"
    private val first = "11111111-1111-4111-8111-111111111111"
    private val second = "22222222-2222-4222-8222-222222222222"
    private fun json() = JSONObject("""{"schema":1,"items":[{"kind":"album","visibility":"public","artist":"$artist","id":"33333333-3333-4333-8333-333333333333","title":"Fixture","cover_url":"https://example.org/album.jpg","tracks":[{"id":"$first","title":"First","artist":"$artist","visibility":"public","audio_url":"https://example.org/audio.mp3"},{"id":"$second","title":"Second","artist":"$artist","visibility":"public"}]}],"next_cursor":"2"}""")
    private fun parse(o: JSONObject) = AlbumMetadata.parsePage(o.toString(),artist)
    @Test fun orderAndMetadataOnly() {
        val page = parse(json())
        assertEquals("2",page.next)
        assertEquals(listOf(first,second),page.entries.single().tracks.map { it.id })
        assertTrue(page.entries.single().tracks.all { it.audio == null })
        assertEquals("https://example.org/album.jpg",page.entries.single().cover)
    }
    @Test fun rejectPlaylistDraftAndWrongArtist() {
        for ((key,value) in listOf("kind" to "playlist","visibility" to "draft","artist" to "@other")) {
            val o = json()
            o.getJSONArray("items").getJSONObject(0).put(key,value)
            assertTrue(parse(o).entries.isEmpty())
        }
    }
    @Test fun rejectIncompleteOrPrivateMembers() {
        for ((key,value) in listOf("visibility" to "private","artist" to "@other","id" to "invalid")) {
            val o = json()
            o.getJSONArray("items").getJSONObject(0).getJSONArray("tracks").getJSONObject(1).put(key,value)
            assertTrue(parse(o).entries.isEmpty())
        }
    }
}
