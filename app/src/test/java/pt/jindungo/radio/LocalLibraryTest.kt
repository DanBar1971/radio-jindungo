package pt.jindungo.radio
import org.junit.Assert.*
import org.junit.Test
class LocalLibraryTest {
    @Test fun naturalOrder() {
        assertEquals(listOf("1.mp3","2.mp3","10.mp3"),listOf("10.mp3","2.mp3","1.mp3").sortedWith { a,b -> LocalLibrary.compareNames(a,b) })
    }
    @Test fun filter() {
        assertTrue(LocalLibrary.isAudio("01.MP3","application/octet-stream"))
        assertTrue(LocalLibrary.isAudio("track","audio/mpeg"))
        assertFalse(LocalLibrary.isAudio("cover.jpg","image/jpeg"))
    }
    @Test fun title() {
        assertEquals("Song",LocalLibrary.cleanTitle("Song.mp3"))
        assertEquals("Mr. Jones",LocalLibrary.cleanTitle("Mr. Jones"))
    }
}
