package com.wadamski.ut61dconnect.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wadamski.ut61dconnect.model.UsbReception
import com.wadamski.ut61dconnect.model.UsbReconnectTarget
import com.wadamski.ut61dconnect.protocol.MeterProtocols
import java.util.Locale

@Composable
fun UsbReceptionDialog(stats: UsbReception, connected: Boolean, last: UsbReconnectTarget?, canRetry: Boolean,
    onRetry: () -> Unit, onDismiss: () -> Unit, profileId: String = MeterProtocols.DEFAULT_ID,
    onSelectProfile: (String) -> Unit = {}) {
    val parser = stats.parser
    var showProfiles by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Jakość odbioru USB") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(when {
                    !connected -> "Rozłączono • dane ostatniego połączenia"
                    stats.paused -> "Pauza • nie oceniamy przerwy"
                    stats.lastAgeMs == null -> "USB otwarte • oczekiwanie na próbkę"
                    stats.lastAgeMs >= 5000L -> "Brak świeżych pomiarów"
                    else -> "USB aktywne"
                }, fontWeight = FontWeight.Bold)
                Text("Profil miernika: " + (MeterProtocols.find(profileId)?.displayName ?: "Nieobsługiwany"),fontWeight = FontWeight.Bold)
                Text("Profil wybrany niezależnie od kabla. Model nie jest automatycznie rozpoznawany.",style = MaterialTheme.typography.bodySmall)
                if (MeterProtocols.supported.size > 1) {
                    Box {
                        OutlinedButton(onClick = { showProfiles = true },enabled = canRetry) { Text("Wybierz profil") }
                        DropdownMenu(expanded = showProfiles,onDismissRequest = { showProfiles = false }) {
                            MeterProtocols.supported.forEach { profile ->
                                DropdownMenuItem(text = { Text(profile.displayName) },onClick = { showProfiles = false; onSelectProfile(profile.id) })
                            }
                        }
                    }
                }
                Text("Czas od otwarcia: ${seconds(stats.durationMs)}")
                Text("Zapytania wysłane / nieudane: ${stats.requestsOk} / ${stats.requestsFailed}")
                Text("Odebrane bajty UART: ${stats.payloadBytes}")
                Text("Próbki przekazane aplikacji: ${stats.delivered}")
                Text("Żądany interwał: ${stats.requestedIntervalMs} ms")
                if (connected && !stats.paused && stats.effectiveIntervalMs > stats.requestedIntervalMs)
                    Text("Tymczasowe spowolnienie: ${stats.effectiveIntervalMs} ms (błąd USB lub brak ramek).",color=MaterialTheme.colorScheme.error)
                if (connected && !stats.paused) Text("Wysłane zapytania/s (ostatnie 5 s): " +
                    (stats.observedRequestsPerSecond?.let { String.format(Locale.getDefault(),"%.1f",it) } ?: "–"))
                if (connected && !stats.paused) Text("Odebrane ramki/s (ostatnie 5 s): " +
                    (stats.observedFramesPerSecond?.let { String.format(Locale.getDefault(),"%.1f",it) } ?: "– (poczekaj 5 s)"))
                if (stats.fastGateEnabled) {
                    Text("Oczekiwanie na ramkę: " + if (stats.waitingForFrame && connected) "tak" else "nie")
                    Text("Przekroczony czas oczekiwania (250 ms): ${stats.frameWaitTimeouts}")
                }
                Text("Tempo ramek nie potwierdza, że każda ramka zawiera nowy fizyczny pomiar.",style = MaterialTheme.typography.bodySmall)
                if (connected && !stats.paused) Text("Wiek ostatniej próbki: " + (stats.lastAgeMs?.let(::seconds) ?: "–"))
                Text("Obserwowane przerwy ≥5 s: ${stats.gapCount}")
                Text("Najdłuższa taka przerwa: ${seconds(stats.longestGapMs)}")
                HorizontalDivider()
                Text("Parser ramek",fontWeight = FontWeight.Bold)
                Text("Odczyty poprawne: ${parser.validMeasurement}")
                Text("Odrzucone pomiary (poprawna suma, nieznane dane): ${parser.rejectedMeasurement}")
                Text("Błędy sumy kontrolnej: ${parser.checksumErrors}")
                Text("Nieprawidłowe nagłówki długości: ${parser.invalidLengthHeaders}")
                Text("Inne poprawne ramki: ${parser.otherFrames} • pominięte bajty: ${parser.discardedBytes}")
                stats.lastError?.let { Text("Ostatni błąd: $it",color = MaterialTheme.colorScheme.error) }
                Text("Przerwy nie oznaczają znanej liczby utraconych ramek. Nie odtwarzamy brakujących próbek.",
                    style = MaterialTheme.typography.bodySmall)
                if (last != null) {
                    HorizontalDivider()
                    Text("Poprzedni kabel: " + String.format(Locale.US,"%04X:%04X",last.vendorId,last.productId) + " • ${last.name} • ${last.baud}")
                    Text("Poprzedni profil: " + (MeterProtocols.find(last.profileId)?.displayName ?: last.profileId),style = MaterialTheme.typography.bodySmall)
                    Text("Ponowienie tylko dla poprzedniego adresu i identyfikatorów, z weryfikacją numeru seryjnego, jeśli był dostępny. Nie wznawia alarmu ani zapisanej rejestracji.",style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Zamknij") } },
        dismissButton = { if (last != null) TextButton(onClick = onRetry, enabled = canRetry) { Text("Ponów połączenie") } })
}

private fun seconds(ms: Long): String = String.format(Locale.getDefault(),"%.1f s",ms/1000.0)
