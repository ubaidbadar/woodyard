package app.woodyard.ui.components

import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection
import app.woodyard.app.tr
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.runtime.key
import app.woodyard.data.Query
import androidx.compose.ui.text.TextStyle
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.Notices
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tone
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts

/** What stands under each other on a card or a banner. [look] is its width, shadow and colour. */
@Composable
private fun CardColumn(look: Modifier, onClick: (() -> Unit)?, padding: PaddingValues, spacing: Dp, content: @Composable ColumnScope.() -> Unit) = Column(
    look.then(if (onClick != null) Modifier.press(onClick = onClick) else Modifier).padding(padding),
    verticalArrangement = Arrangement.spacedBy(spacing),
    content = content,
)

/** White card, radius 20, soft shadow. Pass [onClick] to make the whole card tappable. */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(0.dp),
    spacing: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    CardColumn(modifier.fillMaxWidth().card(), onClick, padding, spacing, content)
}

/** The boxes of a form that belong together: name and photo, how to reach them, money. */
@Composable
fun FormCard(content: @Composable ColumnScope.() -> Unit) = Card(padding = WySize.PagePadding, spacing = WySize.FormGap, content = content)

/** Round avatar with initials (`.av`), coloured by person type. */
@Composable
fun Avatar(initials: String, tone: Tone, size: Dp = 40.dp, fontSize: Int = 14) {
    Text(initials, Modifier.size(size).clip(CircleShape).background(tone.bg).wrapContentSize(), style = ts(fontSize, 700, tone.fg))
}

/** Round icon badge (list rows, sheet rows, empty states). */
@Composable
fun IconCircle(
    icon: WyIconPath,
    tone: Tone = Tones.Green,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    stroke: Float = 2f,
) {
    WyIcon(icon, iconSize, tone.fg, stroke, Modifier.size(size).clip(CircleShape).background(tone.bg).wrapContentSize())
}

/** Status word in a soft pill: Paid, Part paid, Unpaid, Cancelled, On road. */
@Composable
fun Tag(text: String, tone: Tone, modifier: Modifier = Modifier, size: Int = 12) {
    Text(
        text,
        modifier.clip(Pill).background(tone.bg).padding(horizontal = 10.dp, vertical = 3.dp),
        style = ts(size, 700, tone.fg),
    )
}

/** Message box kinds from the States board. */
enum class NoticeKind(val icon: WyIconPath) {
    Success(WyIcons.Check), Warning(WyIcons.Info), Error(WyIcons.Info), Offline(WyIcons.Wifi), Info(WyIcons.Info);

    val colors get() = when (this) {
        Success -> Notices.Success
        Warning, Offline -> Notices.Warning
        Error -> Notices.Error
        Info -> Notices.Info
    }
}

/** "Say what happened and what to do, in one or two short lines." */
@Composable
fun Notice(
    title: String,
    body: String? = null,
    kind: NoticeKind = NoticeKind.Info,
    modifier: Modifier = Modifier,
    icon: WyIconPath? = kind.icon,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = kind.colors
    Row(
        modifier
            .fillMaxWidth()
            .clip(rounded(14))
            .background(colors.bg)
            .border(1.dp, colors.border, rounded(14))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap),
    ) {
        if (icon != null) WyIcon(icon, 20.dp, colors.fg)
        Column(Modifier.weight(1f)) {
            Text(title, style = ts(14, 700, colors.fg, lineHeight = 1.4.em))
            if (body != null) Text(body, style = ts(13, 400, colors.fg, lineHeight = 1.4.em))
        }
        trailing?.invoke()
    }
}

/** White note with a green icon under a list ("Every entry shows who added it."). */
@Composable
fun InfoBox(icon: WyIconPath, text: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().card().padding(WySize.PagePadding),
        horizontalArrangement = Arrangement.spacedBy(WySize.SectionGap),
    ) {
        WyIcon(icon, 20.dp, Wy.Primary700)
        Text(text, style = WyType.Note)
    }
}

/** A heading is closer to its own card than to the one before it. */
internal fun Modifier.closeToCard() = layout { measurable, constraints ->
    val words = measurable.measure(constraints)
    layout(words.width, words.height - (WySize.CardGap - WySize.LabelGap).roundToPx()) { words.place(0, 0) }
}

