package com.wadamski.ut61dconnect.storage

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.wadamski.ut61dconnect.model.MeasurementChart
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Durable export of the selected saved series; CSV still contains every row. */
object MeasurementPng {
    fun write(chart: MeasurementChart, title: String, output: OutputStream) {
        val bitmap = Bitmap.createBitmap(1400, 900, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.color = Color.rgb(25, 35, 44)
            paint.textSize = 34f
            canvas.drawText(title, 40f, 55f, paint)
            paint.textSize = 24f
            canvas.drawText("Jednostka: ${chart.unit} | ${chart.validCount} pomiarów", 40f, 95f, paint)
            val x0 = 155f; val x1 = 1350f; val y0 = 140f; val y1 = 795f
            for (i in 0..4) {
                val y = y0 + (y1 - y0) * i / 4f
                paint.color = Color.LTGRAY; paint.strokeWidth = 1f
                canvas.drawLine(x0, y, x1, y, paint)
                paint.color = Color.DKGRAY; paint.textAlign = Paint.Align.RIGHT
                val value = chart.upperBound - (chart.upperBound - chart.lowerBound) * i / 4
                canvas.drawText(String.format(Locale.getDefault(), "%.5g", value), x0 - 12, y + 8, paint)
            }
            val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            for (i in 0..4) {
                val x = x0 + (x1 - x0) * i / 4f
                paint.color = Color.LTGRAY
                canvas.drawLine(x, y0, x, y1, paint)
                paint.color = Color.DKGRAY
                paint.textAlign = if (i == 0) Paint.Align.LEFT else if (i == 4) Paint.Align.RIGHT else Paint.Align.CENTER
                canvas.drawText(time.format(Date(chart.startTime + (chart.endTime-chart.startTime)*i/4)), x, y1+32, paint)
            }
            paint.color = Color.rgb(0, 115, 145); paint.strokeWidth = 3f
            var previous: Pair<Float, Float>? = null
            var previousTime: Long? = null
            for (sample in chart.samples) {
                val v = sample.value?.takeIf { it.isFinite() }
                if (v == null) { previous = null; previousTime = null; continue }
                val x = x0 + chart.xFraction(sample.timestamp) * (x1-x0)
                val y = y1 - chart.yFraction(v) * (y1-y0)
                if (previousTime?.let { sample.timestamp - it <= 5000 } == true) {
                    previous?.let { canvas.drawLine(it.first, it.second, x, y, paint) }
                }
                canvas.drawCircle(x,y,3f,paint)
                previous = x to y
                previousTime = sample.timestamp
            }
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) error("Nie można zapisać obrazu PNG.")
            output.flush()
        } finally {
            bitmap.recycle()
        }
    }
}
