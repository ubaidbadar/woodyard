package app.woodyard.platform

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import app.woodyard.data.export.CellTone
import app.woodyard.data.export.Report
import app.woodyard.data.export.TileTone
import app.woodyard.platform.PdfColors.GREEN
import app.woodyard.platform.PdfColors.GREEN_BAND
import app.woodyard.platform.PdfColors.GREEN_DARK
import app.woodyard.platform.PdfColors.INK
import app.woodyard.platform.PdfColors.MUTED
import app.woodyard.platform.PdfColors.RED
import app.woodyard.platform.PdfColors.RED_SOFT
import app.woodyard.platform.PdfColors.RULE
import app.woodyard.platform.PdfColors.SOFT

/**
 * The phone look: one page 360 wide and as tall as its content, made for reading on a phone. Big figures, a card for
 * each workshop or a dated line for each entry, green for money or stock in and red for money out. A long report
 * continues on more pages of the same width.
 */
internal class PdfPhoneRenderer(private val report: Report, private val logo: Bitmap?) {
    private companion object {
        const val W = 360
        const val M = 20
        const val CONTENT = W - 2 * M
        const val TOP = 24
        const val FOOTER = 44
        const val MAX_BODY = 1250
        const val WHITE = 0xFFFFFFFF.toInt()
    }

    private val ink = PdfInk(report.urdu)

    /** One piece of the page. [height] includes the space above it; [keep] holds a heading with what follows. */
    private class Block(val height: Int, val keep: Boolean = false, val draw: (Canvas, Float) -> Unit)

    private fun block(gap: Int, content: Int, keep: Boolean = false, draw: (Canvas, Float) -> Unit) =
        Block(gap + content, keep) { c, y -> draw(c, y + gap) }

    private fun fit(paint: TextPaint, text: String, width: Int, min: Float = 9f): TextPaint {
        while (paint.measureText(text) > width && paint.textSize > min) paint.textSize -= 0.5f
        return paint
    }

    private fun raw(v: String) = v.trim('\u2066', '\u2069')
    private fun signed(prefix: String, v: String) = if (report.urdu) "\u2066$prefix${raw(v)}\u2069" else prefix + raw(v)

    private fun colorOf(tone: CellTone, v: String): Int = ink.toneColor(v, tone) ?: INK

    private fun header(first: Boolean): Block {
        if (first) {
            val name = ink.layout(report.businessName, ink.paint(16f, true), CONTENT - 56, Edge.Start, 2)
            val title = ink.layout(report.title, ink.paint(26f, true), CONTENT, Edge.Start, 3)
            val sub = if (report.subtitle.isNotBlank()) ink.layout(report.subtitle, ink.paint(13f, color = MUTED), CONTENT, Edge.Start, 3) else null
            val top = maxOf(44, name.height)
            return Block(top + 16 + title.height + (sub?.height ?: 0)) { c, y ->
                ink.mark(c, M.toFloat(), y + (top - 44) / 2f, 44f, W, logo, report.businessName)
                ink.draw(c, name, M + 56f, y + (top - name.height) / 2f, W)
                ink.draw(c, title, M.toFloat(), y + top + 16, W)
                if (sub != null) ink.draw(c, sub, M.toFloat(), y + top + 16 + title.height, W)
            }
        }
        val name = ink.layout(report.businessName, ink.paint(13f, true), CONTENT - 38, Edge.Start, 1)
        val line = ink.layout("${report.title} \u00b7 ${report.words.continuedTitle}", ink.paint(12f, color = MUTED), CONTENT, Edge.Start, 2)
        return Block(28 + 6 + line.height + 10) { c, y ->
            ink.mark(c, M.toFloat(), y, 28f, W, logo, report.businessName)
            ink.draw(c, name, M + 38f, y + (28 - name.height) / 2f, W)
            ink.draw(c, line, M.toFloat(), y + 34, W)
        }
    }

    private fun tileColors(tone: TileTone): Pair<Int, Int> = when (tone) {
        TileTone.Good -> GREEN to WHITE
        TileTone.Bad -> RED_SOFT to RED
        TileTone.Plain -> SOFT to INK
    }

