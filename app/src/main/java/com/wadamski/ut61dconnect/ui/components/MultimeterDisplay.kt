package com.wadamski.ut61dconnect.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wadamski.ut61dconnect.model.Ut61dReading
import com.wadamski.ut61dconnect.model.ContinuityStatus
import com.wadamski.ut61dconnect.model.continuityStatus

@Composable
fun MultimeterDisplay(
    reading: Ut61dReading?,
    isConnected: Boolean,
    modifier: Modifier = Modifier,
    measurementPaused: Boolean = false,
    onExpand: (() -> Unit)? = null,
    autoHeld: Boolean = false
) {
    val displayBgColor = Color(0xFF0F1A15)
    val lcdAmberColor = Color(0xFFFFB300)
    val lcdInactiveColor = Color(0xFF26332B)
    val textWhite = Color(0xFFE0F2F1)

    CardScreenContainer(modifier = if (onExpand != null) modifier.clickable(onClickLabel = "Duży odczyt", onClick = onExpand) else modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(displayBgColor)
                .border(2.dp, Color(0xFF2D3E35), RoundedCornerShape(12.dp))
                .padding(16.dp)
        ) {
            // Header Badges Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BadgeItem(text = "AC", active = reading?.isAc ?: false, activeColor = lcdAmberColor, inactiveColor = lcdInactiveColor)
                    Spacer(modifier = Modifier.width(6.dp))
                    BadgeItem(text = "DC", active = reading?.isDc ?: false, activeColor = lcdAmberColor, inactiveColor = lcdInactiveColor)
                    Spacer(modifier = Modifier.width(6.dp))
                    BadgeItem(text = "AUTO", active = reading?.isAutoRange ?: false, activeColor = Color(0xFF64FFDA), inactiveColor = lcdInactiveColor)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (autoHeld) {
                        BadgeItem(text = "AUTO HOLD", active = true, activeColor = lcdAmberColor, inactiveColor = lcdInactiveColor)
                    } else if (reading?.isHold == true) {
                        BadgeItem(text = "HOLD", active = true, activeColor = Color(0xFFFF5252), inactiveColor = lcdInactiveColor)
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    if (reading?.isMax == true) {
                        BadgeItem(text = "MAX", active = true, activeColor = Color(0xFFFF9100), inactiveColor = lcdInactiveColor)
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    if (reading?.isMin == true) {
                        BadgeItem(text = "MIN", active = true, activeColor = Color(0xFF40C4FF), inactiveColor = lcdInactiveColor)
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    if (reading?.isRel == true) {
                        BadgeItem(text = "REL", active = true, activeColor = Color(0xFFE040FB), inactiveColor = lcdInactiveColor)
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    if (reading?.isLowBattery == true) {
                        BadgeItem(text = "BAT", active = true, activeColor = Color(0xFFFF1744), inactiveColor = lcdInactiveColor)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Main Digital Readout
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                val valueText = when {
                    !isConnected -> "OFF"
                    reading == null -> "---"
                    else -> reading.formattedValue
                }

                val unitText = if (isConnected && reading != null) reading.unit else ""

                Text(
                    text = valueText,
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = if (isConnected && reading != null) lcdAmberColor else textWhite.copy(alpha = 0.4f),
                    modifier = Modifier.weight(1f)
                )

                if (unitText.isNotEmpty()) {
                    Text(
                        text = unitText,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = lcdAmberColor,
                        modifier = Modifier.padding(bottom = 6.dp, start = 8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val continuity = reading?.continuityStatus()
            if (isConnected && continuity != null) {
                val (indicatorColor, label) = when {
                    autoHeld -> Color(0xFFFFB300) to "CIĄGŁOŚĆ • AUTO HOLD"
                    measurementPaused -> Color(0xFFFFB300) to "CIĄGŁOŚĆ • PAUZA"
                    reading?.isHold == true -> Color(0xFFFFB300) to "CIĄGŁOŚĆ • HOLD"
                    continuity == ContinuityStatus.CLOSED -> Color(0xFF00E676) to "CIĄGŁOŚĆ • OK"
                    continuity == ContinuityStatus.OPEN -> Color(0xFFB0BEC5) to "CIĄGŁOŚĆ • PRZERWA"
                    else -> Color(0xFFFFB300) to "CIĄGŁOŚĆ • NIEPEWNA"
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(14.dp).height(14.dp).clip(RoundedCornerShape(50)).background(indicatorColor))
                    Spacer(Modifier.width(8.dp))
                    Text(label, color = indicatorColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Spacer(Modifier.height(6.dp))
            }

            // Connection Indicator Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        !isConnected -> "ROZŁĄCZONY"
                        autoHeld -> "AUTO HOLD • ZAMROŻONY ODCZYT"
                        measurementPaused -> "POMIARY WSTRZYMANE"
                        reading == null -> "USB OTWARTE • BRAK DANYCH"
                        else -> "UNI-T UT61D+ • ODBIÓR"
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isConnected) Color(0xFF00E676) else Color(0xFFFF5252)
                )

                if (onExpand != null) {
                    Text("Powiększ ↗", fontSize = 11.sp, color = textWhite.copy(alpha = 0.8f))
                } else if (reading != null && reading.rawAscii.isNotBlank()) {
                    Text(
                        text = "RAW: ${reading.rawAscii.trim()}",
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = textWhite.copy(alpha = 0.5f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CardScreenContainer(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 6.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        content()
    }
}

@Composable
private fun BadgeItem(
    text: String,
    active: Boolean,
    activeColor: Color,
    inactiveColor: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) activeColor.copy(alpha = 0.2f) else inactiveColor)
            .border(1.dp, if (active) activeColor else Color.Transparent, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) activeColor else Color.Gray
        )
    }
}
