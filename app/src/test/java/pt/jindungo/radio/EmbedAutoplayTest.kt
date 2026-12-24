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
    @Test fun dispatchedToggleIsNeverRepeated() {
        val a = EmbedAutoplay()
        a.start(0); a.recordAttempt(0); a.markDispatched()
        assertFalse(a.shouldAttempt(3000)); assertFalse(a.expired(10000))
        assertTrue(a.expired(35000))
        a.start(16000); assertTrue(a.shouldAttempt(16000))
    }
    @Test fun oneRecoveryOnlyWhenReadyAndPaused() {
        val a = EmbedAutoplay()
        a.start(0); a.recordAttempt(100); a.markDispatched()
        assertFalse(a.canRecover(4099,true))
        assertFalse(a.canRecover(5000,false))
        assertTrue(a.canRecover(5000,true))
        a.markRecovery()
        assertFalse(a.canRecover(10000,true))
        a.cancel()
        assertFalse(a.canRecover(12000,true))
    }
    @Test fun cancelPreventsRetryAndNewSelectionResets() {
        val a = EmbedAutoplay()
        a.start(0); a.recordAttempt(0); a.cancel()
        assertFalse(a.shouldAttempt(3000))
        a.start(4000)
        assertEquals(0,a.attempts)
        assertTrue(a.shouldAttempt(4000))
        assertTrue(a.expired(39000))
    }
}
