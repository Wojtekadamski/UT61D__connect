package com.wadamski.ut61dconnect

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.wadamski.ut61dconnect.model.Ut61dReading
import com.wadamski.ut61dconnect.ui.components.MeasurementChartView
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MeasurementChartInteractionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun zoomChangesWindowAndTapMovesCursor() {
        val readings = (0..10).reversed().map {
            Ut61dReading(it.toDouble(),it.toString(),"V",isDc=true,timestamp=1000L+it*1000L,measurementMode=2)
        }
        compose.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxWidth().height(400.dp)) {
                    MeasurementChartView(readings=readings,paused=false,isConnected=true,hasLiveReading=true,
                        expanded=false,onTogglePause={},onToggleExpand={},modifier=Modifier.fillMaxSize(),advancedMode=true)
                }
            }
        }
        fun textOf(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString { it.text }
        val original = textOf("chart_window_duration")
        compose.onNodeWithTag("chart_zoom_in").performScrollTo().performClick()
        compose.waitForIdle()
        assertNotEquals(original,textOf("chart_window_duration"))
        compose.onNodeWithTag("chart_zoom_out").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(original,textOf("chart_window_duration"))
        compose.onNodeWithText("Kursory").performScrollTo().performClick()
        compose.waitForIdle()
        val before = textOf("chart_cursor_values")
        compose.onNodeWithTag("measurement_chart_canvas").performScrollTo().performTouchInput {
            click(Offset(width*0.65f,height*0.5f))
        }
        compose.waitForIdle()
        assertNotEquals(before,textOf("chart_cursor_values"))

        // A remains in the middle; the rightmost line selects B directly,
        // without first pressing its chip. Drag B towards the center.
        val afterA = textOf("chart_cursor_values")
        compose.onNodeWithTag("measurement_chart_canvas").performScrollTo().performTouchInput {
            down(Offset(width*0.98f,height*0.5f))
            moveTo(Offset(width*0.30f,height*0.5f))
            up()
        }
        compose.waitForIdle()
        compose.onNodeWithText("Kursor B").performScrollTo().assertIsSelected()
        val afterB = textOf("chart_cursor_values")
        assertNotEquals(afterA,afterB)
        assertEquals(afterA.substringBefore(" • B:"),afterB.substringBefore(" • B:"))
    }

    @Test fun analysisDialogsOpenInAdvancedModeAndKeepRawValues() {
        val readings = listOf(20.0,20.1,20.0,110.0,20.0,20.1,20.0).mapIndexed { i,v ->
            Ut61dReading(v,v.toString(),"°C",timestamp=1000L+i*1000L,measurementMode=0x0A)
        }.reversed()
        val advanced = mutableStateOf(true)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxWidth().height(400.dp)) {
                    MeasurementChartView(readings=readings,paused=false,isConnected=true,hasLiveReading=true,
                        expanded=false,onTogglePause={},onToggleExpand={},modifier=Modifier.fillMaxSize(),advancedMode=advanced.value)
                }
            }
        }
        compose.onNodeWithText("Analiza danych").performScrollTo().performClick()
        compose.onNodeWithText("Statystyka i histogram").performClick()
        compose.onNodeWithText("Statystyki pomiarów").assertIsDisplayed()
        compose.onNodeWithText("Zamknij").performClick()
        compose.onNodeWithText("Analiza danych").performScrollTo().performClick()
        compose.onNodeWithText("Anomalie w oknie").performClick()
        compose.onNodeWithText("Analiza anomalii").assertIsDisplayed()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Podejrzane pojedyncze skoki: 1").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Zamknij").performClick()
        compose.runOnIdle { advanced.value = false; assertEquals(110.0, readings[3].value!!,0.0) }
        compose.onNodeWithText("Analiza danych").assertDoesNotExist()
    }

    @Test fun realCompactDashboardScrollAndLiveRecompositionKeepCursorTouch() {
        val readings = mutableStateOf((0..10).reversed().map {
            Ut61dReading(20.0,"20.0","°C",timestamp=1000L+it*1000L,measurementMode=0x0A)
        })
        val scroll = ScrollState(0)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxWidth().height(500.dp)) {
                    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                        Spacer(Modifier.height(480.dp))
                        MeasurementChartView(readings=readings.value,paused=false,isConnected=true,hasLiveReading=true,
                            expanded=false,onTogglePause={},onToggleExpand={},modifier=Modifier.fillMaxWidth(),
                            advancedMode=true,scrollWithParent=true)
                    }
                }
            }
        }
        fun showPlot() {
            // The new controls appear BELOW the chip after it is enabled. Scroll the
            // surrounding dashboard to bring the real plot and readouts into the viewport.
            compose.runOnIdle { scroll.dispatchRawDelta(scroll.maxValue.toFloat()) }
            compose.waitForIdle()
        }
        fun textOf(tag: String): String {
            val node = compose.onNodeWithTag(tag, useUnmergedTree = true)
            return try { node.fetchSemanticsNode().config[SemanticsProperties.Text].joinToString { it.text } }
            catch (e: AssertionError) { throw AssertionError("$tag missing after scrolling: ${compose.onRoot(useUnmergedTree = true).printToString(10)}",e) }
        }
        // The chip belongs to a horizontally scrollable row: performScrollTo alone
        // scrolls its nearest (horizontal) ancestor, not the surrounding dashboard.
        // Scroll the outer vertical page first, then tap only a displayed chip.
        showPlot()
        compose.onNodeWithText("Kursory").performScrollTo().assertIsDisplayed().performTouchInput { click() }
        compose.waitForIdle()
        compose.onNodeWithText("Kursory").assertIsSelected()
        showPlot()
        val before = textOf("chart_cursor_values")
        compose.onNodeWithTag("measurement_chart_canvas").performScrollTo().performTouchInput {
            click(Offset(width*0.48f,height*0.65f))
        }
        compose.waitForIdle()
        showPlot()
        val afterA = textOf("chart_cursor_values")
        assertNotEquals(before,afterA) // time changes even though every value is identical
        assertTrue(textOf("chart_touch_count").endsWith("1"))
        compose.runOnIdle {
            readings.value = listOf(readings.value.first().copy(timestamp=12_000L)) + readings.value
        }
        compose.onNodeWithTag("measurement_chart_canvas").performScrollTo().performTouchInput {
            down(Offset(width*0.98f,height*0.6f))
            moveTo(Offset(width*0.72f,height*0.4f))
            up()
        }
        compose.waitForIdle()
        showPlot()
        val afterB = textOf("chart_cursor_values")
        assertNotEquals(afterA,afterB)
        assertEquals(afterA.substringBefore(" • B:"),afterB.substringBefore(" • B:"))
        assertTrue(textOf("chart_touch_count").endsWith("2"))
        compose.onNodeWithText("Kursor B").performScrollTo().assertIsSelected()
    }
}
