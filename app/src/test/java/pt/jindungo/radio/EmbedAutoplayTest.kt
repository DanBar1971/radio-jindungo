package pt.jindungo.radio
import org.junit.Assert.*
import org.junit.Test
class EmbedAutoplayTest {
    @Test fun boundedRequests() {
        val a = EmbedAutoplay()
        a.start(100)
        for(i in 0..19) {
            val t = 100L + i * 1500
            assertTrue(a.shouldAttempt(t))
            a.recordAttempt(t)
            assertFalse(a.shouldAttempt(t+1))
        }
        assertFalse(a.shouldAttempt(30100))
        assertFalse(a.expired(30100))
        assertTrue(a.expired(35100))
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
        assertFalse(a.canRecover(1899,true))
        assertFalse(a.canRecover(2000,false))
        assertTrue(a.canRecover(2000,true))
        a.markRecovery()
        assertFalse(a.canRecover(10000,true))
        a.cancel()
        assertFalse(a.canRecover(12000,true))
    }
    @Test fun slowLoadDoesNotExpireAfterFiveAttempts() {
        val a = EmbedAutoplay()
        a.start(0)
        for(i in 0..4) a.recordAttempt(i * 1500L)
        assertFalse(a.expired(12000))
        assertTrue(a.shouldAttempt(12000))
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
