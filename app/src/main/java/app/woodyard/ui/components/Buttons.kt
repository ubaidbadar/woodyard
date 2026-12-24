package app.woodyard.ui.components

import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.shape.RoundedCornerShape
import app.woodyard.app.tr
import app.woodyard.ui.icons.WyIcons
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.shape.CircleShape
import app.woodyard.ui.theme.WySize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts

/** Button sizes used in the design. */
enum class ButtonSize(val height: Dp, val font: Int, val weight: Int) {
    /** Save bar button: 48 px, white 19 px text. */
    Bar(48.dp, 19, 600),
    /** Full-width block button (sign-in screens, sheets): 52 px, 16 px bold. */
    Block(52.dp, 16, 700),
    /** Big 52 px button with 19 px heavy text (Start, Open, Done). */
    Hero(52.dp, 19, 800),
}

/** The one green main button. Disabled = grey, as on the "Form with errors" screen. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: ButtonSize = ButtonSize.Bar,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: WyIconPath? = null,
    shape: Shape = Pill,
    padding: Dp = 24.dp,
) {
    val bg = if (enabled) Wy.Primary else Wy.BarBorder
    val fg = if (enabled) Color.White else Wy.Icon
    Row(
        modifier
            .height(size.height)
            .clip(shape)
            .background(bg)
            .press(enabled && !loading, onClick)
            .semantics { role = Role.Button }
            .padding(horizontal = padding),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp), color = fg, strokeWidth = 2.5.dp)
        else if (icon != null) WyIcon(icon, 20.dp, fg, 2.4f)
        Text(text, style = ts(size.font, size.weight, fg), maxLines = 1)
    }
}

/** White button with a green border (Use fingerprint, Back). */
@Composable
fun OutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Wy.Primary700,
    border: Color = Wy.Primary,
    icon: WyIconPath? = null,
    height: Dp = 52.dp,
    padding: Dp = 24.dp,
    fontSize: Int = 16,
    shape: Shape = Pill,
    weight: Int = 700,
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier
            .height(height)
            .clip(shape)
            .background(Wy.Card)
            .border(1.5.dp, border, shape)
            .press(onClick = onClick)
            .semantics { role = Role.Button }
            .padding(horizontal = padding),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) WyIcon(icon, 20.dp, color, 2f)
        leading?.invoke()
        Text(text, style = ts(fontSize, weight, color), maxLines = 1)
    }
}

/** Red outlined button for "Cancel entry" and other undo-able destructive actions. */
@Composable
fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = false, loading: Boolean = false) {
    if (!filled) return OutlineButton(text, onClick, modifier, color = Wy.MoneyOut, border = Wy.MoneyOut)
    val foreground = Wy.OnDanger
    Box(
        modifier.height(52.dp).clip(Pill).background(Wy.MoneyOut).press(enabled = !loading, onClick = onClick)
            .semantics { role = Role.Button }.padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp), color = foreground, strokeWidth = 2.5.dp)
        else Text(text, style = ts(16, 700, foreground), maxLines = 1)
    }
}

/** Dashed green "+ Add ..." button. */
@Composable
fun DashedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 46.dp,
    radius: Dp = 14.dp,
    icon: WyIconPath? = null,
    color: Color = Wy.Primary700,
    border: Color = Wy.Primary,
    fontSize: Int = 14,
    weight: Int = 700,
    background: Color = Color.Transparent,
    center: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    /** 0 only when the button sits right under its own label. */
    gap: Dp = WySize.AddGap,
) {
    Row(
        modifier
            .padding(top = gap)
            .fillMaxWidth()
            .height(height)
            .background(background, RoundedCornerShape(radius))
            .dashedBorder(border, radius)
            .clip(RoundedCornerShape(radius))
            .press(onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, if (center) Alignment.CenterHorizontally else Alignment.Start),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) WyIcon(icon, 20.dp, color, 2f)
        Text(text, if (center) Modifier else Modifier.weight(1f), style = ts(fontSize, weight, color))
        trailing?.invoke()
    }
}

/** CSS `border: 1.5px dashed color`. */
fun Modifier.dashedBorder(color: Color, radius: Dp, width: Dp = 1.5.dp) = drawBehind {
    val w = width.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(w / 2, w / 2),
        size = Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.5f * density, 3f * density))),
    )
}

/** 44 x 44 icon button (`.ib`). */
@Composable
fun IconButton(
    icon: WyIconPath,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Wy.Label,
    iconSize: Dp = 22.dp,
    stroke: Float = 2f,
) {
    Box(
        modifier
            .size(44.dp)
            .clip(rounded(12))
            .press(onClick = onClick)
            .semantics { role = Role.Button; this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) { WyIcon(icon, iconSize, color, stroke) }
}

/** Round soft green button with only an icon ("+" beside a list, the camera). [name] is what a screen reader says. */
@Composable
fun RoundIconButton(icon: WyIconPath, name: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    Box(
        modifier.size(size).clip(CircleShape).background(Wy.Primary100).press(onClick = onClick)
            .semantics { role = Role.Button; contentDescription = tr(name) },
        contentAlignment = Alignment.Center,
    ) { WyIcon(icon, 20.dp, Wy.Primary700, 2.4f) }
}

/** Round button that turns a day, a month or a year. Its arrow points the other way in Urdu. */
@Composable
fun RoundArrow(name: String, forward: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, background: Color = Wy.LineSoft, onClick: () -> Unit) {
    Box(
        modifier.size(44.dp).clip(CircleShape).background(background).press(enabled, onClick)
            .semantics { role = Role.Button; contentDescription = name },
        contentAlignment = Alignment.Center,
    ) { WyIcon(WyIcons.Back, 22.dp, if (enabled) Wy.Text else Wy.Border, 2.2f, Modifier.rotate(if (forward) 180f else 0f)) }
}

/** Text link in dark green, 44 px tall so it is easy to tap. */
@Composable
fun LinkText(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Int = 14,
    weight: Int = 700,
    color: Color = Wy.Primary700,
    enabled: Boolean = true,
) {
    Box(
        modifier.height(44.dp).press(enabled = enabled, onClick = onClick).semantics { role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = ts(size, weight, if (enabled) color else Wy.Icon))
    }
}


/** `.chip` sized as a 52 px bar button ("Back", "Cancel", "+ Entry" in save bars). */
@Composable
fun ChipButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, padding: Dp = 20.dp) {
    Box(
        modifier
            .height(52.dp)
            .clip(Pill)
            .background(Wy.Card)
            .border(1.dp, Wy.Border, Pill)
            .press(onClick = onClick)
            .padding(horizontal = padding),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = ts(14, 600, Wy.Label), maxLines = 1) }
}
