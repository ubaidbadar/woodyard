package app.woodyard.ui.components

import androidx.compose.foundation.layout.GridScope
import androidx.compose.foundation.layout.Grid
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.exclude
import androidx.compose.ui.unit.max
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onPlaced
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.heightIn
import app.woodyard.ui.theme.WyMotion
import app.woodyard.ui.theme.WySize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.woodyard.navigation.LocalRouter
import app.woodyard.app.tr
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts

private val BarShape = RoundedCornerShape(topStart = WySize.SheetRadius, topEnd = WySize.SheetRadius)

/** The one look of every bottom bar: white, round at the top like a sheet, with a soft shadow above it. */
private fun Modifier.bottomBar() = this
    .fillMaxWidth()
    .boxShadow(BarShape, (-2).dp, 12.dp, Wy.BarShadow)
    .clip(BarShape)
    .background(Wy.Raised)
    // The page scrolls behind the round corners: a tap on the bar must not reach what is under it.
    .pointerInput(Unit) {}

/** The same room on all four sides of what is in a bottom bar. */
@Composable
private fun barRoom() = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = roomBelow(16.dp))

/**
 * Room under the last thing at the bottom of the screen, as much as the [side] of it. The thin line for gestures fits in
 * it; the three buttons of older phones do not. Over the keyboard there is neither.
 */
@Composable
internal fun roomBelow(side: Dp): Dp {
    val phone = WindowInsets.navigationBars.exclude(WindowInsets.ime).asPaddingValues().calculateBottomPadding()
    return if (phone < 32.dp) max(side, phone) else side + phone
}

/** Lets the bar cover the last [WySize.BarOverlap] of the page, so the page shows in its round corners. */
private fun Modifier.overPage() = layout { measurable, constraints ->
    val bar = measurable.measure(constraints)
    val up = minOf(WySize.BarOverlap.roundToPx(), bar.height)
    layout(bar.width, bar.height - up) { bar.place(0, -up) }
}

/** A box that takes the cursor scrolls to above the part the bar covers, not under it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun aboveBar(): BringIntoViewSpec {
    val covered = with(LocalDensity.current) { WySize.BarOverlap.toPx() }
    return remember(covered) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) =
                super.calculateScrollDistance(offset, size, containerSize - covered)
        }
    }
}

/**
 * A choice that is usually right already (the day and the warehouse in the top bar, "Cash" under an amount):
 * plain text with a small arrow.
 * [name] is what a screen reader says before it.
 */
@Composable
fun PickText(text: String, name: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val spoken = "${tr(name)}, ${tr(text)}"
    Row(
        // Its small arrow ends a little before its box does.
        modifier.ink(6.dp, 6.dp + 14.dp * (1f - WyIcons.ChevronDown.drawn.endInclusive)).height(44.dp).clip(rounded(12)).press(onClick = onClick)
            .semantics { role = Role.Button; contentDescription = spoken }.padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.widthIn(max = 120.dp), style = ts(14, 600, Wy.Label), maxLines = 1, overflow = TextOverflow.Ellipsis)
        WyIcon(WyIcons.ChevronDown, 14.dp, Wy.Muted)
    }
}

/**
 * Top bar of a sub screen: back arrow, 20 px bold title, optional actions. No white, no shadow. The arrow and the last icon stand
 * in line with the cards below, on every screen, and the arrow at the middle of the title, also when there is a line under it.
 * A detail page passes its photo as [leading], with the name as [title] and the place under it.
 */
