package com.wadamski.ut61dconnect

import androidx.compose.foundation.layout.fillMaxSize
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
                MeasurementChartView(readings=readings,paused=false,isConnected=true,hasLiveReading=true,
                    expanded=false,onTogglePause={},onToggleExpand={},modifier=Modifier.fillMaxSize(),advancedMode=true)
            }
        }
        fun textOf(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString { it.text }
        val original = textOf("chart_window_duration")
        compose.onNodeWithTag("chart_zoom_in").performClick()
        compose.waitForIdle()
        assertNotEquals(original,textOf("chart_window_duration"))
        compose.onNodeWithTag("chart_zoom_out").performClick()
        compose.waitForIdle()
        assertEquals(original,textOf("chart_window_duration"))
        compose.onNodeWithText("Kursory").performClick()
        compose.waitForIdle()
        val before = textOf("chart_cursor_values")
        compose.onNodeWithTag("measurement_chart_canvas").performTouchInput {
            click(Offset(width*0.65f,height*0.5f))
        }
        compose.waitForIdle()
        assertNotEquals(before,textOf("chart_cursor_values"))
    }
}
