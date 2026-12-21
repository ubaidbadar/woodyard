package app.woodyard.feature.auth

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.useAuth
import app.woodyard.ui.components.LinkText
import app.woodyard.ui.components.DangerButton
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.components.QuietButton
import app.woodyard.ui.components.Text
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormErrorNotice
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.WyType

/** The session guard clears the whole protected stack after sign-out. */
@Composable
internal fun LogoutAction(modifier: Modifier = Modifier) {
    val auth = useAuth()
    Overlay(trigger = { LinkText("Log out", it.show, modifier.padding(horizontal = 8.dp), color = Wy.MoneyOut) }) { tools ->
        Sheet("Log out?", tools.hide) {
            Text("You will need to log in again to open your businesses.", style = WyType.BodyLabel)
            Form(onSubmit = { auth.logout() }) {
                FormErrorNotice()
                QuietButton("Cancel", { if (!loading) tools.hide() }, Modifier.fillMaxWidth())
                DangerButton("Log out", submit, Modifier.padding(top = 8.dp).fillMaxWidth(), filled = true, loading = loading)
            }
        }
    }
}
