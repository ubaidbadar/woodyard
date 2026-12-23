package app.woodyard.ui.components

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusDirection
import app.woodyard.ui.form.LocalImeDone
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.woodyard.ui.form.Field
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.forText
import app.woodyard.ui.theme.ts

/** Height and corner of the boxes: normal ones, and the larger ones of the sign-in pages. */
data class FieldSize(val height: Dp, val radius: Int) {
    companion object {
        val Normal = FieldSize(48.dp, 14)
        val Large = FieldSize(54.dp, 16)
    }
}

val LocalFieldSize = compositionLocalOf { FieldSize.Normal }

/** Label above a field (`.lbl`). */
@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier, required: Boolean = false) = Text(
    if (!required) AnnotatedString(app.woodyard.app.tr(text)) else buildAnnotatedString {
        append(app.woodyard.app.tr(text))
        withStyle(SpanStyle(color = Wy.MoneyOut, fontWeight = FontWeight.Bold)) { append(" *") }
    },
    modifier, style = WyType.Label,
)

/** Red line under a field with an error. */
@Composable
fun FieldError(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        WyIcon(WyIcons.Info, 16.dp, Wy.MoneyOut)
        Text(text, style = ts(13, 600, Wy.MoneyOut))
    }
}

/** Label + field + hint/error. */
@Composable
fun LabeledField(
    label: String?,
    modifier: Modifier = Modifier,
    error: String? = null,
    hint: String? = null,
    required: Boolean = false,
    content: @Composable () -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        if (label != null) FieldLabel(label, required = required)
        content()
        when {
            error != null -> FieldError(error)
            hint != null -> Text(hint, style = WyType.Caption)
        }
    }
}

/** Border of `.inp` / `.pick`: grey, green when focused, red on error. */
fun Modifier.fieldBorder(focused: Boolean, error: Boolean, radius: Dp) = border(
    width = if (error || focused) 1.5.dp else 1.dp,
    color = when { error -> Wy.MoneyOut; focused -> Wy.Primary; else -> Wy.Border },
    shape = rounded(radius.value.toInt()),
)

/**
 * Text input (`.inp`): 48 px, radius 14, 16 px text. Works with a registered form [Field]
 * or with plain value/onChange for local state.
 */
@Composable
fun TextInput(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    error: String? = null,
    hint: String? = null,
    height: Dp = LocalFieldSize.current.height,
    keyboard: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    textStyle: androidx.compose.ui.text.TextStyle = ts(16),
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    visual: VisualTransformation = VisualTransformation.None,
    required: Boolean = false,
) {
    LabeledField(label, modifier, error, hint, required) {
        val source = remember { MutableInteractionSource() }
        val focused by source.collectIsFocusedAsState()
        val radius = LocalFieldSize.current.radius
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = textStyle.forText(value),
            cursorBrush = SolidColor(Wy.Primary),
            interactionSource = source,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (password && keyboard != KeyboardType.NumberPassword) KeyboardType.Password else keyboard,
                imeAction = ImeAction.Next,
            ),
            keyboardActions = imeNext(),
            visualTransformation = if (password) PasswordVisualTransformation() else visual,
            modifier = Modifier.fillMaxWidth().then(
                if (label == null) Modifier else Modifier.semantics { contentDescription = app.woodyard.app.tr(label) },
            ),
            decorationBox = { inner ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(height)
                        .fieldBorder(focused, error != null, radius.dp)
                        .background(Wy.Card, rounded(radius))
                        .padding(start = if (leading != null) 12.dp else 14.dp, end = if (trailing != null) 2.dp else 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    leading?.invoke()
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty() && placeholder != null) Text(placeholder, style = textStyle.copy(color = Wy.Icon))
                        Box(Modifier.urduLine(textStyle.forText(value))) { inner() }
                    }
                    trailing?.invoke()
                }
            },
        )
    }
}

/** [TextInput] bound to a form field: `TextInput(register("name"), "Name")`. */
@Composable
fun TextInput(
    field: Field<String>,
    label: String? = null,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    hint: String? = null,
    height: Dp = LocalFieldSize.current.height,
    keyboard: KeyboardType = KeyboardType.Text,
    textStyle: androidx.compose.ui.text.TextStyle = ts(16),
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) = TextInput(
    field.value, field.onChange, modifier, label, placeholder, field.error, hint, height, keyboard,
    textStyle = textStyle, leading = leading, trailing = trailing, required = field.required,
)

