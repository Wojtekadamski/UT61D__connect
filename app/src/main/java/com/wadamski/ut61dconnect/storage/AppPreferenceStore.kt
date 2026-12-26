package com.wadamski.ut61dconnect.storage

import android.content.Context
import com.wadamski.ut61dconnect.model.AppPreferences

/** Small UI preferences are independent of saved measurements and USB state. */
class AppPreferenceStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("ut61d_ui_preferences", Context.MODE_PRIVATE)

    fun load(): AppPreferences = AppPreferences.fromStored(
        preferences.getString("theme", null),
        preferences.getString("font_size", null),
        preferences.getBoolean("tutorial_on_startup", true),
        preferences.getBoolean("advanced_mode", false),
        preferences.getBoolean("beta_updates", false),
        preferences.getString("poll_rate", null)
    )

    fun save(value: AppPreferences) {
        preferences.edit()
            .putString("theme", value.theme.name)
            .putString("font_size", value.fontSize.name)
            .putBoolean("tutorial_on_startup", value.showTutorialOnStartup)
            .putBoolean("advanced_mode", value.advancedMode)
            .putBoolean("beta_updates", value.betaUpdates)
            .putString("poll_rate", value.pollRate.name)
            .apply()
    }
}
