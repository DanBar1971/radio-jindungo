package pt.jindungo.radio
import org.junit.Assert.*
import org.junit.Test
class EmbedAutoplayTest {
    @Test fun shortBurstThenPauseRetainsRecovery() {
        val a = EmbedAutoplay()
        a.start(0)
        a.recordAttempt(100); a.markDispatched()
        assertFalse(a.observePlaying(1000,400))
        assertFalse(a.observePlaying(1750,1100))
        a.observeInterrupted()
        assertTrue(a.canRecover(2500,true))
        a.markRecovery()
        assertFalse(a.canRecover(4000,true))
        assertFalse(a.observePlaying(4000,1200))
        assertFalse(a.observePlaying(6000,3200))
        assertTrue(a.observePlaying(7000,4200))
    }
    @Test fun spontaneousPlaybackPreventsToggleAndAllowsOneRecovery() {
        val a = EmbedAutoplay()
        a.start(0)
        assertFalse(a.observePlaying(1000,100))
        assertFalse(a.shouldAttempt(2500))
        a.observeInterrupted()
        assertTrue(a.canRecover(3000,true))
        a.cancel()
        assertFalse(a.canRecover(4000,true))
    }
    @Test fun stalledClockAndSeekResetDoNotConfirmPlayback() {
        val a = EmbedAutoplay()
        a.start(0)
        assertFalse(a.observePlaying(1000,5000))
        assertFalse(a.observePlaying(5000,5000))
        assertFalse(a.observePlaying(6000,200))
        assertFalse(a.observePlaying(8000,2200))
        assertTrue(a.observePlaying(9000,3200))
    }
    @Test fun explicitZeroPositionRetriesAreBoundedAndNeverBlind() {
        val a = EmbedAutoplay()
        a.start(0)
        assertFalse(a.canRetryStart(4000,true))
        a.recordAttempt(1000); a.markDispatched()
        assertFalse(a.canRetryStart(4499,true))
        assertFalse(a.canRetryStart(4500,false))
        assertTrue(a.canRetryStart(4500,true))
        a.recordStartRetry(4500)
        assertFalse(a.canRetryStart(7999,true))
        assertTrue(a.canRetryStart(8000,true))
        a.recordStartRetry(8000)
        assertFalse(a.canRetryStart(15000,true))
        assertFalse(a.shouldAttempt(15000))
        assertTrue(a.canRecover(15000,true))
        a.cancel()
        assertFalse(a.canRetryStart(20000,true))
        a.start(21000)
        a.recordAttempt(21000); a.markDispatched()
        assertTrue(a.canRetryStart(24500,true))
    }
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