/**
 * Heading above a card, with an optional grey [note], a link ("Today" · "Day book") or a round button ([end], the "+" of a list) on the right.
 * A button may be taller than the words without pushing the card away.
 */
@Composable
fun SectionHeader(
    title: String, modifier: Modifier = Modifier, action: String? = null, note: String? = null, end: (@Composable () -> Unit)? = null, onAction: () -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().closeToCard().then(if (end == null) Modifier else Modifier.height(24.dp).wrapContentHeight(unbounded = true)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = WyType.Section)
        if (note != null) Text(note, style = WyType.Muted)
        if (action != null) Text(action, Modifier.press(onClick = onAction), style = WyType.Link)
        end?.invoke()
    }
}

/** How much of a cancelled entry still shows. */
private const val CANCELLED = .55f

/**
 * One row in a list card (`.li`): leading avatar/icon, title, grey line, something on the right.
 * Draws its own divider unless it is the [last] row.
 */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    last: Boolean = false,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = WySize.RowPadding,
    titleStyle: TextStyle = WyType.RowTitle,
    divider: Color = Wy.LineSoft,
    titleLines: Int = 1,
    subtitleLines: Int = Int.MAX_VALUE,
    /** Faded, with a line through all of its text. */
    cancelled: Boolean = false,
    /** Small thing right after the title, like a "Default" tag. */
    badge: (@Composable () -> Unit)? = null,
    /** Replaces the plain grey [subtitle] line (Urdu text, coloured parts). */
    subtitleContent: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .lineBelow(divider, shown = !last)
            .then(if (onClick != null) Modifier.press(onClick = onClick) else Modifier)
            .then(if (cancelled) Modifier.alpha(CANCELLED) else Modifier)
            .padding(padding),
        horizontalArrangement = Arrangement.spacedBy(WySize.SectionGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CrossedOut(cancelled) {
            leading?.invoke()
            // A row with one line needs no column around it.
            if (badge == null && subtitleContent == null && subtitle.isNullOrBlank())
                Text(title, Modifier.weight(1f), style = titleStyle, maxLines = titleLines, overflow = TextOverflow.Ellipsis)
            else Column(Modifier.weight(1f)) {
                if (badge == null) Text(title, style = titleStyle, maxLines = titleLines, overflow = TextOverflow.Ellipsis)
                else Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f, fill = false), style = titleStyle, maxLines = titleLines, overflow = TextOverflow.Ellipsis)
                    badge()
                }
                if (subtitleContent != null) subtitleContent()
                else if (!subtitle.isNullOrBlank()) Text(subtitle, style = WyType.Muted, maxLines = subtitleLines, overflow = TextOverflow.Ellipsis)
            }
            trailing?.invoke(this)
        }
    }
}

/**
 * One [row] per item, told when it is the last (no line under it). [id] ties a row to its item, so adding or
 * removing one leaves the other rows alone. For lists that can get long there is [RecordList].
 */
@Composable
fun <T> Rows(items: List<T>, id: (T) -> Any, row: @Composable (item: T, last: Boolean) -> Unit) =
    items.forEachIndexed { i, item -> key(id(item)) { row(item, i == items.lastIndex) } }

/** [Rows] in one white card. */
@Composable
fun <T> CardRows(items: List<T>, id: (T) -> Any, modifier: Modifier = Modifier, row: @Composable (item: T, last: Boolean) -> Unit) =
    Card(modifier) { Rows(items, id, row) }

/** A heading over a white card: a part of a settings page, one kind of search result. */
@Composable
fun CardGroup(title: String, content: @Composable () -> Unit) {
    SectionHeader(title)
    Card { content() }
}

/** The figure at the end of a row with its grey line under it: "+ Rs 80,000 / Left Rs 37,737". */
@Composable
fun EndFigure(value: String, note: String?, color: Color, noteColor: Color = Wy.Muted) {
    if (note == null) return Text(value, style = WyType.BodyStrong.copy(color = color))
    Column(horizontalAlignment = Alignment.End) {
        Text(value, style = WyType.BodyStrong.copy(color = color))
        Text(note, style = WyType.Muted.copy(color = noteColor), textAlign = TextAlign.End)
    }
}

