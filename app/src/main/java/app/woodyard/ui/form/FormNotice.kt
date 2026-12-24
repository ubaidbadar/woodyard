package app.woodyard.ui.form

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import app.woodyard.ui.components.SaveBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind

/** Shared form error box. Footer notices can summarize the actual field error above them. */
@Composable
fun FormScope.FormErrorNotice(modifier: Modifier = Modifier, summarizeFields: Boolean = false) {
    if (summarizeFields) {
        errors.values.firstOrNull()?.let {
            Notice("Check your details", it, NoticeKind.Error, modifier)
            return
        }
    }
    val text = error ?: return
    if (errors.isNotEmpty()) Notice("Some details are missing", "Check the red fields below.", NoticeKind.Error, modifier)
    else Notice("Could not save", text, NoticeKind.Error, modifier)
}

/** The save bar of a form: what is wrong shows right above the button, seen even when its field has scrolled away. */
@Composable
fun FormScope.FormSaveBar(above: @Composable () -> Unit = {}, content: @Composable RowScope.() -> Unit) {
    Column {
        above()
        FormErrorNotice(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), summarizeFields = true)
        SaveBar(content = content)
    }
}
