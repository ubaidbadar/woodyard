package app.woodyard.ui.components

import androidx.compose.foundation.layout.Spacer
import app.woodyard.ui.theme.WyMotion
import app.woodyard.ui.theme.WySize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.woodyard.ui.theme.Wy


/*
 * Skeleton loading, from "07 Loading and empty" on the States board:
 * "Grey shapes where the list will be. No spinner screens." / "The app never shows a blank page."
 *
 * Everything here is built from ONE piece, [Bone]. Each block below has the same size and
 * padding as the real thing it stands in for, so nothing jumps when the data arrives:
 *
 *   SkeletonList    rows in a white card       -> ListRow lists (default of QueryView)
 *   SkeletonStats   small white number cards   -> StatCard / SmallStat / Total cards
 *   SkeletonBanner  the green banner of Home   -> BannerCard
 *   SkeletonSummary the card on top of a page  -> SummaryCard
 *   SkeletonFigures numbers beside each other  -> CompactStats
 *   SkeletonLines   the lines of a bill        -> SumLine
 *   SkeletonTabs    tabs with rows under them  -> TabsCard
 *   SkeletonHeading, SkeletonChips, SkeletonButton, SkeletonActions
 *   SkeletonTiles   square photo tiles         -> slip photos
 *   SkeletonForm    boxes                      -> a form or sheet that waits for its defaults
 *
 * Colours are the design's: #EAECF0 (Wy.Line) for the main bar, #F2F4F7 (Wy.LineSoft) for the
 * second line. On the green banner the bars are see-through white. All read the dark theme too.
 */

/** On a banner the bones are white and see-through instead of grey. */
private val LocalOnBanner = compositionLocalOf { false }

/** The fade of the nearest skeleton block. Only the bones fade; cards and banners stay solid. */
private val LocalPulse = compositionLocalOf<() -> Float> { { 1f } }

/** One grey shape. [soft] = the lighter second line under a title. */
@Composable
fun Bone(modifier: Modifier = Modifier, soft: Boolean = false, shape: Shape = rounded(6)) {
    val color = when {
        LocalOnBanner.current -> Color.White.copy(alpha = if (soft) 0.16f else 0.24f)
        soft -> Wy.LineSoft
        else -> Wy.Line
    }
    val pulse = LocalPulse.current
    Spacer(modifier.graphicsLayer { alpha = pulse() }.clip(shape).background(color))
}

/**
 * Root of every skeleton block: one slow, gentle fade of its bones so it reads as "loading",
 * not as empty boxes. Screen readers hear "Loading" once instead of nothing.
 */
@Composable
private fun SkeletonBlock(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val alpha by rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 1f, targetValue = 0.55f,
        animationSpec = infiniteRepeatable(tween(WyMotion.Pulse, easing = LinearEasing), RepeatMode.Reverse),
        label = "skeletonAlpha",
    )
    CompositionLocalProvider(LocalPulse provides { alpha }) {
        Box(modifier.semantics { contentDescription = "Loading" }) { content() }
    }
}

/**
 * Grey rows in a white card, the same size as [ListRow]: round picture, name bar, shorter grey line.
 * [circle] = null when the rows have no picture. [inCard] = false for a header that sits on the page (a person's photo and name).
 */
@Composable
fun SkeletonList(rows: Int, modifier: Modifier = Modifier, circle: Dp? = 40.dp, inCard: Boolean = true) {
    SkeletonBlock(modifier) {
        if (inCard) Card { SkeletonRows(rows, circle) } else Column { SkeletonRows(rows, circle, padded = false) }
    }
}

@Composable
private fun SkeletonRows(rows: Int, circle: Dp?, padded: Boolean = true) {
    repeat(rows) { i ->
        Row(
            Modifier.fillMaxWidth().then(if (padded) Modifier.lineBelow(shown = i < rows - 1).padding(WySize.RowPadding) else Modifier),
            horizontalArrangement = Arrangement.spacedBy(if (padded) 12.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (circle != null) Bone(Modifier.size(circle), shape = CircleShape)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Bone(Modifier.fillMaxWidth(0.6f).height(12.dp))
                Bone(Modifier.fillMaxWidth(0.35f).height(10.dp), soft = true)
            }
            if (padded) Bone(Modifier.width(56.dp).height(12.dp))
        }
    }
}

/** Small white number cards, two in a row, like [StatCard]. */
@Composable
fun SkeletonStats(count: Int, modifier: Modifier = Modifier) {
    SkeletonBlock(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
            (0 until count).chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
                    row.forEach { _ ->
                        Card(Modifier.weight(1f), padding = WySize.PagePadding, spacing = WySize.FieldGap) {
                            Bone(Modifier.fillMaxWidth(0.7f).height(10.dp), soft = true)
                            Bone(Modifier.fillMaxWidth(0.5f).height(18.dp))
                        }
                    }
                }
            }
        }
    }
}

/** The green banner of Home with see-through bars: a label, the big number and two boxes. */
@Composable
fun SkeletonBanner(modifier: Modifier = Modifier) = SkeletonBlock(modifier) {
    CompositionLocalProvider(LocalOnBanner provides true) { BannerCard { SummaryBones(2, 52.dp) } }
}

