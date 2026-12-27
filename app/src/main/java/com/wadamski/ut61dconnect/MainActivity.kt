package com.wadamski.ut61dconnect

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import com.wadamski.ut61dconnect.storage.AppPreferenceStore
import com.wadamski.ut61dconnect.update.UpdateViewModel
import com.wadamski.ut61dconnect.update.UpdateState
import com.wadamski.ut61dconnect.update.UpdateDialog
import com.wadamski.ut61dconnect.ui.Ut61dScreen
import com.wadamski.ut61dconnect.ui.Ut61dViewModel
import com.wadamski.ut61dconnect.ui.components.AppSettingsDialog
import com.wadamski.ut61dconnect.ui.components.WelcomeTutorial
import com.wadamski.ut61dconnect.ui.theme.UT61DConnectTheme

class MainActivity : ComponentActivity() {

    private val sessionApp get() = application as Ut61dApplication
    private val viewModel: Ut61dViewModel get() = sessionApp.session
    private val updateViewModel: UpdateViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessionApp.attachUi()
        enableEdgeToEdge()
        val store = AppPreferenceStore(this)
        setContent {
            var preferences by remember { mutableStateOf(store.load()) }
            var showTutorial by rememberSaveable { mutableStateOf(preferences.showTutorialOnStartup) }
            var showSettings by rememberSaveable { mutableStateOf(false) }
            var showUpdateDialog by rememberSaveable { mutableStateOf(false) }
            val updateState by updateViewModel.state.collectAsState()
            LaunchedEffect(preferences.pollRate) { viewModel.setPollRate(preferences.pollRate) }
            LaunchedEffect(showTutorial, preferences.betaUpdates) {
                if (!showTutorial) updateViewModel.check(betaChannel = preferences.betaUpdates)
            }
            LaunchedEffect(updateState) {
                if ((updateState as? UpdateState.Available)?.compatible == true) showUpdateDialog = true
            }
            val changePreferences: (com.wadamski.ut61dconnect.model.AppPreferences) -> Unit = {
                preferences = it
                store.save(it)
            }
            val dark = preferences.theme.isDark(isSystemInDarkTheme())
            val baseDensity = LocalDensity.current
            val scaledDensity = remember(baseDensity.density, baseDensity.fontScale, preferences.fontSize) {
                Density(baseDensity.density, preferences.fontSize.scale(baseDensity.fontScale))
            }
            SideEffect {
                val bars = WindowCompat.getInsetsController(window, window.decorView)
                bars.isAppearanceLightStatusBars = !dark
                bars.isAppearanceLightNavigationBars = !dark
            }
            CompositionLocalProvider(LocalDensity provides scaledDensity) {
                UT61DConnectTheme(darkTheme = dark) {
                    Ut61dScreen(viewModel = viewModel, advancedMode = preferences.advancedMode,
                        onOpenSettings = { showSettings = true },
                        onAdvancedModeChange = { changePreferences(preferences.copy(advancedMode = it)) })
                    if (showSettings) {
                        AppSettingsDialog(
                            preferences = preferences,
                            onChange = changePreferences,
                            onOpenTutorial = { showSettings = false; showTutorial = true },
                            installedVersion = updateViewModel.installedVersionName,
                            onCheckUpdates = {
                                showSettings = false
                                showUpdateDialog = true
                                if (updateState !is UpdateState.Ready && updateState !is UpdateState.Downloading) {
                                    updateViewModel.check(manual = true, betaChannel = preferences.betaUpdates)
                                }
                            },
                            onDismiss = { showSettings = false },
                            betaChannelLocked = updateState is UpdateState.Checking || updateState is UpdateState.Downloading
                        )
                    }
                    if (showUpdateDialog && !showTutorial) {
                        UpdateDialog(updateState, updateViewModel.installedVersionName,
                            onCheck = { updateViewModel.check(manual = true) },
                            onDownload = updateViewModel::download,
                            onDismiss = { showUpdateDialog = false }, betaChannel = preferences.betaUpdates)
                    }
                    if (showTutorial) {
                        // Keep main screen composed, including active USB session and
                        // its permission receiver, while the tutorial is visible.
                        WelcomeTutorial(
                            preferences = preferences,
                            onStartupChange = { changePreferences(preferences.copy(showTutorialOnStartup = it)) },
                            onDismiss = { showTutorial = false }
                        )
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        sessionApp.detachUi(isChangingConfigurations)
        super.onDestroy()
    }
}
