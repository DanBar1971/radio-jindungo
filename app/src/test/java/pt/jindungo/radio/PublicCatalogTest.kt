package pt.jindungo.radio
import org.junit.Assert.*
import org.junit.Test
class PublicCatalogTest {
    private val valid = """{"id":"a","title":"Test","artist":"Test Artist","visibility":"public","audio_url":"https://media.example.org/a.mp3","cover_url":"https://media.example.org/a.jpg"}"""
    @Test fun publicSongAndCursor() {
        val page = PublicCatalog.parsePage("""{"schema":1,"items":[$valid],"next_cursor":"page2"}""",0)
        assertEquals("page2",page.next)
        assertEquals("https://media.example.org/a.mp3",page.entries.single().tracks.single().audio)
        assertEquals("https://media.example.org/a.jpg",page.entries.single().cover)
    }
    @Test fun rejectsPrivateAndWebPage() {
        val privateTrack = valid.replace("public","private")
        val pageLink = valid.replace("https://media.example.org/a.mp3","https://suno.com/song/123")
        val page = PublicCatalog.parsePage("""{"schema":1,"items":[$privateTrack,$pageLink],"next_cursor":null}""",0)
        assertTrue(page.entries.isEmpty())
        assertNull(page.next)
    }
    @Test fun collection() {
        val page = PublicCatalog.parsePage("""{"schema":1,"items":[{"id":"album","title":"Album","artist":"Artist","visibility":"public","tracks":[$valid]}],"next_cursor":null}""",1)
        assertEquals("Album",page.entries.single().title)
        assertEquals("a",page.entries.single().tracks.single().id)
    }
    @Test fun invalidEndpoints() {
        assertNull(PublicCatalog.endpoint(RadioPreferences.DEFAULT_PROFILE_URL))
        assertNull(PublicCatalog.endpoint("https://www.suno.com/song/123"))
        assertNull(PublicCatalog.endpoint("http://example.org/catalog"))
        assertNull(PublicCatalog.endpoint("https://name:password@example.org/catalog"))
        assertNull(PublicCatalog.endpoint("https://example.org/catalog?token=secret"))
        assertEquals("https://example.org/catalog",PublicCatalog.endpoint("https://example.org/catalog"))
    }

    @Test fun metadataFeedCannotCreatePlayableTrack() {
        val page = PublicCatalog.parsePage("""{"schema":1,"items":[$valid],"next_cursor":null}""",0,true)
        assertNull(page.entries.single().tracks.single().audio)
        assertEquals("https://media.example.org/a.jpg",page.entries.single().tracks.single().cover)
    }
}