@Composable
fun TopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    onSubtitleClick: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
) {
    val router = LocalRouter.current
    // The line under the title comes closer to the page than the title alone, so it gets a little more room.
    val under = if (subtitle.isNullOrBlank()) 0.dp else 4.dp
    // Grows for a second subtitle line or large text.
    BesideTitle({ BackArrow(onBack ?: router::back) }, modifier.fillMaxWidth().heightIn(min = WySize.Header + under).padding(start = WySize.Gutter, end = WySize.Gutter, top = 4.dp, bottom = 4.dp + under)) {
        if (leading != null) Box(Modifier.padding(end = 10.dp)) { leading() }
        if (subtitle.isNullOrBlank()) BarTitle(title, Modifier.weight(1f))
        else Column(Modifier.weight(1f)) {
            BarTitle(title)
            Text(
                subtitle,
                if (onSubtitleClick != null) Modifier.press(onClick = onSubtitleClick) else Modifier,
                style = WyType.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        InkRow(before = 14.dp, content = actions)
    }
}

private val TitleMiddle = HorizontalAlignmentLine { a, b -> minOf(a, b) }
private fun Modifier.titleMiddle() = layout { measurable, constraints ->
    val title = measurable.measure(constraints)
    layout(title.width, title.height, mapOf(TitleMiddle to title.height / 2)) { title.place(0, 0) }
}

/** [arrow], and beside it the rest of a header in one line; the arrow stands at the middle of the title in it. */
@Composable
private fun BesideTitle(arrow: @Composable () -> Unit, modifier: Modifier, rest: @Composable RowScope.() -> Unit) = Layout(
    { arrow(); Row(verticalAlignment = Alignment.CenterVertically, content = rest) }, modifier,
) { (first, second), room ->
    val back = first.measure(room.copy(minWidth = 0, minHeight = 0))
    val width = (room.maxWidth - back.width).coerceAtLeast(0)
    val line = second.measure(room.copy(minWidth = width, maxWidth = width))
    val middle = line[TitleMiddle].takeIf { it != AlignmentLine.Unspecified } ?: (line.height / 2)
    layout(room.maxWidth, line.height) {
        line.placeRelative(back.width, 0)
        back.placeRelative(0, middle - back.height / 2)
    }
}

/** The back arrow at the start of a header, and the room up to the title. */
@Composable
internal fun BackArrow(onClick: () -> Unit) = InkRow(modifier = Modifier.padding(end = 14.dp)) { IconButton(WyIcons.Back, "Back", onClick, color = Wy.Text) }

/** A [LabelRow] that is the first thing on a page: no higher than its words, so its button does not push it away from the header. A finger still finds the button as easily: Android widens small ones by itself. */
internal fun Modifier.underHeader() = padding(bottom = 10.dp).height(24.dp)

@Composable
private fun BarTitle(title: String, modifier: Modifier = Modifier) = Text(title, modifier.titleMiddle(), style = WyType.TopBar, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** White bar fixed at the bottom, round at the top, with the one main action (`Saved with date and time · Save`). */
@Composable
fun SaveBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier.bottomBar().padding(barRoom()),
        horizontalArrangement = Arrangement.spacedBy(WySize.SectionGap),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Same bottom bar, but stacking full-width buttons (sign-in screens). */
@Composable
fun ActionBar(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.bottomBar().padding(barRoom()),
        verticalArrangement = Arrangement.spacedBy(WySize.FieldGap),
        content = content,
    )
}

/** Keeps the height of [room]: this scrolling part without the [end] that stays free under its last thing. */
internal fun Modifier.pageRoom(room: PageRoom, end: Dp) = layout { measurable, constraints ->
    // Written before the page is measured, so an empty message on it reads the right height at once.
    room.height = constraints.maxHeight - end.roundToPx()
    val part = measurable.measure(constraints)
    layout(part.width, part.height) { part.place(0, 0) }
}

/** [columns] of the same width, filled one row after the other, with [space] between them: one layout, no rows inside a column. */
@Composable
internal fun EqualGrid(columns: Int, modifier: Modifier = Modifier, space: Dp = 0.dp, rowSpace: Dp = space, content: @Composable GridScope.() -> Unit) =
    Grid({ repeat(columns) { column(minmax(0.dp, 1.fr)) }; gap(row = rowSpace, column = space) }, modifier.fillMaxWidth(), content)

/** Room to leave after the last thing on a page, so it can scroll clear of what floats over the page. */
internal val LocalPageEnd = compositionLocalOf { 0.dp }

/**
 * Sub screen frame: grey page, [top] bar, scrolling body with 16 px sides, and a [bottom] bar
 * that the page scrolls behind.
 * Each screen passes only its own parts.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Screen(
    modifier: Modifier = Modifier,
    top: @Composable () -> Unit = {},
    bottom: (@Composable () -> Unit)? = null,
    contentPadding: PaddingValues = WySize.ScreenPadding,
    spacing: Dp = WySize.CardGap,
    scroll: Boolean = true,
    step: Int? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val room = remember { PageRoom() }
    Column(modifier.fillMaxSize().background(Wy.Page).statusBarsPadding().imePadding()) {
        top()
        CompositionLocalProvider(
            LocalPageRoom provides room,
            LocalBringIntoViewSpec provides if (bottom != null) aboveBar() else LocalBringIntoViewSpec.current,
            LocalPageEnd provides LocalBottomBarSpace.current + if (bottom != null) WySize.BarOverlap else 0.dp,
        ) { Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .pageRoom(room, contentPadding.calculateBottomPadding() + if (scroll) LocalPageEnd.current else 0.dp)
                .then(if (step == null) Modifier else stepMotion(step))
                .then(if (scroll) key(step) { Modifier.verticalScroll(rememberScrollState()) } else Modifier)
                .onPlaced { room.start = it }
                .padding(contentPadding)
                // A list that scrolls itself (scroll = false) leaves this space at its own end: see LazyPage.
                .padding(bottom = if (scroll) LocalPageEnd.current else 0.dp),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        ) }
        if (bottom != null) Box(Modifier.overPage().testTag("bottom-bar")) { bottom() }
    }
}

/** Only the incoming step is mounted, so hidden fields cannot take focus or run effects. */
@Composable
internal fun stepMotion(step: Int): Modifier {
    val last = remember { intArrayOf(step) }
    val direction = remember(step) { step.compareTo(last[0]) }
    val progress = remember(step) { Animatable(if (direction == 0) 1f else 0f) }
    val sign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    LaunchedEffect(step) {
        last[0] = step
        progress.animateTo(1f, tween(WyMotion.Step))
    }
    return Modifier.graphicsLayer {
        alpha = progress.value
        translationX = sign * direction * (1f - progress.value) * size.width / 8f
    }
}

/** Step bar of a 3-step form: three bars, the title and "Step 2 of 3". */
@Composable
fun StepHeader(step: Int, total: Int, title: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        StepBars(step, total, 5.dp)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(title, Modifier.weight(1f), style = WyType.Heading)
            Text("Step $step of $total", style = WyType.Muted)
        }
    }
}

