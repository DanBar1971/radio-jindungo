package pt.jindungo.radio
import org.junit.Assert.*
import org.junit.Test
class EmbedAutoplayTest {
    @Test fun boundedRequests() {
        val a = EmbedAutoplay()
        a.start(100)
        for(i in 0..4) {
            val t = 100L + i * 2200
            assertTrue(a.shouldAttempt(t))
            a.recordAttempt(t)
            assertFalse(a.shouldAttempt(t+1))
        }
        assertFalse(a.shouldAttempt(11100))
        assertTrue(a.expired(11100))
    }
    @Test fun cancelPreventsRetryAndNewSelectionResets() {
        val a = EmbedAutoplay()
        a.start(0); a.recordAttempt(0); a.cancel()
        assertFalse(a.shouldAttempt(3000))
        a.start(4000)
        assertEquals(0,a.attempts)
        assertTrue(a.shouldAttempt(4000))
        assertTrue(a.expired(19000))
    }
}
