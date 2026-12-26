package com.wadamski.ut61dconnect.model

enum class AppThemeMode(val label: String) {
    SYSTEM("Systemowy"), LIGHT("Jasny"), DARK("Ciemny");

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }
}

enum class AppFontSize(val label: String, val multiplier: Float) {
    SMALL("Mała (85%)", 0.85f),
    NORMAL("Normalna (100%)", 1f),
    LARGE("Duża (115%)", 1.15f),
    EXTRA_LARGE("Bardzo duża (130%)", 1.3f);

    fun scale(systemFontScale: Float): Float = systemFontScale * multiplier
}

data class AppPreferences(
    val theme: AppThemeMode = AppThemeMode.SYSTEM,
    val fontSize: AppFontSize = AppFontSize.NORMAL,
    val showTutorialOnStartup: Boolean = true,
    val advancedMode: Boolean = false,
    val betaUpdates: Boolean = false,
    val pollRate: PollRate = PollRate.NORMAL
) {
    companion object {
        // Unknown/older stored values fall back safely to defaults.
        fun fromStored(themeName: String?, fontName: String?, showTutorial: Boolean, advancedMode: Boolean = false, betaUpdates: Boolean = false, pollRateName: String? = null) =
            AppPreferences(
                theme = AppThemeMode.entries.firstOrNull { it.name == themeName } ?: AppThemeMode.SYSTEM,
                fontSize = AppFontSize.entries.firstOrNull { it.name == fontName } ?: AppFontSize.NORMAL,
                showTutorialOnStartup = showTutorial,
                advancedMode = advancedMode,
                betaUpdates = betaUpdates,
                pollRate = PollRate.fromStored(pollRateName)
            )
    }
}


/** Keep basic navigation simple without hiding active or unsaved automation. */
object DashboardPresentation {
    fun showUsbSelector(connected: Boolean, advanced: Boolean, expanded: Boolean): Boolean = !connected || (advanced && expanded)
    fun tabs(advanced: Boolean): List<Int> = listOf(1,3)
    fun normalizeTab(restored: Int): Int = if (restored == 3) 3 else 1
    fun showHistoryInMenu(): Boolean = true
    fun showRawInMenu(advanced: Boolean): Boolean = advanced
    fun showAutomationTools(advanced: Boolean, armed: Boolean, recording: Boolean, pendingSave: Boolean): Boolean =
        armed || recording || pendingSave
}
