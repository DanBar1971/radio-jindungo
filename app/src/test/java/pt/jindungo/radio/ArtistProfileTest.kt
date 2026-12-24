package pt.jindungo.radio
import org.junit.Assert.*
import org.junit.Test
class ArtistProfileTest {
    @Test fun verifiedJindungoOnly() {
        assertEquals("https://cdn2.suno.ai/48a74966-4922-4785-8c6a-25d8c82853bc.jpeg",ArtistProfile.avatarUrl("@dj_jindungo"))
        assertEquals(ArtistProfile.avatarUrl("@dj_jindungo"),ArtistProfile.avatarUrl("DJ_JINDUNGO"))
        assertNull(ArtistProfile.avatarUrl("@different_artist"))
        assertNull(ArtistProfile.avatarUrl(""))
    }
}
