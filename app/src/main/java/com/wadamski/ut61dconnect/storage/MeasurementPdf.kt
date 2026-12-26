package com.wadamski.ut61dconnect.storage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.wadamski.ut61dconnect.model.MeasurementReport
import com.wadamski.ut61dconnect.model.MeasurementChart
import com.wadamski.ut61dconnect.model.SessionMarker
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Local A4 report for the chosen segment, with the original archive kept intact. */
object MeasurementPdf {
    fun write(report: MeasurementReport, photo: ByteArray?, output: OutputStream) {
        val document = PdfDocument()
        val layout = Layout(document)
        try {
            try {
                val summary = report.summary
                val details = summary.details
                layout.heading(details.name.ifBlank { summary.title })
                layout.paragraph("Projekt: " + details.project.ifBlank { "—" })
                layout.paragraph("Rodzaj: ${summary.title} | zapis: ${date(summary.savedAt)}")
                layout.paragraph("ID: ${summary.id}",small=true)
                layout.paragraph("Cały zapis: ${summary.count} ramek | ${summary.units.joinToString()} | ${date(summary.firstTime)} – ${date(summary.lastTime)}")
                layout.section("Segment ${report.segmentIndex+1} z ${report.segmentCount}")
                layout.paragraph("Raport przedstawia tylko wybrany segment; pełne surowe dane: eksport CSV lub JSON.",small=true)
                val first = report.original.first()
                val last = report.original.last()
                layout.paragraph("Czas: ${date(first.timestamp)} – ${date(last.timestamp)}")
                layout.paragraph("Funkcja: ${report.key.label} | tryb: ${report.key.mode?.let { String.format(Locale.US,"0x%02X",it) } ?: "—"}")
                layout.paragraph("Jednostki oryginalne: ${report.original.map { it.unit }.distinct().joinToString()}")
                layout.paragraph("Ostatni odczyt: ${last.formattedValue} ${last.unit}" + if (last.isHold) " (HOLD)" else "")
                layout.paragraph("Ramki: ${report.original.size} | HOLD: ${report.holdCount} | OL / nieliczbowe bez HOLD: ${report.nonNumericCount}")
                layout.section("Statystyki i wykres")
                val stats = report.statistics
                if (stats != null) {
                    layout.paragraph("Wspólna jednostka: ${report.key.unit} | ważne wartości: ${stats.count}")
                    layout.paragraph("MIN ${n(stats.min)}   MAX ${n(stats.max)}   ŚR ${n(stats.average)}   σ ${n(stats.stdDev)}")
                    report.delta?.let { layout.paragraph("Zmiana ostatni − pierwszy: ${n(it)} ${report.key.unit}") }
                    report.endpointRate?.let { layout.paragraph("Średnie tempo między końcami: ${n(it)} ${report.key.unit}/s") }
                    report.chart?.let { layout.chart(it,report.markers) }
                    layout.paragraph("Przerwy >5 s, HOLD i wartości nieliczbowe nie są łączone. Statystyki nie obejmują HOLD.",small=true)
                } else layout.paragraph("Brak wartości liczbowych do wyliczenia statystyk i wykresu.")
                layout.section("Notatki")
                layout.paragraph(details.notes.ifBlank { "Brak notatek." })
                layout.section("Znaczniki wybranego segmentu")
                if (report.markers.isEmpty()) layout.paragraph("Brak znaczników.")
                report.markers.forEachIndexed { index, marker ->
                    layout.paragraph("${index+1}. ${date(marker.timestamp)} — ${marker.label}")
                }
                if (photo != null) {
                    layout.section("Zdjęcie badanego urządzenia")
                    layout.photo(photo)
                }
                layout.paragraph("Raport pomocniczy z zapisanych danych miernika; nie jest świadectwem wzorcowania ani potwierdzeniem bezpieczeństwa instalacji.",small=true)
            } finally { layout.finish() }
            document.writeTo(output)
            output.flush()
        } finally { document.close(); layout.recyclePhoto() }
    }

    private class Layout(private val doc: PdfDocument) {
        private val width = 595
        private val height = 842
        private val left = 40f
        private val right = 555f
        private val bottom = 788f
        private val navy = Color.rgb(24,44,66)
        private val blue = Color.rgb(0,115,145)
        private val gray = Color.rgb(90,102,112)
        private val amber = Color.rgb(196,115,10)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var retainedPhoto: Bitmap? = null
        private var page: PdfDocument.Page? = null
        private var pageNumber = 0
        private var y = 0f
        private val canvas: Canvas get() = checkNotNull(page).canvas

        init { nextPage() }

        private fun nextPage() {
            finish()
            pageNumber++
            page = doc.startPage(PdfDocument.PageInfo.Builder(width,height,pageNumber).create())
            canvas.drawColor(Color.WHITE)
            paint.color = navy
            canvas.drawRect(0f,0f,width.toFloat(),54f,paint)
            text("UT61D+ CONNECT   /   RAPORT POMIARÓW",left,34f,14f,Color.WHITE,bold=true)
            y = 78f
        }

        fun finish() {
            val current = page ?: return
            paint.color = Color.LTGRAY
            paint.strokeWidth = 0.6f
            current.canvas.drawLine(left,805f,right,805f,paint)
            text("UT61D+ Connect • raport lokalny",left,821f,9f,gray)
            text("Strona $pageNumber",right,821f,9f,gray,align=Paint.Align.RIGHT)
            doc.finishPage(current)
            page = null
        }

        private fun ensure(space: Float) { if (y + space > bottom) nextPage() }