/** One bar per step, green up to this one. */
@Composable
fun StepBars(step: Int, total: Int, barHeight: Dp = 5.dp) {
    val done = Wy.Primary
    val ahead = Wy.Border
    Spacer(
        Modifier.fillMaxWidth().height(barHeight).drawBehind {
            val gap = 6.dp.toPx()
            val bar = (size.width - gap * (total - 1)) / total
            repeat(total) { i ->
                val start = i * (bar + gap)
                val x = if (layoutDirection == LayoutDirection.Rtl) size.width - bar - start else start
                drawRoundRect(if (i < step) done else ahead, Offset(x, 0f), Size(bar, size.height), CornerRadius(3.dp.toPx()))
            }
        },
    )
}

/** One line of a calculation: "Loading labour  Rs 1,200", with how it was worked out in grey under the name. */
@Composable
fun SumLine(label: String, value: String, under: String? = null, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (under == null) Text(label, Modifier.weight(1f), style = WyType.BodyRegular)
        else Column(Modifier.weight(1f)) {
            Text(label, style = WyType.BodyRegular)
            Text(under, style = WyType.Muted)
        }
        Text(value, style = WyType.BodyStrong)
    }
}

/** The line that ends a sum, with a [rule] over it: "Total cost  Rs 48,000", "Profit  Rs 12,000". */
@Composable
fun SumTotal(label: String, value: String, color: Color = Wy.Text, rule: Boolean = true) =
    Row(if (rule) Modifier.lineAbove(Wy.Line) else Modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = WyType.Section)
        Text(value, style = WyType.Total.copy(color = color))
    }

/** A labelled value row inside a card: "Rate · Rs 350 per munn". */
@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = Wy.Text) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = WyType.BodyMuted)
        Text(value, style = WyType.BodyStrong.copy(color = valueColor))
    }
}

/** Moves the content up over what is above it, and takes that much less room. */
fun Modifier.pullUp(by: Dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val up = by.roundToPx()
    layout(placeable.width, placeable.height - up) { placeable.place(0, -up) }
}
