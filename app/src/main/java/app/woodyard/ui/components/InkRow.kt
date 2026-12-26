package app.woodyard.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.VerticalAlignmentLine
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.woodyard.ui.icons.WyIconPath

/*
 * A small icon has a wide area around it for the finger. Lined up by those areas, icons stand in from the cards, each one by
 * another amount. So an icon says where it is really drawn ([ink]), and an [InkRow] lines up what is seen.
 */
private val InkStart = VerticalAlignmentLine { a, b -> minOf(a, b) }
private val InkEnd = VerticalAlignmentLine { a, b -> maxOf(a, b) }

/** What is seen starts and ends this far inside. */
internal fun Modifier.ink(start: Dp, end: Dp) = layout { measurable, constraints ->
    val part = measurable.measure(constraints)
    layout(part.width, part.height, mapOf(InkStart to start.roundToPx(), InkEnd to part.width - end.roundToPx())) { part.place(0, 0) }
}

/** An [icon] of [size] in the middle of a tap area as wide as [area]. */
internal fun Modifier.ink(icon: WyIconPath, size: Dp, area: Dp): Modifier {
    val around = (area - size) / 2
    return ink(around + size * icon.drawn.start, around + size * (1f - icon.drawn.endInclusive))
}

/** Between two things in a header, as they are seen. */
private val Gap = 20.dp

/**
 * Icons and short words side by side. This is as wide as what is seen, so it starts and ends in line with the cards; the tap
 * areas stay as large as they are and reach over its edges. [before] is the room in front of it when something is in it.
 */
@Composable
fun InkRow(before: Dp = 0.dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) = Layout(content, modifier) { measurables, constraints ->
    val parts = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }.filter { it.width > 0 }
    fun Placeable.seen(line: VerticalAlignmentLine, otherwise: Int) = this[line].takeIf { it != AlignmentLine.Unspecified } ?: otherwise
    var next = before.roundToPx()
    var end = 0
    val at = parts.map { part ->
        val left = next - part.seen(InkStart, 0)
        end = left + part.seen(InkEnd, part.width)
        next = end + Gap.roundToPx()
        left
    }
    val height = parts.maxOfOrNull { it.height } ?: 0
    layout(end, height) { parts.forEachIndexed { i, part -> part.placeRelative(at[i], (height - part.height) / 2) } }
}
