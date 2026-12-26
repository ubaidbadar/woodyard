package app.woodyard.ui.components

import androidx.compose.ui.graphics.drawscope.inset
import app.woodyard.app.tr
import androidx.compose.foundation.layout.FlexWrap
import androidx.compose.foundation.layout.FlexBox
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.wrapContentSize
import app.woodyard.ui.theme.WyMotion
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.woodyard.ui.form.Field
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts

/**
 * The one look of all tabs: the box of [SearchBar], and the dark green of the bottom bar on the chosen one (Money in | Money out, language).
 * [labelStyle] lets one option use another font (Urdu).
 */
@Composable
fun <T> SegmentedTabs(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    /** For a switch at the end of a line or in a header. */
    small: Boolean = false,
    labelStyle: (T) -> TextStyle? = { null },
    /** false for labels that are already in their own language (English | اردو). */
    translate: Boolean = true,
    /** Each tab as wide as its name needs, for many tabs in one line; otherwise they are all as wide. */
    fit: Boolean = false,
) {
    // Where each tab starts and ends, as a share of the line. Every name also needs a little room at its sides.
    val ends = options.map { (_, label) -> if (fit) (if (translate) tr(label) else label).length + 3f else 1f }.runningFold(0f, Float::plus)
    val index = options.indexOfFirst { it.first == selected }
    val position = animateFloatAsState(index.coerceAtLeast(0).toFloat(), tween(WyMotion.Tab), label = "segment position")
    Row(
        modifier
            .background(Wy.Card, Pill)
            .border(1.dp, Wy.Border, Pill)
            // The border and a gap of 2.
            .padding(3.dp)
            // One pill behind all the names; it travels to the chosen one.
            .drawBehind {
                if (index < 0) return@drawBehind
                val gap = SegmentGap.toPx()
                val room = size.width - gap * options.lastIndex
                val left = position.value.toInt()
                fun edge(i: Int) = room * ends[i.coerceIn(ends.indices)] / ends.last()
                val part = position.value - left
                val from = edge(left) + (edge(left + 1) - edge(left)) * part
                val until = edge(left + 1) + (edge(left + 2) - edge(left + 1)) * part
                val start = from + position.value * gap
                val width = until - from
                val x = if (layoutDirection == LayoutDirection.Rtl) size.width - width - start else start
                inset(x, 0f, size.width - x - width, 0f) { drawRoundRect(Wy.Banner, cornerRadius = CornerRadius(size.height / 2)) }
            },
        horizontalArrangement = Arrangement.spacedBy(SegmentGap),
    ) {
        options.forEachIndexed { i, (value, label) ->
            Segment(
                label, i == index,
                // How much of this name the pill covers, which is what turns it white. Asked while drawing only.
                { if (index < 0) 0f else (1f - abs(position.value - i)).coerceIn(0f, 1f) },
                Modifier.weight(ends[i + 1] - ends[i]).height(if (small) 36.dp else 42.dp), if (small || fit) 13 else 14, labelStyle(value), translate,
            ) { onSelect(value) }
        }
    }
}

private val SegmentGap = 2.dp

@Composable
private fun Segment(
    label: String,
    on: Boolean,
    covered: () -> Float,
    modifier: Modifier,
    fontSize: Int,
    overrideStyle: TextStyle?,
    translate: Boolean,
    onSelect: () -> Unit,
) {
    val plain = Wy.Label
    val base = ts(fontSize, if (on) 700 else 600)
    MovingText(
        label, overrideStyle?.let { base.merge(it) } ?: base,
        modifier
            .clip(Pill)
            .press(enabled = !on) { onSelect() }
            .semantics { role = Role.Tab; this.selected = on }
            .padding(horizontal = 6.dp)
            .wrapContentSize(),
        translate,
    ) { lerp(plain, Color.White, covered()) }
}

/** [SegmentedTabs] bound to a form field. */
@Composable
fun <T> SegmentedTabs(field: Field<T>, options: List<Pair<T, String>>, modifier: Modifier = Modifier) =
    SegmentedTabs(options, field.value, field.onChange, modifier)

/** A white card with tabs on top and what they are about under them: the workshops and their weights, who paid. */
@Composable
fun <T> TabsCard(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, content: @Composable ColumnScope.() -> Unit) = Card {
    CardTabs(options, selected, onSelect)
    content()
}

/** The tabs at the top of a white card. */
@Composable
fun <T> CardTabs(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) =
    SegmentedTabs(options, selected, onSelect, Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 2.dp))