/** The white card at the top of a page: a label, the big number, a [bar], some [lines] of a bill, then [figures] beside each other. */
@Composable
fun SkeletonSummary(modifier: Modifier = Modifier, figures: Int = 2, bar: Boolean = false, lines: Int = 0) = SkeletonBlock(modifier) {
    Card(padding = WySize.PagePadding, spacing = WySize.SectionGap) {
        SummaryBones(0, 0.dp)
        if (bar) BarBone()
        repeat(lines) { LineBones() }
        if (figures > 0) FigureBones(figures)
    }
}

/** Labels over their numbers, beside each other in one card: [CompactStats], and the totals of Stock (their [parts] below) and Trucks (a bar and [lines]). */
@Composable
fun SkeletonFigures(count: Int, parts: Int = 0, lines: Int = 0) = SkeletonBlock {
    Card(padding = WySize.PagePadding, spacing = WySize.SectionGap) {
        FigureBones(count)
        if (lines > 0) BarBone()
        repeat(lines) { LineBones() }
        if (parts > 0) FigureBones(parts)
    }
}

@Composable
private fun BarBone() = Bone(Modifier.fillMaxWidth().height(8.dp), soft = true, shape = Pill)

@Composable
private fun FigureBones(count: Int) = Row(horizontalArrangement = Arrangement.spacedBy(WySize.SectionGap)) {
    repeat(count) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
            Bone(Modifier.fillMaxWidth(0.6f).height(10.dp), soft = true)
            Bone(Modifier.fillMaxWidth(0.8f).height(14.dp))
        }
    }
}

/** The lines of a bill in a card: words at one side, a number at the other. */
@Composable
fun SkeletonLines(count: Int) = SkeletonBlock { Card(padding = WySize.PagePadding, spacing = WySize.SectionGap) { repeat(count) { LineBones() } } }

@Composable
private fun LineBones() = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Bone(Modifier.width(120.dp).height(12.dp), soft = true)
    Bone(Modifier.width(64.dp).height(12.dp))
}

/** The words of a [SectionHeader]. */
@Composable
fun SkeletonHeading() = SkeletonBlock(Modifier.closeToCard()) { Bone(Modifier.padding(vertical = 3.dp).width(110.dp).height(14.dp)) }

/** Wide buttons beside each other. */
@Composable
fun SkeletonButton(count: Int = 1) = SkeletonBlock {
    Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) { repeat(count) { Bone(Modifier.weight(1f).height(52.dp), shape = Pill) } }
}

/** The chips of a filter. */
@Composable
fun SkeletonChips() = SkeletonBlock {
    Row(horizontalArrangement = Arrangement.spacedBy(WySize.LabelGap)) { listOf(52, 84, 104).forEach { Bone(Modifier.width(it.dp).height(40.dp), shape = Pill) } }
}

/** The four white tiles of Home. */
@Composable
fun SkeletonActions() = SkeletonBlock {
    Row(horizontalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        repeat(4) {
            Column(Modifier.weight(1f).aspectRatio(1f).card(), Arrangement.spacedBy(WySize.LabelGap, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Bone(Modifier.size(22.dp))
                Bone(Modifier.width(44.dp).height(10.dp), soft = true)
            }
        }
    }
}

/** A [TabsCard]: its tabs, then [rows]. */
@Composable
fun SkeletonTabs(rows: Int) = SkeletonBlock {
    Card {
        Bone(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 2.dp).fillMaxWidth().height(48.dp), soft = true, shape = Pill)
        SkeletonRows(rows, 40.dp)
    }
}

@Composable
private fun SummaryBones(figures: Int, height: Dp) {
    Bone(Modifier.fillMaxWidth(0.4f).height(12.dp), soft = true)
    Bone(Modifier.fillMaxWidth(0.55f).height(28.dp), shape = rounded(8))
    if (figures > 0) Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
        repeat(figures) { Bone(Modifier.weight(1f).height(height), soft = true, shape = rounded(10)) }
    }
}

/** Square photo tiles, [columns] per row. */
@Composable
fun SkeletonTiles(count: Int, modifier: Modifier = Modifier) {
    SkeletonBlock(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
            (0 until count).chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
                    repeat(3) { Bone(Modifier.weight(1f).aspectRatio(1f), shape = rounded(14)) }
                }
            }
        }
    }
}

/** A form waiting for its starting values: [fields] boxes with a bar where the label stands. */
@Composable
fun SkeletonForm(fields: Int, modifier: Modifier = Modifier) {
    SkeletonBlock(modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(WySize.FormGap)) {
            repeat(fields) {
                Box(Modifier.fillMaxWidth().height(48.dp).background(Wy.Card, rounded(14)).border(1.dp, Wy.Border, rounded(14)).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                    Bone(Modifier.fillMaxWidth(0.45f).height(12.dp), soft = true)
                }
            }
        }
    }
}

/** The same for a form in cards, with so many [boxes] in each. */
@Composable
fun SkeletonFormCards(vararg boxes: Int = intArrayOf(2, 1, 2)) {
    boxes.forEach { FormCard { SkeletonForm(it) } }
}

/** A whole screen that is still waiting for data: its real top bar, then [content] skeletons, and with [save] the bar of its button. */
@Composable
fun SkeletonScreen(title: String, save: Boolean = false, content: @Composable () -> Unit = { SkeletonForm(3) }) {
    Screen(top = { TopBar(title) }, bottom = if (save) ({ ActionBar { SkeletonButton() } }) else null) { content() }
}
