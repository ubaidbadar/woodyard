package app.woodyard.ui.components

import app.woodyard.ui.theme.WyMotion
import kotlinx.coroutines.delay
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.InputTransformation
import app.woodyard.app.tr
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.ImeAction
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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.woodyard.ui.form.Field
import app.woodyard.ui.icons.WyIcon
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
    if (!required) AnnotatedString(tr(text)) else buildAnnotatedString {
        append(tr(text))
        withStyle(SpanStyle(color = Wy.MoneyOut, fontWeight = FontWeight.Bold)) { append(" *") }
    },
    modifier, style = WyType.Label,
)

/** Puts the cursor in a box once the sheet that was open has slid away: a sheet lets go of the keyboard as it leaves. */
suspend fun FocusRequester.requestAfterSheet() {
    delay(WyMotion.Sheet + 80L)
    requestFocus()
}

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

/** A label with something at the end of its line: a small round button, "Same as last time". */
@Composable
fun LabelRow(text: String, modifier: Modifier = Modifier, end: @Composable RowScope.() -> Unit) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        FieldLabel(text, Modifier.weight(1f))
        end()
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
    /** null = ordinary text; for a password, true hides it and false shows it. */
    password: Boolean? = null,
    textStyle: TextStyle = ts(16),
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    input: InputTransformation? = null,
    output: OutputTransformation? = null,
    required: Boolean = false,
) {
    LabeledField(label, modifier, error, hint, required) {
        val source = remember { MutableInteractionSource() }
        val focused by source.collectIsFocusedAsState()
        val radius = LocalFieldSize.current.radius
        TextBox(
            value, onChange, textStyle.forText(value),
            source = source, input = input, output = output, secret = password,
            keyboard = KeyboardOptions(
                keyboardType = if (password == true && keyboard != KeyboardType.NumberPassword) KeyboardType.Password else keyboard,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier.fillMaxWidth().then(
                if (label == null) Modifier else Modifier.semantics { contentDescription = tr(label) },
            ),
            decoration = { inner ->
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
    textStyle: TextStyle = ts(16),
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) = TextInput(
    field.value, field.onChange, modifier, label, placeholder, field.error, hint, height, keyboard,
    textStyle = textStyle, leading = leading, trailing = trailing, required = field.required,
)

/** Rupees: "Rs" in front, number keyboard, only digits kept. Read it with `data.number(name)`. */
@Composable
fun MoneyInput(field: Field<String>, label: String?, modifier: Modifier = Modifier, hint: String? = null, height: Dp = LocalFieldSize.current.height, placeholder: String? = null) =
    TextInput(
        field.value, field.onChange, modifier, label, placeholder, field.error, hint, height,
        KeyboardType.Number, input = Rupees, output = Thousands, required = field.required,
        leading = { Text("Rs", style = ts(16, 400, Wy.Muted)) },
    )

/** Weight: decimals allowed ("120.55"), unit shown at the end. */
@Composable
fun WeightInput(field: Field<String>, label: String?, modifier: Modifier = Modifier, unit: String = "munn", hint: String? = null) =
    TextInput(
        field.value, field.onChange, modifier, label, null, field.error, hint,
        keyboard = KeyboardType.Decimal, input = Decimals, required = field.required,
        trailing = if (unit.isBlank()) null else ({ Text(unit, Modifier.padding(end = 14.dp), style = ts(16, 400, Wy.Muted)) }),
    )

/**
 * Small box for a weight at the end of a list row; the unit is said by the tabs above the list.
 * [name] is what a screen reader says ("Ali Workshop, kg").
 */
@Composable
fun WeightBox(field: Field<String>, name: String, modifier: Modifier = Modifier, placeholder: String = "0") =
    RowBox(field.value, field.onChange, name, modifier, placeholder, field.error != null, KeyboardType.Decimal, Decimals)

/** Small box for rupees at the end of a list row, with "Rs" in front. */
@Composable
fun MoneyBox(value: String, onChange: (String) -> Unit, name: String, modifier: Modifier = Modifier) =
    RowBox(value, onChange, name, modifier, "0", false, KeyboardType.Number, Rupees, Thousands, before = "Rs")

/** The box itself: the number in the middle, [before] at the start. */
@Composable
private fun RowBox(
    value: String,
    onChange: (String) -> Unit,
    name: String,
    modifier: Modifier,
    placeholder: String,
    error: Boolean,
    keyboard: KeyboardType,
    input: InputTransformation,
    output: OutputTransformation? = null,
    before: String? = null,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val style = ts(17, 700).forText(value).copy(textAlign = TextAlign.Center)
    TextBox(
        value, onChange, style, modifier.semantics { contentDescription = name },
        source = source, input = input, output = output,
        keyboard = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Next),
        decoration = { inner ->
            Box(
                Modifier.fillMaxWidth().height(FieldSize.Normal.height).fieldBorder(focused, error, FieldSize.Normal.radius.dp)
                    .background(Wy.Card, rounded(FieldSize.Normal.radius)).padding(horizontal = if (before == null) 6.dp else 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (before != null) Text(before, Modifier.align(Alignment.CenterStart), style = ts(15, 400, Wy.Muted))
                val middle = Modifier.padding(start = if (before == null) 0.dp else 20.dp)
                if (value.isEmpty()) Text(placeholder, middle, style = ts(if (placeholder == "0") 17 else 14, 500, Wy.Icon), maxLines = 1)
                Box(middle.fillMaxWidth(), propagateMinConstraints = true) { inner() }
            }
        },
    )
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
    TextBox(
        value, onChange, ts(15).forText(value), modifier.fillMaxWidth(), next = false,
        decoration = { inner ->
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