    private fun tiles(): List<Block> {
        val out = ArrayList<Block>()
        val heroes = report.heroes.filter { it in report.totals.indices }
        fun tone(i: Int) = report.totalTones.getOrElse(i) { TileTone.Plain }
        if (heroes.size == 1) {
            val i = heroes.first()
            val (bg, fg) = tileColors(tone(i))
            val (label, value) = report.totals[i]
            val l = ink.layout(label, ink.paint(14f, color = fg), CONTENT - 32, Edge.Start, 2)
            val v = ink.layout(value, fit(ink.paint(32f, true, fg), value, CONTENT - 32, 16f), CONTENT - 32, Edge.Start, 1)
            val note = if (report.heroNote.isNotBlank()) ink.layout(report.heroNote, ink.paint(13f, color = fg), CONTENT - 32, Edge.Start, 2) else null
            val h = 16 + l.height + v.height + (note?.height ?: 0) + 16
            out += block(16, h) { c, y ->
                ink.rect(c, M.toFloat(), y, CONTENT.toFloat(), h.toFloat(), W, 18f, ink.fill(bg))
                ink.draw(c, l, M + 16f, y + 16, W)
                ink.draw(c, v, M + 16f, y + 16 + l.height, W)
                if (note != null) ink.draw(c, note, M + 16f, y + 16 + l.height + v.height, W)
            }
        } else {
            heroes.chunked(2).forEach { pair ->
                val width = (CONTENT - 10 * (pair.size - 1)) / pair.size
                val laid = pair.map { i ->
                    val (bg, fg) = tileColors(tone(i))
                    val (label, value) = report.totals[i]
                    Triple(bg, ink.layout(label, ink.paint(12.5f, color = fg), width - 28, Edge.Start, 2),
                        ink.layout(value, fit(ink.paint(19f, true, fg), value, width - 28, 11f), width - 28, Edge.Start, 1))
                }
                val h = 14 + laid.maxOf { it.second.height } + laid.maxOf { it.third.height } + 14
                out += block(10, h) { c, y ->
                    laid.forEachIndexed { k, (bg, l, v) ->
                        val x = (M + k * (width + 10)).toFloat()
                        ink.rect(c, x, y, width.toFloat(), h.toFloat(), W, 16f, ink.fill(bg))
                        ink.draw(c, l, x + 14, y + 14, W)
                        ink.draw(c, v, x + 14, y + 14 + laid.maxOf { it.second.height }, W)
                    }
                }
            }
        }
        // The other figures: small outlined boxes, three to a row.
        val small = report.totals.mapIndexedNotNull { i, t -> if (i in heroes) null else Triple(t.first, t.second, tone(i)) } +
            (if (report.chipsList) emptyList() else report.chips.map { Triple(it.first, it.second, TileTone.Plain) })
        small.chunked(3).forEach { row ->
            val width = (CONTENT - 8 * (row.size - 1)) / row.size
            val laid = row.map { (label, value, t) ->
                val color = when (t) { TileTone.Good -> GREEN_DARK; TileTone.Bad -> RED; TileTone.Plain -> INK }
                ink.layout(label, ink.paint(11f, color = MUTED), width - 20, Edge.Start, 2) to
                    ink.layout(value, fit(ink.paint(14f, true, color), value, width - 20, 9f), width - 20, Edge.Start, 1)
            }
            val labelHeight = laid.maxOf { it.first.height }
            val h = 9 + labelHeight + laid.maxOf { it.second.height } + 9
            out += block(10, h) { c, y ->
                laid.forEachIndexed { k, (l, v) ->
                    val x = (M + k * (width + 8)).toFloat()
                    ink.rect(c, x, y, width.toFloat(), h.toFloat(), W, 12f, ink.fill(WHITE))
                    ink.rect(c, x, y, width.toFloat(), h.toFloat(), W, 12f, ink.stroke(RULE, 1f))
                    ink.draw(c, l, x + 10, y + 9, W)
                    ink.draw(c, v, x + 10, y + 9 + labelHeight, W)
                }
            }
        }
        return out
    }

    private fun heading(text: String): Block {
        val l = ink.layout(text, ink.paint(16f, true), CONTENT, Edge.Start, 2)
        return block(22, l.height, keep = true) { c, y -> ink.draw(c, l, M.toFloat(), y, W) }
    }

