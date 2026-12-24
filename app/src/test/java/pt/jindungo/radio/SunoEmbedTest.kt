package pt.jindungo.radio
import org.junit.Assert.*
import org.junit.Test
class SunoEmbedTest {
    private val id = "bc7720d8-792e-486d-927d-6dc975136627"
    @Test fun onlyUuidPlayer() {
        assertEquals("https://suno.com/embed/"+id,SunoEmbed.url(id))
        assertNull(SunoEmbed.url("../song/"+id))
        assertNull(SunoEmbed.url("https://example.org"))
        assertTrue(SunoEmbed.isExactPlayer("https://suno.com/embed/"+id,id))
        assertFalse(SunoEmbed.isExactPlayer("https://suno.com.evil.example/embed/"+id,id))
        assertFalse(SunoEmbed.isExactPlayer("https://suno.com/song/"+id,id))
        assertFalse(SunoEmbed.isExactPlayer("https://suno.com/embed/"+id+"?token=x",id))
    }
}
