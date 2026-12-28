package app.woodyard.ui.form

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.ActionBar
import app.woodyard.ui.components.SubmitButton
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.WySize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind

/**
 * What went wrong, in one line above the button. A mistake that shows under its own box is not said twice in a sheet;
 * on a page ([everything]) it is, as its box may have scrolled away.
 */
@Composable
fun FormScope.FormErrorNotice(modifier: Modifier = Modifier, everything: Boolean = false) {
    val mistake = errors.values.firstOrNull()
    Notice((if (everything) mistake else null) ?: error.takeIf { mistake == null } ?: return, kind = NoticeKind.Error, modifier = modifier)
}

/** The button that ends a form in a sheet, with what went wrong above it. */
@Composable
fun FormScope.FormSubmit(text: String, enabled: Boolean = true) {
    FormErrorNotice()
    SubmitButton(text, submit, enabled, loading)
}

/** The bar at the bottom of every form: what is wrong, and under it the button with, beside it, a total if there is one. */
@Composable
fun FormScope.FormSaveBar(above: @Composable () -> Unit = {}, content: @Composable RowScope.() -> Unit) {
    Column {
        above()
        ActionBar {
            FormErrorNotice(everything = true)
            Row(horizontalArrangement = Arrangement.spacedBy(WySize.SectionGap), verticalAlignment = Alignment.CenterVertically, content = content)
        }
    }
}

/** A [FormSaveBar] with only its button. */
@Composable
fun FormScope.SaveButtonBar(text: String = "Save", enabled: Boolean = true) =
    FormSaveBar { PrimaryButton(text, submit, Modifier.weight(1f), enabled = enabled, loading = loading) }

/** The total beside the button of a [FormSaveBar]. */
@Composable
fun BarTotal(label: String, value: String, color: Color = Wy.Text) = Column(Modifier.widthIn(max = 180.dp)) {
    Text(label, style = WyType.Muted)
    Text(value, style = WyType.Total.copy(color = color), maxLines = 1)
}
