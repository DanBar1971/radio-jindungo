package pt.jindungo.radio

import org.junit.Assert.*
import org.junit.Test

class RadioPreferencesTest {
    @Test fun languageChoice() {
        assertEquals("pt-PT", RadioPreferences.localeTag("auto", "pt"))
        assertEquals("en", RadioPreferences.localeTag("auto", "en"))
        assertEquals("de", RadioPreferences.localeTag("de", "pt"))
        assertEquals("pt-PT", RadioPreferences.localeTag("auto", "ja"))
    }
    @Test fun publicArtistHandle() {
        assertEquals("@dj_jindungo", RadioPreferences.artistHandle("  @dj_jindungo "))
        assertNull(RadioPreferences.artistHandle(""))
        assertNull(RadioPreferences.artistHandle("https://example.com/artist"))
        assertNull(RadioPreferences.artistHandle("a/b"))
        assertEquals("@dj_jindungo",RadioPreferences.artistHandle(RadioPreferences.DEFAULT_PROFILE_URL))
        assertEquals(RadioPreferences.DEFAULT_PROFILE_URL,RadioPreferences.profileUrl("@dj_jindungo"))
        assertEquals("@other_artist",RadioPreferences.artistHandle("https://suno.com/@other_artist/"))
        assertNull(RadioPreferences.artistHandle("https://suno.com/song/123"))
        assertNull(RadioPreferences.artistHandle("https://suno.com.evil.example/@dj_jindungo"))
        assertNull(RadioPreferences.artistHandle("https://suno.com/@dj_jindungo?token=x"))
    }
}
