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
    }
}
