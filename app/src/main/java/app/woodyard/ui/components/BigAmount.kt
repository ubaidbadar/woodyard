package app.woodyard.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.ui.form.Field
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
                        BasicTextField(
                            field.value,
                            { v -> field.value = v.filter(Char::isDigit).take(12) },
                            Modifier.width(IntrinsicSize.Min).widthIn(min = 28.dp),
                            textStyle = style,
                            singleLine = true,
                            cursorBrush = SolidColor(Wy.Primary),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                            keyboardActions = imeNext(),
                            visualTransformation = ThousandsTransformation,
                            decorationBox = { inner ->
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
