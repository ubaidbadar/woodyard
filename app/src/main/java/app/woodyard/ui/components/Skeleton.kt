package app.woodyard.ui.components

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
import androidx.compose.foundation.layout.PaddingValues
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
 *   SkeletonBanner  the green banner           -> BannerCard
 *   SkeletonTiles   square photo tiles         -> slip photos
 *   SkeletonForm    label + field boxes        -> a form or sheet that waits for its defaults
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
    Box(modifier.graphicsLayer { alpha = pulse() }.clip(shape).background(color))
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
 * [inCard] = false for a header that sits on the page (a person's photo and name).
 */
@Composable
fun SkeletonList(rows: Int, modifier: Modifier = Modifier, circle: Dp = 40.dp, inCard: Boolean = true) {
    SkeletonBlock(modifier) {
        if (inCard) Card { SkeletonRows(rows, circle) } else Column { SkeletonRows(rows, circle, padded = false) }
    }
}

@Composable
private fun SkeletonRows(rows: Int, circle: Dp, padded: Boolean = true) {
    repeat(rows) { i ->
        Row(
            Modifier.fillMaxWidth().then(if (padded) Modifier.padding(horizontal = 14.dp, vertical = 12.dp) else Modifier),
            horizontalArrangement = Arrangement.spacedBy(if (padded) 12.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Bone(Modifier.size(circle), shape = CircleShape)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Bone(Modifier.fillMaxWidth(0.6f).height(12.dp))
                Bone(Modifier.fillMaxWidth(0.35f).height(10.dp), soft = true)
            }
            if (padded) Bone(Modifier.width(56.dp).height(12.dp))
        }
        if (padded && i < rows - 1) Box(Modifier.fillMaxWidth().height(1.dp).background(Wy.LineSoft))
    }
}

/** Small white number cards in a grid ([count] cards, [columns] per row), like [StatCard]. */
@Composable
fun SkeletonStats(count: Int, modifier: Modifier = Modifier, columns: Int = 2, lines: Int = 2) {
    SkeletonBlock(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            (0 until count).chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(if (columns > 2) 8.dp else 10.dp)) {
                    row.forEach { _ ->
                        Card(Modifier.weight(1f), padding = WySize.PagePadding, spacing = 10.dp) {
                            Bone(Modifier.fillMaxWidth(0.7f).height(10.dp), soft = true)
                            Bone(Modifier.fillMaxWidth(0.5f).height(18.dp))
                            if (lines > 2) Bone(Modifier.fillMaxWidth(0.8f).height(10.dp), soft = true)
                        }
                    }
                    repeat(columns - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * The green banner with see-through bars: a label, the big number, then either [pills] boxes
 * (Home, Day book) or a small bar chart of [chartBars] weeks (Reports).
 */
@Composable
fun SkeletonBanner(modifier: Modifier = Modifier, pills: Int = 2, chartBars: Int = 0) {
    SkeletonBlock(modifier) {
        CompositionLocalProvider(LocalOnBanner provides true) {
            BannerCard(spacing = 10.dp) {
                Bone(Modifier.fillMaxWidth(0.4f).height(12.dp), soft = true)
                Bone(Modifier.fillMaxWidth(0.55f).height(28.dp), shape = rounded(8))
                if (chartBars > 0) {
                    Bone(Modifier.fillMaxWidth(0.75f).height(10.dp), soft = true)
                    Row(Modifier.height(104.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                        repeat(chartBars) { i ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Bone(Modifier.fillMaxWidth().height((36 + 44 * ((i * 37) % 5) / 4).dp), soft = true, shape = rounded(8))
                                Bone(Modifier.width(20.dp).height(10.dp), soft = true)
                            }
                        }
                    }
                } else if (pills > 0) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(pills) { Bone(Modifier.weight(1f).height(52.dp), soft = true, shape = rounded(14)) }
                }
            }
        }
    }
}

/** Square photo tiles, [columns] per row. */
@Composable
fun SkeletonTiles(count: Int, modifier: Modifier = Modifier, columns: Int = 3) {
    SkeletonBlock(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (0 until count).chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(columns) { Bone(Modifier.weight(1f).aspectRatio(1f), shape = rounded(14)) }
                }
            }
        }
    }
}

/** A form waiting for its starting values: [fields] label bars over empty field boxes. */
@Composable
fun SkeletonForm(fields: Int, modifier: Modifier = Modifier) {
    SkeletonBlock(modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(fields) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Bone(Modifier.fillMaxWidth(0.3f).height(12.dp))
                    Box(Modifier.fillMaxWidth().height(48.dp).background(Wy.Card, rounded(14)).border(1.dp, Wy.Border, rounded(14)).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                        Bone(Modifier.fillMaxWidth(0.45f).height(12.dp), soft = true)
                    }
                }
            }
        }
    }
}

/** A whole screen that is still waiting for data: its real top bar, then [content] skeletons. */
@Composable
fun SkeletonScreen(title: String, content: @Composable () -> Unit = { SkeletonForm(3) }) {
    Screen(top = { TopBar(title) }) { content() }
}
