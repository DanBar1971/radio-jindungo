package pt.jindungo.radio
import org.junit.Assert.*
import org.junit.Test
class DashboardLayoutTest {
    @Test fun phoneLandscapeKeepsThreeColumns() {
        for((w,h) in listOf(800 to 360, 760 to 320, 640 to 360, 1024 to 600, 1280 to 720)) {
            val m = DashboardLayout.metrics(w,h,true)
            assertTrue(m.threeColumns)
            assertTrue(m.headerHeight+m.footerHeight <= 96)
            assertTrue(m.navHeight >= 48)
            assertTrue(m.playSize >= 48)
            assertTrue(w-m.navWidth > 400)
        }
    }
    @Test fun narrowerSidebar() {
        assertEquals(116,DashboardLayout.metrics(800,360,true).navWidth)
        assertTrue(DashboardLayout.metrics(640,320,true).navWidth >= 90)
    }
    @Test fun portraitKeepsFullWidthLibrary() {
        assertFalse(DashboardLayout.metrics(360,800,false).threeColumns)
    }
}
