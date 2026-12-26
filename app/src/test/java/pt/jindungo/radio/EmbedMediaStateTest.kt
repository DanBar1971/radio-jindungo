package pt.jindungo.radio
import org.junit.Assert.*
import org.junit.Test
class EmbedMediaStateTest {
    private val base = EmbedMediaState("id","Song","Artist",null,"unknown",false,false,true)
    @Test fun onlyObservedPlayingIsPlaying() {
        assertEquals(EmbedMediaState.Phase.PAUSED,base.phase)
        assertEquals(EmbedMediaState.Phase.BUFFERING,base.copy(pending=true).phase)
        assertEquals(EmbedMediaState.Phase.PLAYING,base.copy(observed="playing").phase)
        assertEquals(EmbedMediaState.Phase.PAUSED,base.copy(observed="blocked",pending=true).phase)
        assertEquals(EmbedMediaState.Phase.ENDED,base.copy(observed="ended").phase)
        assertFalse(base.copy(observed="ended").canPause)
        assertTrue(base.copy(pending=true).canPause)
    }
    @Test fun titleIdentityStableAcrossBuffering() {
        assertTrue(base.sameTrack(base.copy(observed="loading",pending=true)))
        assertTrue(base.sameTrack(base.copy(observed="playing")))
        assertFalse(base.sameTrack(base.copy(id="other")))
        assertFalse(base.sameTrack(base.copy(title="Other title")))
    }
}
