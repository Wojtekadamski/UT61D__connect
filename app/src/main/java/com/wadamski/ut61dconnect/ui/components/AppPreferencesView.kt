package com.wadamski.ut61dconnect.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wadamski.ut61dconnect.model.AppPreferences
import com.wadamski.ut61dconnect.model.PollRate
import com.wadamski.ut61dconnect.model.AppFontSize
import com.wadamski.ut61dconnect.model.AppThemeMode

@Composable
fun WelcomeTutorial(
    preferences: AppPreferences,
    onStartupChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val steps = listOf(
        "Podłącz miernik" to "Podłącz moduł optyczny i kabel USB do telefonu lub tabletu przez adapter OTG obsługujący dane.",
        "Włącz transmisję USB" to "Włącz UT61D+. Jeśli na ekranie miernika nie ma symbolu S, przytrzymaj przycisk Hz%/USB.",
        "Połącz z aplikacją" to "Naciśnij Skanuj, wybierz kabel WCH (1A86:E429), wybierz Połącz i zaakceptuj dostęp USB. Prędkość 9600 ustawia się automatycznie.",
        "Obserwuj pomiary" to "Wynik pojawi się na wyświetlaczu. Wykres przedstawia przebieg i bieżący odczyt. W menu Więcej znajdziesz historię, ustawienia i opisane narzędzia; włącz tryb zaawansowany, aby zobaczyć dodatkowe funkcje.",
        "Zatrzymaj lub zapisz" to "Pauza zatrzymuje pobieranie; Wznów uruchamia je ponownie. Zapisz odczyt zapisuje ostatni odczyt, Zapisz serię – cały bufor. Wstrzymanie widoku wykresu nie zatrzymuje akwizycji.",
        "Otwórz i wyeksportuj" to "W zakładce Zapisane znajdziesz archiwum. Możesz otworzyć zapis, wyeksportować CSV oraz zapisać wykres jako PNG."
    )
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxSize().padding(8.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.extraLarge
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Column(
                    Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.large) {
                        Column(Modifier.fillMaxWidth().padding(20.dp)) {
                            Text("UT61D+ CONNECT", style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Text("Twój miernik. Na żywo.", style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
                            Text("Odczyt USB • wykresy • archiwum", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                    Text("Szybki start", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    steps.forEachIndexed { index, (title, description) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(
                                Modifier.size(36.dp).background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.small),
                                contentAlignment = Alignment.Center
                            ) {
                                Text((index + 1).toString(), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.medium) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Text("Bezpieczna pierwsza próba", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer)
                            Text("Porównaj odczyt DC V z wyświetlaczem miernika na baterii AA. Ciągłość sprawdzaj wyłącznie w obwodzie odłączonym od zasilania.",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                    }
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = !preferences.showTutorialOnStartup, onCheckedChange = { onStartupChange(!it) })
                    Text("Nie pokazuj przy następnym uruchomieniu",
                        modifier = Modifier.weight(1f).clickable { onStartupChange(!preferences.showTutorialOnStartup) },
                        style = MaterialTheme.typography.bodyMedium)
                }
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Rozpocznij pomiary") }
            }
        }
    }
}

@Composable
fun AppSettingsDialog(
    preferences: AppPreferences,
    onChange: (AppPreferences) -> Unit,
    onOpenTutorial: () -> Unit,
    installedVersion: String,
    onCheckUpdates: () -> Unit,
    onDismiss: () -> Unit,
    betaChannelLocked: Boolean = false
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.fillMaxWidth().heightIn(max = 680.dp).padding(18.dp)) {
                Text("Ustawienia", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Tryb aplikacji", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Tryb zaawansowany", fontWeight = FontWeight.Medium)
                            Text("Alarmy, rejestrator, interaktywny wykres i diagnostyka USB.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = preferences.advancedMode, onCheckedChange = { onChange(preferences.copy(advancedMode = it)) })
                    }
                    HorizontalDivider()
                    if (preferences.advancedMode) {
                        Text("Częstotliwość odpytywania • BETA", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Column(Modifier.selectableGroup()) {
                            PollRate.entries.forEach { rate ->
                                SettingChoice(rate.label, preferences.pollRate == rate) { onChange(preferences.copy(pollRate = rate)) }
                            }
                        }
                        Text("1 Hz jest trybem sprawdzonym. 2–20 Hz to próby szybszego odczytu, nie gwarancja nowych pomiarów. Od 5 Hz aplikacja zwalnia przy błędach; przy 15/20 Hz dodatkowo czeka na poprawną ramkę lub timeout. Rzeczywiste tempo: Więcej → Jakość USB.", style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider()
                    }
                    Text("Motyw", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Column(Modifier.selectableGroup()) {
                        AppThemeMode.entries.forEach { mode ->
                            SettingChoice(mode.label, preferences.theme == mode) { onChange(preferences.copy(theme = mode)) }
                        }
                    }
                    HorizontalDivider()
                    Text("Rozmiar czcionki", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Column(Modifier.selectableGroup()) {
                        AppFontSize.entries.forEach { size ->
                            SettingChoice(size.label, preferences.fontSize == size) { onChange(preferences.copy(fontSize = size)) }
                        }
                    }
                    Text("Skala uwzględnia również rozmiar tekstu ustawiony w systemie Android.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider()
                    Text("Samouczek", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Pokazuj ekran powitalny przy uruchomieniu", Modifier.weight(1f))
                        Switch(checked = preferences.showTutorialOnStartup, onCheckedChange = {
                            onChange(preferences.copy(showTutorialOnStartup = it))
                        })
                    }
                    OutlinedButton(onClick = onOpenTutorial, modifier = Modifier.fillMaxWidth()) {
                        Text("Pokaż samouczek teraz")
                    }
                    HorizontalDivider()
                    Text("Aktualizacje", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Wersja: " + installedVersion, style = MaterialTheme.typography.bodyMedium)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Kanał beta", fontWeight = FontWeight.Medium)
                            Text("Opcjonalne wydania eksperymentalne. Domyślnie tylko stabilne. Wyłączenie nie cofa już zainstalowanej bety.", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = preferences.betaUpdates, enabled = !betaChannelLocked,
                            onCheckedChange = { onChange(preferences.copy(betaUpdates = it)) })
                    }
                    OutlinedButton(onClick = onCheckUpdates, modifier = Modifier.fillMaxWidth()) {
                        Text("Sprawdź aktualizacje")
                    }
                    TextButton(onClick = { onChange(AppPreferences()) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Przywróć ustawienia domyślne")
                    }
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Gotowe") }
            }
        }
    }
}

@Composable
private fun SettingChoice(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onSelect, role = Role.RadioButton).padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