/** A grey [label] over its [value]: one column of a [FigureRow]. */
class Figure(val label: String, val value: String, val color: Color? = null)

/** [Figure]s beside each other, each as wide as the next, with upright [lines] between them if asked. */
@Composable
fun FigureRow(vararg figures: Figure?, modifier: Modifier = Modifier, style: TextStyle = WyType.BodyStrong, gap: Dp = WySize.LabelGap, lines: Boolean = false) {
    val shown = figures.filterNotNull()
    Row(modifier.fillMaxWidth().then(if (lines) Modifier.linesBetween(shown.size, gap) else Modifier), horizontalArrangement = Arrangement.spacedBy(gap)) {
        shown.forEach {
            Column(Modifier.weight(1f)) {
                Text(it.label, style = WyType.Muted)
                Text(it.value, style = style.copy(color = it.color ?: Wy.Text), maxLines = 1)
            }
        }
    }
}

/**
 * White card at the top of a page: a grey [label], the big [value] and a grey [note], with [end] at its right and [more]
 * under them. Every page but Home uses this; Home has the green [BannerCard].
 */
@Composable
fun SummaryCard(
    label: String, value: String, note: String? = null, color: Color = Wy.Text,
    end: (@Composable () -> Unit)? = null, more: (@Composable ColumnScope.() -> Unit)? = null,
) = Card(padding = WySize.PagePadding, spacing = WySize.SectionGap) {
    @Composable fun Numbers(modifier: Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = WyType.Muted)
        Text(value, style = ts(28, 800, color, letterSpacing = (-0.01).em))
        if (note != null) Text(note, style = WyType.Muted)
    }
    if (end == null) Numbers(Modifier) else Row { Numbers(Modifier.weight(1f)); end() }
    more?.invoke(this)
}

/** Big green gradient card with white text: the stock on Home. */
@Composable
fun BannerCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    spacing: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = rounded(24)
    CardColumn(modifier.fillMaxWidth().boxShadow(shape, 12.dp, 28.dp, Wy.BannerShadow).clip(shape).background(Wy.Banner), onClick, PaddingValues(20.dp), spacing, content)
}

/** Small white number card ("Cash in hand Rs 184,500"), with a grey [note] under the number when it needs one. */
@Composable
fun StatCard(
    label: String, value: String, modifier: Modifier = Modifier, color: Color = Wy.Text, note: String? = null,
    /** The small word after the number ("munn"). */
    unit: String? = null, onClick: (() -> Unit)? = null,
) {
    Card(modifier, onClick, WySize.PagePadding) { StatLines(label, value, color, note, unit = unit) }
}

/** The lines of a [StatCard], for a card or column that holds more than one of them. */
@Composable
fun StatLines(label: String, value: String, color: Color = Wy.Text, note: String? = null, size: Int = 20, unit: String? = null) {
    Text(label, style = ts(13, 500, Wy.Muted))
    val number = Modifier.padding(top = if (note == null) 4.dp else 2.dp)
    val style = ts(size, 800, color, letterSpacing = (-0.01).em)
    if (unit == null) Text(value, number, style = style)
    else Text(
        buildAnnotatedString {
            append(value)
            withStyle(SpanStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium)) { append(" ${tr(unit)}") }
        },
        number, style = style,
    )
    if (note != null) Text(note, style = WyType.Muted)
}

/** Cards side by side, all as wide and as tall as each other: pass `it` to each as its modifier. */
@Composable
fun EqualCards(content: @Composable (Modifier) -> Unit) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
        content(Modifier.weight(1f).fillMaxHeight())
    }

/** Shows [Query] states the same way everywhere: a skeleton while loading (grey rows unless the screen passes its own shape), a red box on error. */
@Composable
fun <T> QueryView(
    query: Query<T>,
    modifier: Modifier = Modifier,
    loading: @Composable () -> Unit = { SkeletonList(3, modifier) }, // see Skeleton.kt
    content: @Composable (T) -> Unit,
) {
    val data = query.data
    when {
        data != null -> content(data)
        query.error != null -> CouldNotLoad(query, modifier)
        else -> loading()
    }
}

