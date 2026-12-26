package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.needsScrollableChart
import com.wadamski.ut61dconnect.model.usesCompactDashboard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenLayoutTest {
    @Test fun phonePortraitAndLandscapeUseDedicatedTabs() {
        assertTrue(usesCompactDashboard(336f, 630f, 1f))
        assertTrue(usesCompactDashboard(720f, 280f, 1f))
        assertTrue(usesCompactDashboard(390f, 900f, 1f))
    }

    @Test fun roomyTabletKeepsDashboard() {
        assertFalse(usesCompactDashboard(800f, 1000f, 1f))
        assertTrue(usesCompactDashboard(800f, 680f, 1f))
    }

    @Test fun largerTextUsesCompactLayoutEarlier() {
        assertFalse(usesCompactDashboard(800f, 800f, 1f))
        assertTrue(usesCompactDashboard(800f, 800f, 1.3f))
    }

    @Test fun shortChartScrollsInsteadOfShrinkingPlot() {
        assertTrue(needsScrollableChart(160f, 1f))
        assertFalse(needsScrollableChart(360f, 1f))
        assertTrue(needsScrollableChart(360f, 1.3f))
    }
}