/** Rupees: "Rs" in front, number keyboard, only digits kept. Read it with `data.number(name)`. */
@Composable
fun MoneyInput(field: Field<String>, label: String?, modifier: Modifier = Modifier, hint: String? = null, height: Dp = LocalFieldSize.current.height) =
    TextInput(
        field.value, { v -> field.value = v.filter(Char::isDigit).take(12) }, modifier, label, null, field.error, hint, height,
        KeyboardType.Number, visual = ThousandsTransformation, required = field.required,
        leading = { Text("Rs", style = ts(16, 400, Wy.Muted)) },
    )

/** Weight: decimals allowed ("120.55"), unit shown at the end. */
@Composable
fun WeightInput(field: Field<String>, label: String?, modifier: Modifier = Modifier, unit: String = "munn", hint: String? = null) =
    TextInput(
        field.value, { v -> field.value = v.filter { it.isDigit() || it == '.' } }, modifier, label, null, field.error, hint,
        keyboard = KeyboardType.Decimal, required = field.required,
        trailing = if (unit.isBlank()) null else ({ Text(unit, Modifier.padding(end = 14.dp), style = ts(16, 400, Wy.Muted)) }),
    )

/** Shows 18000 as 18,000 while typing; the stored value stays plain digits. */
internal object ThousandsTransformation : VisualTransformation {
    override fun filter(text: androidx.compose.ui.text.AnnotatedString): androidx.compose.ui.text.input.TransformedText {
        val raw = text.text
        val out = raw.reversed().chunked(3).joinToString(",").reversed()
        val map = object : androidx.compose.ui.text.input.OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val after = raw.length - offset
                return out.length - (after + (after - 1).coerceAtLeast(0) / 3)
            }
            override fun transformedToOriginal(offset: Int): Int =
                (offset - out.take(offset).count { it == ',' }).coerceIn(0, raw.length)
        }
        return androidx.compose.ui.text.input.TransformedText(androidx.compose.ui.text.AnnotatedString(out), map)
    }
}

/** Password field with the eye icon. The show/hide state lives only here. */
@Composable
fun PasswordInput(
    field: Field<String>,
    label: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    startVisible: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Password,
    leading: (@Composable () -> Unit)? = null,
) {
    var visible by remember { mutableStateOf(startVisible) }
    TextInput(
        field.value, field.onChange, modifier, label, error = field.error, hint = hint, password = !visible, keyboard = keyboard, required = field.required, leading = leading,
        trailing = {
            IconButton(
                if (visible) WyIcons.EyeOff else WyIcons.Eye,
                if (visible) "Hide password" else "Show password",
                { visible = !visible },
                color = Wy.Muted,
            )
        },
    )
}

/** Rounded white search bar. Keeps its own text unless the parent wants it. */
@Composable
fun SearchBar(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    bordered: Boolean = true,
) {
    BasicTextField(
        value, onChange, singleLine = true, textStyle = ts(15).forText(value), cursorBrush = SolidColor(Wy.Primary),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Row(
                Modifier
                    .height(48.dp)
                    .then(if (bordered) Modifier.border(1.dp, Wy.BarBorder, Pill) else Modifier.softShadow(Pill))
                    .background(Wy.Card, Pill)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WyIcon(WyIcons.Search, 20.dp, Wy.Muted)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(placeholder, style = ts(15, color = Wy.Icon))
                    Box(Modifier.urduLine(ts(15).forText(value))) { inner() }
                }
            }
        },
    )
}

/** Grey box with a search icon inside a sheet (`.inp` with padding-left 44). */
@Composable
fun SheetSearch(value: String, onChange: (String) -> Unit, placeholder: String) =
    TextInput(
        value, onChange, placeholder = placeholder, textStyle = ts(15),
        leading = { WyIcon(WyIcons.Search, 22.dp, Wy.Muted) },
    )

/** Photo button: dashed green box with a camera icon. */
@Composable
fun PhotoButton(onClick: () -> Unit, modifier: Modifier = Modifier, height: Dp = 56.dp, icon: WyIconPath = WyIcons.Camera) {
    Box(
        modifier
            .height(height)
            .background(Wy.Card, rounded(16))
            .dashedBorder(Wy.Primary, 16.dp)
            .press(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { WyIcon(icon, 22.dp, Wy.Primary700) }
}

/**
 * Keyboard "Next": jump to the next box; after the last box of the form, submit it (or do what
 * the screen set in [LocalImeDone]). Works for every [TextInput], so no form needs its own code.
 */
@Composable
internal fun imeNext(): KeyboardActions {
    val focus = LocalFocusManager.current
    val done = LocalImeDone.current
    return KeyboardActions(onNext = {
        if (!focus.moveFocus(FocusDirection.Next)) {
            focus.clearFocus()
            done?.invoke()
        }
    })
}
