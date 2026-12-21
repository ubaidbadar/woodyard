package app.woodyard.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import app.woodyard.ui.components.Text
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

/** White card, radius 20, soft shadow. Pass [onClick] to make the whole card tappable. */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(0.dp),
    spacing: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .card()
            .then(if (onClick != null) Modifier.press(onClick = onClick) else Modifier)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

/** Round avatar with initials (`.av`), coloured by person type. */
@Composable
fun Avatar(initials: String, tone: Tone, size: Dp = 42.dp, fontSize: Int = 14) {
    Box(Modifier.size(size).clip(CircleShape).background(tone.bg), contentAlignment = Alignment.Center) {
        Text(initials, style = ts(fontSize, 700, tone.fg))
    }
}

/** Round icon badge (list rows, sheet rows, empty states). */
@Composable
fun IconCircle(
    icon: WyIconPath,
    tone: Tone = Tones.Green,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
    stroke: Float = 2f,
    shape: androidx.compose.ui.graphics.Shape = CircleShape,
) {
    Box(Modifier.size(size).clip(shape).background(tone.bg), contentAlignment = Alignment.Center) {
        WyIcon(icon, iconSize, tone.fg, stroke)
    }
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
enum class NoticeKind(private val light: LongArray, private val darkC: LongArray, val icon: WyIconPath) {
    Success(longArrayOf(0xFFECFDF3, 0xFF6CE9A6, 0xFF166534), longArrayOf(0xFF12301D, 0xFF2F7A4C, 0xFF6CE9A6), WyIcons.Check),
    Warning(longArrayOf(0xFFFFFAEB, 0xFFFEC84B, 0xFF93370D), longArrayOf(0xFF33280E, 0xFF8A6A1C, 0xFFFEC84B), WyIcons.Info),
    Error(longArrayOf(0xFFFEF3F2, 0xFFFDA29B, 0xFFB42318), longArrayOf(0xFF3A1916, 0xFF8A3A33, 0xFFFDA29B), WyIcons.Info),
    Offline(longArrayOf(0xFFFFFAEB, 0xFFFEC84B, 0xFF93370D), longArrayOf(0xFF33280E, 0xFF8A6A1C, 0xFFFEC84B), WyIcons.Wifi),
    Info(LongArray(0), LongArray(0), WyIcons.Info);

    private fun pick(i: Int, info: () -> Color) =
        if (light.isEmpty()) info() else Color(if (Wy.dark) darkC[i] else light[i])

    val bg: Color get() = pick(0) { Wy.Primary50 }
    val border: Color get() = pick(1) { Wy.Primary300 }
    val fg: Color get() = pick(2) { Wy.Primary900 }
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
    Row(
        modifier
            .fillMaxWidth()
            .clip(rounded(14))
            .background(kind.bg)
            .border(1.dp, kind.border, rounded(14))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) WyIcon(icon, 20.dp, kind.fg)
        Column(Modifier.weight(1f)) {
            Text(title, style = ts(14, 700, kind.fg, lineHeight = 1.4.em))
            if (body != null) Text(body, style = ts(13, 400, kind.fg, lineHeight = 1.4.em))
        }
        trailing?.invoke()
    }
}

/** White note with a green icon under a list ("Every entry shows who added it."). */
@Composable
fun InfoBox(icon: WyIconPath, text: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().card(rounded(16)).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        WyIcon(icon, 20.dp, Wy.Primary700)
        Text(text, style = ts(13, 400, Wy.Label))
    }
}

/** Heading above a list, with an optional link on the right ("Today" · "Day book"). */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: String? = null, note: String? = null, onAction: () -> Unit = {}) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = WyType.Section)
        if (note != null) Text(note, style = WyType.Muted)
        if (action != null) Text(action, Modifier.press(onClick = onAction), style = ts(13, 600, Wy.Primary700))
    }
}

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
    padding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    titleStyle: androidx.compose.ui.text.TextStyle = ts(15, 600),
    divider: Color = Wy.LineSoft,
    titleLines: Int = 1,
    /** Small thing right after the title, like a "Default" tag. */
    badge: (@Composable () -> Unit)? = null,
    /** Replaces the plain grey [subtitle] line (Urdu text, coloured parts). */
    subtitleContent: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.press(onClick = onClick) else Modifier)
                .padding(padding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            Column(Modifier.weight(1f)) {
                if (badge == null) Text(title, style = titleStyle, maxLines = titleLines, overflow = TextOverflow.Ellipsis)
                else Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f, fill = false), style = titleStyle, maxLines = titleLines, overflow = TextOverflow.Ellipsis)
                    badge()
                }
                if (subtitleContent != null) subtitleContent()
                else if (!subtitle.isNullOrBlank()) Text(subtitle, style = WyType.Muted)
            }
            trailing?.invoke(this)
        }
        if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(divider))
    }
}

