package com.wadamski.ut61dconnect.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wadamski.ut61dconnect.model.Ut61dReading

/** Distance-readable meter display; the original reading and acquisition state remain untouched. */
@Composable
fun LargeReadingDialog(
    reading: Ut61dReading?,
    connected: Boolean,
    paused: Boolean,
    automationStatus: String?,
    alarmActive: Boolean,
    canSnapshot: Boolean,
    autoHeld: Boolean = false,
    onReleaseHold: () -> Unit = {},
    onTogglePause: () -> Unit,
    onSnapshot: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val view = LocalView.current
        DisposableEffect(view) {
            val previous = view.keepScreenOn
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = previous }
        }
        Surface(Modifier.fillMaxSize().padding(8.dp), color = Color(0xFF0F1A15),
            shape = MaterialTheme.shapes.large) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(12.dp)) {
                val value = when {
                    !connected -> "OFF"
                    reading == null -> "---"
                    else -> reading.formattedValue
                }
                val fontScale = LocalDensity.current.fontScale.coerceAtLeast(0.5f)
                val safeSize = minOf(
                    maxWidth.value / (value.length.coerceAtLeast(3) * 0.68f * fontScale),
                    maxHeight.value / (2.5f * fontScale),
                    180f
                ).coerceAtLeast(24f)
                val unit = reading?.unit.orEmpty()
                val activeColor = if (connected && reading != null) Color(0xFFFFB300) else Color(0xFF789087)
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Duży odczyt", color = Color(0xFFE0F2F1), fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = onDismiss) { Text("Zamknij", color = Color(0xFFE0F2F1)) }
                    }
                    Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        val flags = listOfNotNull(
                            if (reading?.isAc == true) "AC" else if (reading?.isDc == true) "DC" else null,
                            if (reading?.isAutoRange == true) "AUTO" else null,
                            if (reading?.isHold == true) "HOLD" else null,
                            if (reading?.isRel == true) "REL" else null
                        ).joinToString(" • ")
                        if (flags.isNotBlank()) Text(flags, color = Color(0xFF64FFDA), fontWeight = FontWeight.Bold)
                        Text(value, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                            fontSize = safeSize.sp, color = activeColor, maxLines = 1, overflow = TextOverflow.Clip)
                        if (connected && unit.isNotBlank()) {
                            Text(unit, fontSize = (safeSize * 0.35f).coerceAtMost(54f).sp,
                                color = activeColor, fontWeight = FontWeight.Bold)
                        }
                        Text(when {
                            !connected -> "ROZŁĄCZONY"
                            autoHeld -> "AUTO HOLD – ZAMROŻONY ODCZYT"
                            paused -> "PAUZA POMIARÓW"
                            reading == null -> "BRAK AKTUALNEGO ODCZYTU"
                            else -> "ODCZYT NA ŻYWO"
                        }, color = if (connected && reading != null && !paused && !autoHeld) Color(0xFF64FFDA) else Color(0xFFFFB300),
                            fontWeight = FontWeight.Bold)
                        if (!automationStatus.isNullOrBlank()) {
                            Text(automationStatus, color = if (alarmActive) Color(0xFFFF5252) else Color(0xFFE0F2F1),
                                fontWeight = FontWeight.Bold)
                        }
                    }
                    if (autoHeld) TextButton(onClick = onReleaseHold) { Text("Wznów wyświetlacz", color = Color(0xFFFFB300)) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onTogglePause, enabled = connected, modifier = Modifier.weight(1f)) {
                            Text(if (paused) "Wznów" else "Pauza", color = Color(0xFFE0F2F1))
                        }
                        Button(onClick = onSnapshot, enabled = canSnapshot, modifier = Modifier.weight(1f)) { Text("Snapshot") }
                    }
                }
            }
        }
    }
}
