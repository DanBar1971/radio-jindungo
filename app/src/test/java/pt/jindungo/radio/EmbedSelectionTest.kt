package pt.jindungo.radio
import org.junit.Assert.*
import org.junit.Test
class EmbedSelectionTest {
    @Test fun manualStep() {
        assertEquals(1,EmbedSelection.nextIndex(3,0,1,false))
        assertEquals(0,EmbedSelection.nextIndex(3,1,-1,false))
        assertNull(EmbedSelection.nextIndex(3,2,1,false))
        assertNull(EmbedSelection.nextIndex(3,0,-1,false))
        assertNull(EmbedSelection.nextIndex(0,-1,1,true))
    }
    @Test fun shuffledNextDoesNotRepeat() {
        val random = kotlin.random.Random(42)
        repeat(30) { assertNotEquals(1,EmbedSelection.nextIndex(3,1,1,true,random)) }
    }
}