        private fun text(value: String, x: Float, y: Float, size: Float, color: Int = navy,
            bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) {
            paint.color = color
            paint.textSize = size
            paint.typeface = if (bold) Typeface.create("sans-serif",Typeface.BOLD) else Typeface.create("sans-serif",Typeface.NORMAL)
            paint.textAlign = align
            canvas.drawText(value,x,y,paint)
            paint.textAlign = Paint.Align.LEFT
        }

        fun heading(value: String) = wrap(value,21f,navy,true,28f)
        fun section(value: String) {
            ensure(50f)
            y += 14f
            wrap(value,15f,blue,true,22f)
            paint.color = Color.rgb(215,225,230)
            paint.strokeWidth = 0.7f
            canvas.drawLine(left,y-2,right,y-2,paint)
            y += 7f
        }

        fun paragraph(value: String, small: Boolean = false) =
            wrap(value,if (small) 10f else 12f,if (small) gray else navy,false,if (small) 15f else 18f)

        /** Bounded user labels and notes wrap across pages rather than clipping. */
        private fun wrap(value: String,size: Float,color: Int,bold: Boolean,step: Float) {
            value.replace("\r\n","\n").replace('\r','\n').split('\n').forEach { paragraph ->
                var rest = paragraph.replace('\t',' ')
                if (rest.isEmpty()) { ensure(step); y += step }
                while (rest.isNotEmpty()) {
                    paint.textSize = size
                    paint.typeface = Typeface.create("sans-serif",if (bold) Typeface.BOLD else Typeface.NORMAL)
                    var take = paint.breakText(rest,true,right-left,null).coerceIn(1,rest.length)
                    if (take < rest.length) {
                        val space = rest.lastIndexOf(' ',take-1)
                        if (space > 0) take = space
                        else if (take > 1 && Character.isHighSurrogate(rest[take-1])) take--
                    }
                    val line = rest.take(take).trimEnd()
                    ensure(step)
                    text(line,left,y,size,color,bold)
                    y += step
                    rest = rest.drop(take).trimStart()
                }
            }
        }

        fun chart(chart: MeasurementChart,markers: List<SessionMarker>) {
            ensure(245f)
            val x0 = left+66f; val x1 = right-8f
            val y0 = y+12f; val y1 = y+207f
            for (i in 0..4) {
                val cy = y0+(y1-y0)*i/4f
                paint.color = Color.LTGRAY; paint.strokeWidth = .5f
                canvas.drawLine(x0,cy,x1,cy,paint)
                text(n(chart.upperBound-(chart.upperBound-chart.lowerBound)*i/4),x0-6,cy+3,9f,gray,align=Paint.Align.RIGHT)
            }
            for (i in 0..2) {
                val x = x0+(x1-x0)*i/2f
                paint.color = Color.LTGRAY; paint.strokeWidth = .5f
                canvas.drawLine(x,y0,x,y1,paint)
                val timestamp = chart.startTime+(chart.endTime-chart.startTime)*i/2
                val time = SimpleDateFormat("HH:mm:ss",Locale.getDefault()).format(Date(timestamp))
                text(time,x,y1+14,9f,gray,align=when(i){0->Paint.Align.LEFT;2->Paint.Align.RIGHT;else->Paint.Align.CENTER})
            }
            markers.forEach { marker ->
                if (marker.timestamp in chart.startTime..chart.endTime) {
                    val x = x0+chart.xFraction(marker.timestamp)*(x1-x0)
                    paint.color = amber; paint.strokeWidth = .8f
                    canvas.drawLine(x,y0,x,y1,paint)
                    canvas.drawCircle(x,y0,2f,paint)
                }
            }
            var prev: Pair<Float,Float>? = null
            var prevTime: Long? = null
            paint.color = blue; paint.strokeWidth = 1.1f
            for (sample in chart.samples) {
                val v = sample.value?.takeIf { it.isFinite() }
                if (v == null) { prev = null; prevTime = null; continue }
                val x = x0+chart.xFraction(sample.timestamp)*(x1-x0)
                val cy = y1-chart.yFraction(v)*(y1-y0)
                if (prevTime?.let { sample.timestamp-it <= 5000 } == true) {
                    prev?.let { canvas.drawLine(it.first,it.second,x,cy,paint) }
                }
                canvas.drawCircle(x,cy,1.3f,paint)
                prev = x to cy
                prevTime = sample.timestamp
            }
            if (markers.isNotEmpty()) text("Pomarańczowe linie: znaczniki czasu",x0,y1+30,9f,amber)
            y += 245f
        }

        fun photo(bytes: ByteArray) {
            val bitmap = BitmapFactory.decodeByteArray(bytes,0,bytes.size)
            if (bitmap == null) { paragraph("Nie można odczytać zdjęcia."); return }
            retainedPhoto = bitmap
            run {
                val scale = minOf((right-left)/bitmap.width,310f/bitmap.height)
                val w = bitmap.width*scale
                val h = bitmap.height*scale
                ensure(h+16f)
                paint.isFilterBitmap = true
                canvas.drawBitmap(bitmap,null,RectF(left,y,left+w,y+h),paint)
                y += h+16f
            }
        }

        fun recyclePhoto() { retainedPhoto?.recycle(); retainedPhoto = null }
    }

    private fun n(value: Double) = String.format(Locale.getDefault(),"%.6g",value)
    private fun date(time: Long) = SimpleDateFormat("dd.MM.yyyy HH:mm:ss z",Locale.getDefault()).format(Date(time))
}