/** The red box of a [query] that failed, with the way to ask again. */
@Composable
fun CouldNotLoad(query: Query<*>, modifier: Modifier = Modifier) = Notice("Could not load", query.error, NoticeKind.Error, modifier,
    trailing = { Text("Try again", Modifier.press(onClick = query.refetch), style = ts(13, 700, Wy.MoneyOut)) })

/** Settings-style row: round icon, name, grey line, chevron (or anything on the right). */
@Composable
fun MenuRow(
    icon: WyIconPath,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    last: Boolean = false,
    tone: Tone = Tones.Green,
    titleColor: Color = Wy.Text,
    padding: PaddingValues = WySize.RowPadding,
    trailing: (@Composable RowScope.() -> Unit)? = { WyIcon(WyIcons.ChevronRight, 18.dp, Wy.Icon) },
) {
    ListRow(
        title, subtitle = subtitle, last = last, onClick = onClick, padding = padding,
        titleStyle = WyType.RowTitle.copy(color = titleColor),
        leading = { IconCircle(icon, tone) },
        trailing = trailing,
    )
}

/** Rounded horizontal progress indicator shared by finance and workshop cards. */
@Composable
fun ProgressTrack(
    fraction: Float,
    modifier: Modifier = Modifier,
    trackColor: Color = Wy.Primary100,
    fillColor: Color = Wy.Primary,
) {
    val share = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0f
    Spacer(
        modifier.fillMaxWidth().height(8.dp).clip(Pill).drawBehind {
            drawRect(trackColor)
            val done = size.width * share
            val start = if (layoutDirection == LayoutDirection.Rtl) size.width - done else 0f
            drawRoundRect(fillColor, Offset(start, 0f), Size(done, size.height), CornerRadius(size.height / 2))
        },
    )
}

/** One bar split between [parts] by their size, with small gaps. The rows under it say what each colour is, see [dotBefore]. */
@Composable
fun SplitBar(parts: List<Pair<Double, Color>>, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val none = Wy.Line
    Spacer(
        modifier.fillMaxWidth().height(height).clip(Pill).drawBehind {
            val shown = parts.filter { it.first > 0 }
            if (shown.isEmpty()) return@drawBehind drawRect(none)
            val gap = 3.dp.toPx()
            val room = size.width - gap * (shown.size - 1)
            val all = shown.sumOf { it.first }
            var at = 0f
            shown.forEach { (part, color) ->
                val wide = (room * part / all).toFloat()
                drawRect(color, Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - at - wide else at, 0f), Size(wide, size.height))
                at += wide + gap
            }
        },
    )
}

/** A small round dot before the words, in the colour of their part of a [SplitBar]. */
fun Modifier.dotBefore(color: Color) = drawBehind {
    val r = 4.dp.toPx()
    drawCircle(color, r, Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - r else r, size.height / 2))
}.padding(start = 16.dp)

/** The same dot after the words, a little smaller. */
fun Modifier.dotAfter(color: Color) = drawBehind {
    val r = 3.5.dp.toPx()
    drawCircle(color, r, Offset(if (layoutDirection == LayoutDirection.Rtl) r else size.width - r, size.height / 2))
}.padding(end = 13.dp)

/** A [FigureRow] in a card of its own. */
@Composable
fun CompactStats(vararg figures: Figure?, modifier: Modifier = Modifier) =
    Card(modifier, padding = WySize.PagePadding) { FigureRow(*figures, gap = WySize.SectionGap * 2, lines = true) }

@Composable
internal fun GlassBox(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.glass(rounded(14)).padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(label, style = WyType.BannerLabel)
        Text(value, style = WyType.BannerValue)
    }
}

/** Rounded see-through white pill on a green banner ("= 98,000 kg", the day of a truck). */
@Composable
internal fun GlassPill(text: String) =
    Text(text, Modifier.glass(Pill).padding(horizontal = 10.dp, vertical = 6.dp), style = ts(13, 700, Wy.OnBanner))