    /** One card per workshop: its name and munn, then a line for each other column. */
    private fun cards(): List<Block> {
        val unit = report.header.getOrElse(1) { "" }.lowercase()
        val inner = CONTENT - 32
        return report.rows.map { row ->
            val cells = List(report.header.size) { row.getOrElse(it) { "" } }
            val (head, sub) = cells[0].titleAndDetail()
            val name = ink.layout(head, ink.paint(17f, true), inner - 108, Edge.Start, 2)
            val weight = cells.getOrElse(1) { "" } + " " + unit
            val value = ink.layout(weight, fit(ink.paint(19f, true, GREEN_DARK), weight, 100, 11f), 100, Edge.End, 1)
            val detail = sub?.let { ink.layout(it, ink.paint(12.5f, color = MUTED), inner, Edge.Start, 3) }
            val lines = (2 until cells.size).filter { cells[it].isNotBlank() }.map { i ->
                val tone = report.tones.getOrElse(i) { CellTone.Plain }
                val text = if (tone == CellTone.Bad) signed("\u2212", cells[i]) else cells[i]
                val l = ink.layout(report.header[i], ink.paint(14f, color = MUTED), inner / 2 - 4, Edge.Start, 2)
                val v = ink.layout(text, fit(ink.paint(14.5f, true, colorOf(tone, text)), text, inner / 2 - 4, 9f), inner / 2 - 4, Edge.End, 1)
                Triple(l, v, maxOf(l.height, v.height) + 12)
            }
            val top = maxOf(name.height, value.height)
            val h = 16 + top + (detail?.let { it.height + 2 } ?: 0) + 8 + lines.sumOf { it.third } + 6
            block(12, h) { c, y ->
                ink.rect(c, M.toFloat(), y, CONTENT.toFloat(), h.toFloat(), W, 18f, ink.fill(WHITE))
                ink.rect(c, M.toFloat(), y, CONTENT.toFloat(), h.toFloat(), W, 18f, ink.stroke(RULE, 1f))
                ink.draw(c, name, M + 16f, y + 16, W)
                ink.draw(c, value, M + 16f + inner - 100, y + 16, W)
                var cy = y + 16 + top
                if (detail != null) { ink.draw(c, detail, M + 16f, cy + 2, W); cy += detail.height + 2 }
                cy += 8
                lines.forEach { (l, v, rowHeight) ->
                    ink.line(c, M + 16f, cy, inner.toFloat(), W, ink.stroke(RULE, 1f))
                    val ty = cy + 6
                    ink.draw(c, l, M + 16f, ty, W)
                    ink.draw(c, v, M + 16f + inner / 2 + 4, ty, W)
                    cy += rowHeight
                }
            }
        }
    }

    /** One dated line per entry: day and month, what it was, and the amount with the balance under it. */
    private fun lines(): List<Block> {
        val flow = report.tones.indices.filter { report.tones[it] == CellTone.Good || report.tones[it] == CellTone.Bad }
        val balanceIndex = flow.maxOrNull()?.plus(1)?.takeIf { it < report.header.size }
        val amountWidth = if (flow.isEmpty()) 0 else 112
        val middle = CONTENT - 40 - 10 - (if (amountWidth > 0) amountWidth + 10 else 0)
        return report.rows.map { row ->
            val cells = List(report.header.size) { row.getOrElse(it) { "" } }
            val date = cells[0]
            val day = ink.layout(date.substringBefore(' '), ink.paint(19f, true), 40, Edge.Center, 1)
            val month = ink.layout(date.substringAfter(' ', ""), ink.paint(11.5f, color = MUTED), 40, Edge.Center, 1)
            val (head, sub) = cells.getOrElse(1) { "" }.titleAndDetail()
            val title = ink.layout(head, ink.paint(15f, true), middle, Edge.Start, 2)
            val detail = sub?.let { ink.layout(it, ink.paint(12.5f, color = MUTED), middle, Edge.Start, 3) }
            val amountIndex = flow.firstOrNull { cells[it].isNotBlank() }
            val amount = amountIndex?.let { i ->
                val good = report.tones[i] == CellTone.Good
                val text = if (good) signed("+", cells[i]) else signed("\u2212", cells[i])
                ink.layout(text, fit(ink.paint(16f, true, if (good) GREEN_DARK else RED), text, amountWidth, 10f), amountWidth, Edge.End, 1)
            }
            val balance = balanceIndex?.takeIf { cells[it].isNotBlank() }?.let { i ->
                ink.layout(report.header[i] + " " + cells[i], ink.paint(12f, color = MUTED), amountWidth, Edge.End, 1)
            }
            val textHeight = title.height + (detail?.height ?: 0)
            val rightHeight = (amount?.height ?: 0) + (balance?.height ?: 0)
            val h = maxOf(day.height + month.height, textHeight, rightHeight) + 24
            Block(h) { c, y ->
                ink.draw(c, day, M.toFloat(), y + 12, W)
                ink.draw(c, month, M.toFloat(), y + 12 + day.height, W)
                ink.draw(c, title, M + 50f, y + 12, W)
                if (detail != null) ink.draw(c, detail, M + 50f, y + 12 + title.height, W)
                if (amount != null) ink.draw(c, amount, (M + CONTENT - amountWidth).toFloat(), y + 12, W)
                if (balance != null) ink.draw(c, balance, (M + CONTENT - amountWidth).toFloat(), y + 12 + (amount?.height ?: 0), W)
                ink.line(c, M.toFloat(), y + h - 1, CONTENT.toFloat(), W, ink.stroke(RULE, 1f))
            }
        }
    }

