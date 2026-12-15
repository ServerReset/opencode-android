package ai.opencode.feature.drawer.container

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SidebarMetricsTests {
    @Test
    fun theSidebarStartsAtMediumWidth() {
        assertFalse(SidebarMetrics.usesSidebar(599.dp, 900.dp))
        assertTrue(SidebarMetrics.usesSidebar(600.dp, 900.dp))
        assertTrue(SidebarMetrics.usesSidebar(1024.dp, 768.dp))
        assertFalse("too short", SidebarMetrics.usesSidebar(1024.dp, 479.dp))
    }

    @Test
    fun theRailIsNarrowerOnAMediumWindow() {
        assertEquals(280.dp, SidebarMetrics.widthFor(600.dp))
        assertEquals(280.dp, SidebarMetrics.widthFor(839.dp))
        assertEquals(320.dp, SidebarMetrics.widthFor(840.dp))
        assertEquals(320.dp, SidebarMetrics.widthFor(1280.dp))
    }
}
