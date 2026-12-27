package com.wadamski.ut61dconnect.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wadamski.ut61dconnect.model.AdvancedStatistics
import com.wadamski.ut61dconnect.model.HistogramBin
import com.wadamski.ut61dconnect.model.Ut61dReading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** Analyze a snapshot of the visible window, or the real samples between A/B. */
@Composable
fun AdvancedStatisticsDialog(
    windowSamples: List<Ut61dReading>,
    unit: String,
    onDismiss: () -> Unit,
    cursorSamples: List<Ut61dReading>? = null
) {
    // A live chart may continue to receive frames while the dialog is open.
    // Keep a consistent dataset for inspection and avoid recalculating it per frame.
    val windowSnapshot = remember { windowSamples.toList() }
    val cursorSnapshot = remember { cursorSamples?.toList() }
    val selectedUnit = remember { unit }
    var cursors by remember { mutableStateOf(cursorSnapshot != null) }
    val selectedCursor = cursors
    val selection = if (selectedCursor) cursorSnapshot.orEmpty() else windowSnapshot
    val result by produceState<Pair<Boolean, AdvancedStatistics>?>(null, selectedCursor) {
        value = null
        value = selectedCursor to withContext(Dispatchers.Default) { AdvancedStatistics.analyze(selection, selectedUnit) }
    }
    val stats = result?.takeIf { it.first == cursors }?.second
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(8.dp), shape = MaterialTheme.shapes.medium) {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Statystyki pomiarów", fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Zamknij") }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !cursors, onClick = { cursors = false }, label = { Text("Widoczne okno") })
                    if (cursorSnapshot != null) {
                        FilterChip(selected = cursors, onClick = { cursors = true }, label = { Text("Między A i B") })
                    }
                }
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Dane z chwili otwarcia. Odczyt USB może trwać dalej; żadne próbki nie są usuwane.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (stats == null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text("Obliczanie statystyk…")
                    } else {
                        StatisticsOverview(stats, selectedUnit)
                        val basic = stats.basic
                        if (basic != null) {
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Rozkład wartości", fontWeight = FontWeight.Bold)
                                    StatisticRow("Minimum", number(basic.min, selectedUnit))
                                    StatisticRow("Maksimum", number(basic.max, selectedUnit))
                                    StatisticRow("Średnia", number(basic.average, selectedUnit))
                                    StatisticRow("Mediana (P50)", number(stats.median, selectedUnit))
                                    StatisticRow("Odchylenie standardowe σ", number(basic.stdDev, selectedUnit))
                                    Text("σ dla wszystkich uwzględnionych ramek (dzielnik N).", style = MaterialTheme.typography.bodySmall)
                                    HorizontalDivider()
                                    StatisticRow("P05", number(stats.p05, selectedUnit))
                                    StatisticRow("P25", number(stats.p25, selectedUnit))
                                    StatisticRow("P75", number(stats.p75, selectedUnit))
                                    StatisticRow("P95", number(stats.p95, selectedUnit))
                                    Text("P95 to oszacowany próg 95. percentyla, P50 to mediana. Percentyle liczone z interpolacją rang.", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            HistogramCard(stats.histogram, basic.count, selectedUnit)
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Trend liniowy", fontWeight = FontWeight.Bold)
                                    val trend = stats.trend
                                    if (trend == null) {
                                        Text("Trend niedostępny: potrzeba co najmniej dwóch wartości o różnych czasach w jednym ciągłym odcinku.")
                                    } else {
                                        StatisticRow("Nachylenie", number(trend.slopePerSecond, "$selectedUnit/s"))
                                        val description = when {
                                            trend.slopePerSecond > 0.0 -> "Rosnący"
                                            trend.slopePerSecond < 0.0 -> "Malejący"
                                            else -> "Stały"
                                        }
                                        Text("$description • ${trend.count} ramek • ${number(trend.durationMs / 1000.0, "s")}")
                                    }
                                    Text("Regresja ostatniego spójnego odcinka z rzeczywistymi znacznikami czasu. Przerwy ≥5 s, HOLD i wartości nieliczbowe przerywają odcinek. Nie wypełniamy luk.", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        } else {
                            Text("Brak wartości liczbowych do analizy w wybranym zakresie.", fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatisticsOverview(stats: AdvancedStatistics, unit: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Jakość zakresu • $unit", fontWeight = FontWeight.Bold)
            StatisticRow("Wartości do analizy", "${stats.basic?.count ?: 0} / ${stats.totalCount}")
            StatisticRow("Czas od pierwszej do ostatniej ramki", number(stats.durationMs / 1000.0, "s"))
            StatisticRow("Przerwy ≥5 s", stats.gapCount.toString())
            StatisticRow("Pominięte odczyty HOLD", stats.heldCount.toString())
            StatisticRow("Pominięte OL / nieliczbowe", stats.invalidCount.toString())
            if (stats.incompatibleCount > 0) StatisticRow("Inna funkcja / jednostka", stats.incompatibleCount.toString())
            Text("Statystyki mają jednakową wagę dla każdej ważnej odebranej ramki. Liczba ramek nie określa częstotliwości fizycznego próbkowania miernika.",
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun HistogramCard(bins: List<HistogramBin>, validCount: Int, unit: String) {
    val largest = (bins.maxOfOrNull { it.count } ?: 0).coerceAtLeast(1)
    val color = MaterialTheme.colorScheme.primary
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text("Histogram • $unit", fontWeight = FontWeight.Bold)
            Text("Ile ważnych ramek wpada w dany przedział. Długość paska względem najliczniejszego przedziału.",
                style = MaterialTheme.typography.bodySmall)
            bins.forEachIndexed { index, bin ->
                val label = if (bin.lower == bin.upper) number(bin.lower, unit)
                    else "[${number(bin.lower)}; ${number(bin.upper)}${if (index == bins.lastIndex) "]" else ")"}"
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Text("${bin.count} (${String.format(Locale.getDefault(), "%.1f%%", bin.count * 100.0 / validCount)})",
                        style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                }
                Box(Modifier.fillMaxWidth().height(9.dp).background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small)) {
                    if (bin.count > 0) Box(Modifier.fillMaxHeight().fillMaxWidth(bin.count.toFloat() / largest)
                        .background(color, MaterialTheme.shapes.small))
                }
            }
        }
    }
}

@Composable
private fun StatisticRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Text(value, fontWeight = FontWeight.Medium)
    }
}

private fun number(value: Double?, unit: String = ""): String =
    if (value == null || !value.isFinite()) "–"
    else String.format(Locale.getDefault(), "%.5g", value) + if (unit.isBlank()) "" else " $unit"
