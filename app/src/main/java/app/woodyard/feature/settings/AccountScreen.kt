package app.woodyard.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.woodyard.app.useAuth
import app.woodyard.data.LoginId
import app.woodyard.platform.useGoogleIdToken
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.feature.auth.newPasswordSchema
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.DangerButton
import app.woodyard.ui.components.MenuRow
import app.woodyard.ui.components.PasswordInput
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.press
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormErrorNotice
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt

/** Who is logged in, sign-in details, business switch and log out. */
@Composable
fun AccountScreen() {
    Screen(top = { TopBar("Account") }) {
        ProfileCard()
        Card {
            SignInWithRow()
            EmailRow()
            ChangePasswordRow()
            ConnectedAccountsRow()
        }
        Card {
            SwitchBusinessRow()
            StaffRow()
        }
        Card { LogOutRow() }
        DeleteAccount()
    }
}

@Composable
private fun ProfileCard() {
    val session by useAuth().session.collectAsState()
    val business by useAuth().business.collectAsState()
    val name = session?.name.orEmpty()
    Card(padding = PaddingValues(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(Fmt.initials(name).take(1), Tones.Green, 56.dp, 20)
            Column {
                Text(name, style = ts(18, 800))
                Text(listOfNotNull(business?.role?.label, business?.name).joinToString(" · "), style = WyType.Muted)
            }
        }
    }
}

@Composable
private fun SignInWithRow() {
    val session by useAuth().session.collectAsState()
    val s = session ?: return
    val ways = listOfNotNull(
        s.login.takeIf { s.password }?.let { if (LoginId.parse(it) is LoginId.Phone) "Phone $it" else it },
        if (s.google) "Google connected" else null,
    )
    MenuRow(WyIcons.Person, "Sign in with", ways.joinToString(" · ").ifBlank { s.login }, trailing = null)
}

/**
 * The email reset links go to. Email accounts already have one; phone accounts can add one
 * in a sheet with its own Form (Firebase sends a free link to finish it).
 */
@Composable
private fun EmailRow() {
    val auth = useAuth()
    val session by auth.session.collectAsState()
    val s = session ?: return
    val subtitle = when {
        s.email.isNotBlank() -> "${s.email} · used to reset your password"
        s.pendingEmail.isNotBlank() -> "${s.pendingEmail} · open the link we sent to finish"
        else -> "Not added · add one to reset your password"
    }
    val canAdd = s.email.isBlank() && s.password
    Overlay(trigger = {
        MenuRow(
            WyIcons.Mail, "Email", subtitle, if (canAdd) it.show else null,
            trailing = if (canAdd) ({ WyIcon(WyIcons.Edit, 18.dp, Color(0xFF667085)) }) else null,
        )
    }) { tools ->
        Sheet("Add email", tools.hide) {
            Form(
                defaultValues = mapOf("email" to s.pendingEmail),
                schema = schema { rule("email") { v -> if (LoginId.parse(v.string("email")) !is LoginId.Email) "Type an email like name@gmail.com." else null } },
                onSubmit = { auth.addEmail(data.string("email").trim()); onSuccess("Sent. Open the link in your email, then log in again.") },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("If you forget your password, we send the reset link here. You still log in with your phone.", style = ts(14, 400, Wy.Label))
                    message?.let { Notice(it, kind = NoticeKind.Success) }
                    FormErrorNotice()
                    TextInput(register("email"), "Email", placeholder = "name@gmail.com", keyboard = KeyboardType.Email)
                    PrimaryButton("Send link", submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = loading)
                }
            }
        }
    }
}

@Composable
private fun ChangePasswordRow() {
    val auth = useAuth()
    Overlay(trigger = { MenuRow(WyIcons.Lock, "Change password", "Last changed 2 months ago", it.show) }) { tools ->
        Sheet("Change password", tools.hide) {
            Form(
                defaultValues = mapOf("password" to "", "password2" to ""),
                schema = newPasswordSchema,
                onSubmit = { auth.changePassword(data.string("password")); tools.hide() },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FormErrorNotice()
                    PasswordInput(register("password"), "New password", hint = "At least 6 letters or numbers.")
                    PasswordInput(register("password2"), "Type it again")
                    PrimaryButton("Save password", submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = loading)
                }
            }
        }
    }
}

/** Google connected, or a button (with its own Form) to connect it. */
@Composable
private fun ConnectedAccountsRow() {
    val auth = useAuth()
    val session by auth.session.collectAsState()
    val getToken = useGoogleIdToken()
    if (session?.google == true) {
        MenuRow(WyIcons.Shield, "Connected accounts", "Google · connected", trailing = null, last = true)
        return
    }
    Form(onSubmit = { getToken()?.let { auth.connectGoogle(it) } }) {
        Column {
            MenuRow(WyIcons.Shield, "Connected accounts", if (loading) "Opening Google…" else "Google · tap to connect", submit, last = true)
            FormErrorNotice()
        }
    }
}

@Composable
private fun SwitchBusinessRow() {
    val router = LocalRouter.current
    val business by useAuth().business.collectAsState()
    MenuRow(WyIcons.Move, "Switch business", "${business?.name ?: "No business"} is open", { router.push(Route.ChooseBusiness) })
}

@Composable
private fun StaffRow() {
    val router = LocalRouter.current
    MenuRow(WyIcons.People, "Staff and permissions", "Add assistants and managers", { router.push(Route.Staff) }, last = true)
}

@Composable
private fun LogOutRow() {
    val auth = useAuth()
    val router = LocalRouter.current
    Form(onSubmit = { auth.logout(); router.reset(Route.Login) }) {
        MenuRow(
            WyIcons.Upload, "Log out", "You can log in again with your password", submit, last = true,
            tone = Tones.Danger, titleColor = Wy.MoneyOut,
        )
    }
}

/** Red link; asks for the password in a sheet first. */
@Composable
private fun DeleteAccount() {
    val auth = useAuth()
    val router = LocalRouter.current
    Overlay(trigger = {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "Delete my account",
                Modifier.fillMaxWidth().height(48.dp).wrapContentHeight().press(onClick = it.show),
                style = ts(14, 700, Wy.MoneyOut), textAlign = TextAlign.Center,
            )
            Text("We ask for your password first. Your business records are not removed.", style = WyType.Muted, textAlign = TextAlign.Center)
        }
    }) { tools ->
        Sheet("Delete account", tools.hide) {
            val hasPassword = useAuth().session.collectAsState().value?.password != false
            Form(
                defaultValues = mapOf("password" to ""),
                schema = schema { if (hasPassword) required("password", "Type your password.") },
                onSubmit = { auth.deleteAccount(data.string("password")); router.reset(Route.Intro) },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("You will not be able to log in again. Your business records stay for your staff.", style = ts(14, 400, Wy.Label))
                    if (hasPassword) PasswordInput(register("password"), "Your password")
                    DangerButton("Delete my account", submit, Modifier.fillMaxWidth(), filled = true)
                }
            }
        }
    }
}
