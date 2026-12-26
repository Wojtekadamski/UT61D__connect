package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.AppPreferences
import com.wadamski.ut61dconnect.model.AppThemeMode
import com.wadamski.ut61dconnect.model.AppFontSize
import org.junit.Assert.*
import org.junit.Test

class AppPreferencesTest {
    @Test fun defaultsShowWelcomeAndFollowSystem() {
        val p = AppPreferences()
        assertTrue(p.showTutorialOnStartup)
        assertEquals(AppThemeMode.SYSTEM, p.theme)
        assertEquals(AppFontSize.NORMAL, p.fontSize)
    }

    @Test fun storedChoicesRestore() {
        val p = AppPreferences.fromStored("DARK", "EXTRA_LARGE", false)
        assertEquals(AppThemeMode.DARK, p.theme)
        assertEquals(AppFontSize.EXTRA_LARGE, p.fontSize)
        assertFalse(p.showTutorialOnStartup)
    }

    @Test fun invalidSettingsFallback() {
        val p = AppPreferences.fromStored("unknown", "unknown", true)
        assertEquals(AppPreferences(), p)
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