/** Pill chip (`.chip`, `.chip.on`). */
@Composable
fun Chip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: WyIconPath? = null,
) {
    val color = if (selected) Color.White else Wy.Label
    val style = ts(14, 600, color)
    val pill = modifier
        .height(40.dp)
        .clip(Pill)
        .background(if (selected) Wy.Primary else Wy.Card)
        .border(1.dp, if (selected) Wy.Primary else Wy.Border, Pill)
        .press(onClick = onClick)
        .semantics { this.selected = selected }
        .padding(horizontal = 14.dp)
    // Only words: the text is the chip itself.
    if (icon == null) return Text(text, pill.wrapContentSize(), style = style, maxLines = 1)
    Row(pill, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        WyIcon(icon, 16.dp, color)
        Text(text, style = style, maxLines = 1)
    }
}

/** A row of chips where one is chosen. Scrolls sideways when it does not fit. */
@Composable
fun <T> ChipRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    ScrollRow(modifier.fillMaxWidth()) {
        options.forEach { (value, label) -> Chip(label, value == selected, { onSelect(value) }) }
    }
}

/** Items side by side with the usual gap; scrolls sideways when they do not fit. Chips always sit in one. */
@Composable
fun ScrollRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

/** On/off switch, 46 x 28, green when on. */
@Composable
fun Switch(on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val x by animateDpAsState(if (on) 21.dp else 3.dp, tween(WyMotion.Toggle), label = "switch")
    Box(
        modifier
            .size(46.dp, 28.dp)
            .clip(Pill)
            .background(if (on) Wy.Primary else Wy.Border)
            .press { onChange(!on) }
            .semantics { role = Role.Switch; selected = on },
    ) {
        Box(
            Modifier
                .offset { IntOffset(x.roundToPx(), 3.dp.roundToPx()) }
                .size(22.dp)
                .boxShadow(CircleShape, 1.dp, 2.dp, Wy.ThumbShadow)
                .background(Color.White, CircleShape),
        )
    }
}

/** A white card row with a label and a switch ("This is advance", "Stay logged in"). */
@Composable
fun SwitchRow(
    label: String,
    on: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 56.dp,
    subtitle: String? = null,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = height).card().press { onChange(!on) }.padding(horizontal = WySize.Gutter, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = ts(15, 600))
            if (subtitle != null) Text(subtitle, style = WyType.Muted)
        }
        Switch(on, onChange)
    }
}

/** Square tick box, 26 px, radius 8. */
@Composable
fun CheckBox(checked: Boolean, modifier: Modifier = Modifier) {
    Tick(
        checked,
        modifier
            .size(26.dp)
            .clip(rounded(8))
            .background(if (checked) Wy.Primary else Wy.Card)
            .border(2.dp, if (checked) Wy.Primary else Wy.Border, rounded(8)),
    )
}

/** A tick box with its words; both can be tapped. */
@Composable
fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.heightIn(min = 44.dp).press { onChange(!checked) }.semantics { role = Role.Checkbox; this.selected = checked },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckBox(checked, Modifier)
        Text(label, style = ts(14))
    }
}

/** Round tick used on the right of sheet rows. */
@Composable
fun RadioDot(checked: Boolean, modifier: Modifier = Modifier) {
    Tick(
        checked,
        modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(if (checked) Wy.Primary else Color.Transparent)
            .then(if (checked) Modifier else Modifier.border(2.dp, Wy.Border, CircleShape)),
    )
}

/** The white tick in the middle of its [box], or the empty box. */
@Composable
private fun Tick(checked: Boolean, box: Modifier) =
    if (checked) WyIcon(WyIcons.Check, 16.dp, Color.White, 3f, box.wrapContentSize()) else Spacer(box)

/** Things that go on to the next line when one is full, like CSS `flex-wrap`. Chips always sit in one. */
@Composable
fun WrapRow(modifier: Modifier = Modifier, spacing: Dp = 8.dp, content: @Composable () -> Unit) =
    FlexBox(modifier, config = { wrap(FlexWrap.Wrap); gap(spacing) }) { content() }

/** One choice of a few, as chips under a label. [more] is a chip after them that does something else. */
@Composable
fun <T> ChipField(field: Field<T>, label: String, options: List<Pair<T, String>>, more: (@Composable () -> Unit)? = null) =
    LabeledField(label, error = field.error, required = field.required) {
        WrapRow {
            options.forEach { (value, text) -> Chip(text, field.value == value, { field.value = value }) }
            more?.invoke()
        }
    }
