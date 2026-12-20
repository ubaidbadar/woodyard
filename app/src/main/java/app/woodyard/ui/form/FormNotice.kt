package app.woodyard.ui.form

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind

/** Red box at the top of a form when saving failed ("Check the red fields below."). */
@Composable
fun FormScope.FormErrorNotice(modifier: Modifier = Modifier) {
    val text = error ?: return
    if (errors.isNotEmpty()) Notice("Some details are missing", "Check the red fields below.", NoticeKind.Error, modifier)
    else Notice("Could not save", text, NoticeKind.Error, modifier)
}