    private fun number(s: String): Double =
        Regex("[0-9]+(\\.[0-9]+)?").find(s.replace(",", ""))?.value?.toDoubleOrNull() ?: 0.0

    /** People with their munn, each with a bar as long as their share of the biggest; or names and amounts, without bars. */
    private fun people(): List<Block> =
        if (!report.chipsList || report.chips.isEmpty()) emptyList() else amounts(report.chipsTitle, report.chips, bars = report.chipsValue.isBlank())

    /** Names with an amount each, under a heading. */
    private fun amounts(title: String, list: List<Pair<String, String>>, bars: Boolean): List<Block> {
        val unit = if (bars) " " + report.header.getOrElse(1) { "" }.lowercase() else ""
        val biggest = list.maxOf { number(it.second) }.takeIf { it > 0 } ?: 1.0
        val rows = list.map { (name, value) ->
            val n = ink.layout(name, ink.paint(15f), CONTENT - 110, Edge.Start, 2)
            val v = ink.layout(value + unit, ink.paint(15f, true), 100, Edge.End, 1)
            val share = (number(value) / biggest).coerceIn(0.0, 1.0)
            val h = 10 + maxOf(n.height, v.height) + (if (bars) 6 + 6 else 0) + 10
            Block(h) { c, y ->
                ink.draw(c, n, M.toFloat(), y + 10, W)
                ink.draw(c, v, (M + CONTENT - 100).toFloat(), y + 10, W)
                val by = y + 10 + maxOf(n.height, v.height) + 6
                if (bars) {
                    ink.rect(c, M.toFloat(), by, CONTENT.toFloat(), 6f, W, 3f, ink.fill(GREEN_BAND))
                    ink.rect(c, M.toFloat(), by, (CONTENT * share).toFloat().coerceAtLeast(6f), 6f, W, 3f, ink.fill(GREEN))
                }
                ink.line(c, M.toFloat(), y + h - 1, CONTENT.toFloat(), W, ink.stroke(RULE, 1f))
            }
        }
        return listOf(heading(title)) + rows
    }

    fun render(): ByteArray {
        val body = ArrayList<Block>()
        body += tiles()
        if (!report.dated && report.rows.isNotEmpty()) {
            if (report.sectionTitle.isNotBlank()) body += heading(report.sectionTitle)
            body += cards()
        } else {
            body += lines()
        }
        body += people()
        report.extras.forEach { body += amounts(it.title, it.rows, bars = false) }

        // Pack onto pages: a heading never ends a page without the block after it.
        val pages = ArrayList<MutableList<Block>>()
        var current = mutableListOf(header(first = true))
        var used = current.first().height
        body.forEach { b ->
            if (used + b.height > MAX_BODY && current.size > 1) {
                val carried = ArrayList<Block>()
                while (current.size > 1 && current.last().keep) carried.add(0, current.removeAt(current.lastIndex))
                pages.add(current)
                current = mutableListOf(header(first = false))
                current.addAll(carried)
                used = current.sumOf { it.height }
            }
            current.add(b)
            used += b.height
        }
        pages.add(current)

        val doc = PdfDocument()
        try {
            pages.forEachIndexed { index, blocks ->
                val height = TOP + blocks.sumOf { it.height } + FOOTER
                val page = doc.startPage(PdfDocument.PageInfo.Builder(W, height, index + 1).create())
                val c = page.canvas
                var y = TOP.toFloat()
                blocks.forEach { it.draw(c, y); y += it.height }
                val fy = (height - FOOTER + 14).toFloat()
                ink.line(c, M.toFloat(), fy, CONTENT.toFloat(), W, ink.stroke(RULE, 1f))
                val made = ink.layout(report.words.madeWith, ink.paint(11f, color = MUTED), CONTENT - 90, Edge.Start, 1)
                ink.draw(c, made, M.toFloat(), fy + 8, W)
                if (pages.size > 1) {
                    val no = ink.layout("${report.words.page} ${index + 1} ${report.words.of} ${pages.size}", ink.paint(11f, color = MUTED), 90, Edge.End, 1)
                    ink.draw(c, no, (M + CONTENT - 90).toFloat(), fy + 8, W)
                }
                doc.finishPage(page)
            }
            return doc.toBytes()
        } finally {
            doc.close()
        }
    }
}
