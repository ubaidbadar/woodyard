package app.woodyard.ui.components

import app.woodyard.util.Fmt
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.app.tr
import app.woodyard.ui.form.Field
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.forText
import app.woodyard.ui.theme.ts

/** The big "Amount  Rs 100,000" card on money forms. Typing goes straight into the number. */
@Composable
fun BigAmountInput(field: Field<String>, modifier: Modifier = Modifier, label: String = "Amount") {
    val style = ts(36, 800, if (field.error != null) Wy.MoneyOut else Wy.Text, letterSpacing = (-0.02).em).forText("")
    Column(modifier) {
        Card(padding = PaddingValues(14.dp)) {
            Column(Modifier.align(Alignment.CenterHorizontally), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, style = WyType.Muted)
                // "Rs 100,000" reads left to right in Urdu too.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Rs ", style = style)
                        // As wide as the number, so "Rs" and the figure stay together in the middle.
                        val shown = Fmt.grouped(field.value).ifEmpty { "0" }
                        val measurer = rememberTextMeasurer()
                        val width = remember(shown, style) { measurer.measure(shown, style, maxLines = 1).size.width }
                        TextBox(
                            field.value, field.onChange, style,
                            Modifier.width(with(LocalDensity.current) { width.toDp() } + 4.dp).widthIn(min = 28.dp),
                            input = Rupees, output = Thousands,
                            keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                            decoration = { inner ->
                                if (field.value.isEmpty()) Text("0", style = style.copy(color = Wy.Border))
                                inner()
                            },
                        )
                    }
                }
            }
        }
        field.error?.let { FieldError(it) }
    }
}

/**
 * The amount as the main thing of a page: "Rs 100,000" from the start of the card, the whole line taking the tap,
 * and under it a line for what goes with it ([under]: how it is paid, "All Rs 303,600").
 */
@Composable
fun BigAmountCard(field: Field<String>, focus: FocusRequester, under: @Composable RowScope.() -> Unit) {
    val style = ts(36, 800, if (field.error != null) Wy.MoneyOut else Wy.Text, letterSpacing = (-0.02).em).forText("")
    val name = tr("Amount")
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        Card(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)) {
            // "Rs 100,000" reads left to right in Urdu too.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Rs ", style = style.copy(color = if (field.value.isEmpty()) Wy.Faint else style.color))
                    TextBox(
                        field.value, field.onChange, style, Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = name },
                        input = Rupees, output = Thousands,
                        keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                        decoration = { inner ->
                            if (field.value.isEmpty()) Text("0", style = style.copy(color = Wy.Border))
                            inner()
                        },
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, content = under)
        }
        field.error?.let { FieldError(it) }
    }
}
