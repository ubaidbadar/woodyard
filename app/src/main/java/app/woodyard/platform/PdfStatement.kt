package app.woodyard.platform

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import app.woodyard.data.export.CellTone
import app.woodyard.data.export.Report
import app.woodyard.data.export.TileTone
import app.woodyard.platform.PdfColors.BAND
import app.woodyard.platform.PdfColors.GREEN_BAND
import app.woodyard.platform.PdfColors.GREEN_DARK
import app.woodyard.platform.PdfColors.GREEN_SOFT
import app.woodyard.platform.PdfColors.INK
import app.woodyard.platform.PdfColors.MUTED
import app.woodyard.platform.PdfColors.RED
import app.woodyard.platform.PdfColors.RED_SOFT
import app.woodyard.platform.PdfColors.RULE
import app.woodyard.platform.PdfColors.SOFT
import java.io.ByteArrayOutputStream

/**
 * The formal look: small A5 pages, a line under the header, the details as one plain line under the title, a
 * strip of figures, then a table whose header and totals row are rounded at the top and bottom. Money in is green,
 * money out is red. Long tables continue on more pages with the header row repeated.
 */
internal class PdfStatementRenderer(private val report: Report, private val logo: Bitmap?) {
    private companion object {
        const val W = 420
        const val H = 595
        const val M = 18
        const val CONTENT = W - 2 * M
        const val BOTTOM = H - 50
        const val CELL_PAD = 5
        const val COLUMN_GAP = 4
    }

    private val ink = PdfInk(report.urdu)
    private val body = ink.paint(10f)
    private val head = ink.paint(8.5f, true, MUTED)
    private val small = ink.paint(8.5f, color = MUTED)
    private val titlePaint = ink.paint(20f, true)
    private val subtitlePaint = ink.paint(10f, color = MUTED)
    private val rule = ink.stroke(RULE, 1f)

    private lateinit var doc: PdfDocument
    private var page: PdfDocument.Page? = null
    private val canvas: Canvas get() = checkNotNull(page).canvas
    private var pageNumber = 0
    private var totalPages = 0
    private var y = 0f

    /** Counts the pages first so every footer can say "Page 2 of 3". */
    fun render(): ByteArray {
        run(0)
        return run(pageNumber)
    }

    private fun run(total: Int): ByteArray {
        totalPages = total
        pageNumber = 0
        doc = PdfDocument()
        try {
            newPage(continued = false)
            intro()
            table(report.header, report.weights, report.tones, report.rows, report.totalsRow, report.textColumns, roundLast = report.totalsRow.isEmpty(), repeat = true)
            chipsTable()
            finishPage()
            return ByteArrayOutputStream().use { doc.writeTo(it); it.toByteArray() }
        } finally {
            finishPage()
            doc.close()
        }
    }

    private fun finishPage() {
        page?.let(doc::finishPage)
        page = null
    }