/** Amount on the right of a row, coloured by direction, never colour alone (the words say it too). */
@Composable
fun BalanceText(text: String, color: Color, modifier: Modifier = Modifier, size: Int = 13) =
    Text(text, modifier.widthIn(max = 120.dp), style = ts(size, 700, color), textAlign = TextAlign.End)

/** Big green gradient card with white text (stock banner, totals). */
@Composable
fun BannerCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 20.dp,
    spacing: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = rounded(24)
    Column(
        modifier
            .fillMaxWidth()
            .boxShadow(shape, 12.dp, 28.dp, Color(0x4D3E6E22))
            .clip(shape)
            .background(Wy.Banner)
            .then(if (onClick != null) Modifier.press(onClick = onClick) else Modifier)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

/** Small white number card ("Cash in hand Rs 184,500"). */
@Composable
fun StatCard(label: String, value: String, modifier: Modifier = Modifier, color: Color = Wy.Text, onClick: (() -> Unit)? = null) {
    Card(modifier, onClick, PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Text(label, style = ts(13, 500, Wy.Muted))
        Text(value, Modifier.padding(top = 4.dp), style = ts(20, 800, color, letterSpacing = (-0.01).em))
    }
}

/** "Explain, then offer the next step." */
@Composable
fun EmptyState(
    icon: WyIconPath,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    tone: Tone = Tones.Green,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconCircle(icon, tone, 56.dp, 26.dp)
        Text(title, style = ts(14, 700), textAlign = TextAlign.Center)
        Text(body, style = WyType.Muted, textAlign = TextAlign.Center)
        if (action != null) PrimaryButton(action, onAction, size = ButtonSize.Bar)
    }
}

/** Shows [Query] states the same way everywhere: a skeleton while loading (grey rows unless the screen passes its own shape), a red box on error. */
@Composable
fun <T> QueryView(
    query: app.woodyard.data.Query<T>,
    modifier: Modifier = Modifier,
    loading: @Composable () -> Unit = { SkeletonList(3, modifier) }, // see Skeleton.kt
    content: @Composable (T) -> Unit,
) {
    val data = query.data
    when {
        data != null -> content(data)
        query.error != null -> Notice("Could not load", query.error, NoticeKind.Error, modifier,
            trailing = { Text("Try again", Modifier.press(onClick = query.refetch), style = ts(13, 700, Wy.MoneyOut)) })
        else -> loading()
    }
}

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
    titleSize: Int = 15,
    trailing: (@Composable RowScope.() -> Unit)? = { WyIcon(WyIcons.ChevronRight, 18.dp, Wy.Icon) },
) {
    ListRow(
        title, subtitle = subtitle, last = last, onClick = onClick,
        titleStyle = ts(titleSize, 600, titleColor),
        leading = { IconCircle(icon, tone, 38.dp, 18.dp) },
        trailing = trailing,
    )
}

/** Rounded horizontal progress indicator shared by finance and workshop cards. */
@Composable
fun ProgressTrack(
    fraction: Float,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
    trackColor: Color = Wy.BarBorder,
    fillColor: Color = Wy.Primary,
) {
    val share = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0f
    Box(modifier.fillMaxWidth().height(height).clip(Pill).background(trackColor)) {
        if (share > 0f) Box(Modifier.fillMaxWidth(share).fillMaxHeight().clip(Pill).background(fillColor))
    }
}

/** Several compact labelled figures inside one card, with dividers instead of separate cards. */
@Composable
fun CompactStats(items: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Card(modifier, padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items.forEachIndexed { index, (label, value) ->
                if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(Wy.LineSoft))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(label, style = WyType.Muted)
                    Text(value, style = ts(15, 800))
                }
            }
        }
    }
}

@Composable
internal fun GlassBox(label: String, value: String, modifier: Modifier) {
    Column(
        modifier
            .clip(rounded(14))
            .background(Color.White.copy(alpha = .2f))
            .border(1.dp, Color.White.copy(alpha = .35f), rounded(14))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(label, style = ts(13, 400, Wy.OnBanner))
        Text(value, style = ts(16, 700, Color.White))
    }
}
