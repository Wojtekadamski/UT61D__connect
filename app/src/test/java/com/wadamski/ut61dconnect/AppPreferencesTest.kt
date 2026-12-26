package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.AppPreferences
import com.wadamski.ut61dconnect.model.AppThemeMode
import com.wadamski.ut61dconnect.model.AppFontSize
import com.wadamski.ut61dconnect.model.DashboardPresentation
import org.junit.Assert.*
import org.junit.Test

class AppPreferencesTest {
    @Test fun defaultsShowWelcomeAndFollowSystem() {
        val p = AppPreferences()
        assertTrue(p.showTutorialOnStartup)
        assertFalse(p.advancedMode)
        assertEquals(AppThemeMode.SYSTEM, p.theme)
        assertEquals(AppFontSize.NORMAL, p.fontSize)
    }

    @Test fun storedChoicesRestore() {
        val p = AppPreferences.fromStored("DARK", "EXTRA_LARGE", false, advancedMode = true)
        assertEquals(AppThemeMode.DARK, p.theme)
        assertEquals(AppFontSize.EXTRA_LARGE, p.fontSize)
        assertFalse(p.showTutorialOnStartup)
        assertTrue(p.advancedMode)
    }

    @Test fun invalidSettingsFallback() {
        val p = AppPreferences.fromStored("unknown", "unknown", true)
        assertEquals(AppPreferences(), p)
    }

    @Test fun basicModeHidesDiagnosticsButKeepsActiveTools() {
        assertEquals(listOf(1, 3), DashboardPresentation.tabs(false))
        assertEquals(listOf(1, 3), DashboardPresentation.tabs(true))
        assertEquals(1,DashboardPresentation.normalizeTab(0))
        assertEquals(1,DashboardPresentation.normalizeTab(2))
        assertEquals(3,DashboardPresentation.normalizeTab(3))
        assertTrue(DashboardPresentation.showHistoryInMenu())
        assertFalse(DashboardPresentation.showRawInMenu(false))
        assertTrue(DashboardPresentation.showRawInMenu(true))
        assertFalse(DashboardPresentation.showAutomationTools(false, false, false, false))
        assertTrue(DashboardPresentation.showAutomationTools(false, true, false, false))
        assertTrue(DashboardPresentation.showAutomationTools(false, false, true, false))
        assertTrue(DashboardPresentation.showAutomationTools(false, false, false, true))
        assertTrue(DashboardPresentation.showUsbSelector(false, false, false))
        assertFalse(DashboardPresentation.showUsbSelector(true, false, true))
        assertFalse(DashboardPresentation.showUsbSelector(true, true, false))
        assertTrue(DashboardPresentation.showUsbSelector(true, true, true))
    }

    @Test fun themeRespectsPreference() {
        assertTrue(AppThemeMode.SYSTEM.isDark(true))
        assertFalse(AppThemeMode.SYSTEM.isDark(false))
        assertTrue(AppThemeMode.DARK.isDark(false))
        assertFalse(AppThemeMode.LIGHT.isDark(true))
    }

    @Test fun fontScaleRespectsSystemAccessibility() {
        assertEquals(1f, AppFontSize.NORMAL.scale(1f), 0.0001f)
        assertEquals(1.02f, AppFontSize.SMALL.scale(1.2f), 0.0001f)
        assertEquals(1.56f, AppFontSize.EXTRA_LARGE.scale(1.2f), 0.0001f)
    }
}