    private fun newPage(continued: Boolean) {
        finishPage()
        page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, ++pageNumber).create())
        y = 16f
        val markSize = 34f
        val right = ink.layout(report.words.kind, ink.paint(8.5f, true, GREEN_DARK).apply { if (!report.urdu) letterSpacing = 0.1f }, 150, Edge.End, 1)
        val printed = ink.layout(report.words.printed, ink.paint(9.5f, color = MUTED), 150, Edge.End, 1)
        val rightHeight = right.height + printed.height
        val nameWidth = CONTENT - markSize.toInt() - 10 - 150 - 8
        val name = ink.layout(report.businessName, ink.paint(14f, true), nameWidth, Edge.Start, 2)
        val headerHeight = maxOf(markSize, name.height.toFloat(), rightHeight.toFloat())
        ink.mark(canvas, M.toFloat(), y + (headerHeight - markSize) / 2f, markSize, W, logo, report.businessName)
        ink.draw(canvas, name, M + markSize + 10, y + (headerHeight - name.height) / 2f, W)
        ink.draw(canvas, right, (M + CONTENT - 150).toFloat(), y + (headerHeight - rightHeight) / 2f, W)
        ink.draw(canvas, printed, (M + CONTENT - 150).toFloat(), y + (headerHeight - rightHeight) / 2f + right.height, W)
        y += headerHeight + 8
        ink.line(canvas, M.toFloat(), y, CONTENT.toFloat(), W, rule)
        y += 8
        // Footer on every page: the note, and which page of how many.
        val pageText = if (totalPages > 0) "${report.words.page} $pageNumber ${report.words.of} $totalPages" else "${report.words.page} $pageNumber"
        val pageLayout = ink.layout(pageText, small, 90, Edge.End, 1)
        val note = ink.layout(report.words.note, small, CONTENT - 100, Edge.Start, 2)
        val footerTop = (H - 10 - maxOf(pageLayout.height, note.height)).toFloat()
        ink.draw(canvas, note, M.toFloat(), footerTop, W)
        ink.draw(canvas, pageLayout, (M + CONTENT - 90).toFloat(), footerTop, W)
        if (continued) {
            val line = ink.layout("${report.title} \u00b7 ${report.words.continuedTitle}", subtitlePaint, CONTENT, Edge.Start, 2)
            ink.draw(canvas, line, M.toFloat(), y, W)
            y += line.height + 4
        }
    }

    private fun intro() {
        val title = ink.layout(report.title, titlePaint, CONTENT, Edge.Start, 2)
        ink.draw(canvas, title, M.toFloat(), y, W)
        y += title.height
        if (report.subtitle.isNotBlank()) {
            val sub = ink.layout(report.subtitle, subtitlePaint, CONTENT, Edge.Start, 3)
            ink.draw(canvas, sub, M.toFloat(), y, W)
            y += sub.height
        }
        y += 8
        strip()
        figures()
    }

    /** The figures as separate tiles; the last one is tinted by its colour. */
    private fun strip() {
        val items = report.totals
        if (items.isEmpty()) return
        val gap = 6
        val width = (CONTENT - gap * (items.size - 1)) / items.size
        val labels = items.map { ink.layout(it.first, small, width - 18, Edge.Start, 2) }
        val values = items.mapIndexed { i, (_, v) ->
            val tone = report.totalTones.getOrElse(i) { TileTone.Plain }
            val paint = ink.paint(12f, true, when (tone) { TileTone.Good -> GREEN_DARK; TileTone.Bad -> RED; TileTone.Plain -> INK })
            while (paint.measureText(v) > width - 18 && paint.textSize > 7f) paint.textSize -= 0.5f
            paint
        }
        val labelHeight = labels.maxOf { it.height }
        val valueHeight = values.maxOf { (it.descent() - it.ascent()).toInt() }
        val height = 5 + labelHeight + valueHeight + 5
        items.forEachIndexed { i, (_, v) ->
            val x = (M + i * (width + gap)).toFloat()
            val tone = report.totalTones.getOrElse(i) { TileTone.Plain }
            val tint = if (i == items.lastIndex) when (tone) { TileTone.Good -> GREEN_SOFT; TileTone.Bad -> RED_SOFT; TileTone.Plain -> SOFT } else SOFT
            ink.rect(canvas, x, y, width.toFloat(), height.toFloat(), W, 8f, ink.fill(tint))
            ink.draw(canvas, labels[i], x + 9, y + 5, W)
            val valueLayout = ink.layout(v, values[i], width - 18, Edge.Start, 1)
            ink.draw(canvas, valueLayout, x + 9, y + 5 + labelHeight.toFloat(), W)
        }
        y += height + 6
    }

    /** A few stock figures in one line, such as bought, sold and in stock now. */
    private fun figures() {
        if (report.chipsList || report.chips.isEmpty()) return
        val width = CONTENT / report.chips.size
        val layouts = report.chips.map { (name, value) ->
            val text = android.text.SpannableString("$name $value")
            text.setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), name.length + 1, text.length, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(android.text.style.ForegroundColorSpan(INK), name.length + 1, text.length, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            ink.layout(text, ink.paint(10f, color = MUTED), width, Edge.Start, 2)
        }
        layouts.forEachIndexed { i, l -> ink.draw(canvas, l, (M + i * width).toFloat(), y, W) }
        y += layouts.maxOf { it.height } + 4
    }

    private fun chipsTable() {
        if (!report.chipsList || report.chips.isEmpty()) return
        if (y + 70 > BOTTOM) newPage(continued = true)
        val heading = ink.layout(report.chipsTitle, ink.paint(11f, true), CONTENT, Edge.Start, 1)
        y += 8
        ink.draw(canvas, heading, M.toFloat(), y, W)
        y += heading.height
        table(
            listOf(report.chipsHeader, report.header.getOrElse(1) { "" }), listOf(70, 30), listOf(CellTone.Plain, CellTone.Plain),
            report.chips.map { listOf(it.first, it.second) }, emptyList(), 1, roundLast = true, repeat = false,
        )
    }

    private fun roundedBand(top: Float, height: Float, color: Int, roundTop: Boolean, roundBottom: Boolean) {
        val l = M.toFloat()
        val r = 8f
        val path = Path().apply {
            addRoundRect(
                RectF(l, top, l + CONTENT, top + height),
                floatArrayOf(
                    if (roundTop) r else 0f, if (roundTop) r else 0f, if (roundTop) r else 0f, if (roundTop) r else 0f,
                    if (roundBottom) r else 0f, if (roundBottom) r else 0f, if (roundBottom) r else 0f, if (roundBottom) r else 0f,
                ),
                Path.Direction.CW,
            )
        }
        canvas.drawPath(path, ink.fill(color))
    }

    private fun table(
        header: List<String>, weights: List<Int>, tones: List<CellTone>, rows: List<List<String>>, totals: List<String>,
        textColumns: Int, roundLast: Boolean, repeat: Boolean,
    ) {
        val count = header.size
        if (count == 0) return
        val sum = (weights.takeIf { it.size == count } ?: List(count) { 1 }).sum()
        val w = weights.takeIf { it.size == count } ?: List(count) { 1 }
        val room = CONTENT - 2 * CELL_PAD - COLUMN_GAP * (count - 1)
        val widths = w.map { room * it / sum }
        val xs = widths.indices.map { i -> M + CELL_PAD + widths.take(i).sum() + COLUMN_GAP * i }
        fun edge(i: Int) = if (i < textColumns) Edge.Start else Edge.End
        fun toneOf(i: Int) = tones.getOrElse(i) { CellTone.Plain }

        fun drawRow(cells: List<CharSequence>, background: Int?, roundTop: Boolean, roundBottom: Boolean, maxLines: Int?) {
            val layouts = cells.mapIndexed { i, c -> ink.layout(c, body, widths[i], edge(i), maxLines) }
            val height = layouts.maxOf { it.height } + 7f
            val top = y
            if (background != null) roundedBand(top, height, background, roundTop, roundBottom)
            layouts.forEachIndexed { i, l -> ink.draw(canvas, l, xs[i].toFloat(), top + 3f, W) }
            y += height
        }

        fun headerRow() {
            val layouts = header.mapIndexed { i, h -> ink.layout(h, head, widths[i], edge(i), 2) }
            val height = layouts.maxOf { it.height } + 7f
            roundedBand(y, height, BAND, roundTop = true, roundBottom = false)
            layouts.forEachIndexed { i, l -> ink.draw(canvas, l, xs[i].toFloat(), y + 3f, W) }
            y += height
        }

        fun rowHeight(row: List<String>): Float {
            val layouts = row.mapIndexed { i, c -> ink.layout(ink.cell(c, toneOf(i), titleColumn = i == textColumns - 1), body, widths[i], edge(i), 4) }
            return layouts.maxOf { it.height } + 7f
        }

        if (y + 60 > BOTTOM) newPage(continued = true)
        headerRow()
        rows.forEachIndexed { index, row ->
            val padded = List(count) { row.getOrElse(it) { "" } }
            if (y + rowHeight(padded) > BOTTOM) {
                if (repeat) {
                    val note = ink.layout(report.words.continued, ink.paint(9f, color = MUTED), CONTENT, Edge.Center, 1)
                    ink.draw(canvas, note, M.toFloat(), y + 6, W)
                }
                newPage(continued = true)
                headerRow()
            }
            val last = index == rows.lastIndex && totals.isEmpty()
            drawRow(
                padded.mapIndexed { i, c -> ink.cell(c, toneOf(i), titleColumn = i == textColumns - 1) },
                if (index % 2 == 0) SOFT else null, roundTop = false, roundBottom = last && roundLast, maxLines = 4,
            )
        }
        if (totals.isNotEmpty()) {
            val padded = List(count) { totals.getOrElse(it) { "" } }
            val bold = padded.mapIndexed { i, c -> ink.cell(c, if (i >= textColumns) toneOf(i) else CellTone.Plain, titleColumn = true) }
            val height = bold.mapIndexed { i, c -> ink.layout(c, body, widths[i], edge(i), 2).height }.maxOf { it } + 7f
            if (y + height > BOTTOM) {
                newPage(continued = true)
                headerRow()
            }
            drawRow(bold, GREEN_BAND, roundTop = false, roundBottom = true, maxLines = 2)
        }
    }
}
