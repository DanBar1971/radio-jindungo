package pt.jindungo.radio
import org.junit.Assert.*
import org.junit.Test
class PublicCatalogTest {
    @Test fun profileLinks() {
        assertEquals("https://suno.com/@dj_jindungo",PublicCatalog.profileUrl("dj_jindungo"))
        assertNull(PublicCatalog.profileUrl("https://example.com"))
        assertTrue(PublicCatalog.isOfficialUrl("https://suno.com/@dj_jindungo"))
        assertFalse(PublicCatalog.isOfficialUrl("https://suno.com.evil.example/@dj_jindungo"))
        assertFalse(PublicCatalog.isOfficialUrl("https://suno.com@evil.example/song/123"))
        assertFalse(PublicCatalog.isOfficialUrl("http://suno.com/@dj_jindungo"))
    }
}
