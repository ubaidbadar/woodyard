package app.woodyard.feature.auth

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.useAuth
import app.woodyard.data.LoginId
import androidx.compose.ui.text.input.KeyboardType
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.ActionBar
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.PasswordInput
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.schema

private val forgotSchema = schema {
    rule("email") { v -> if (LoginId.parse(v.string("email")) !is LoginId.Email) "Type the email you signed up with." else null }
}

/**
 * Email accounts get a free reset link from Firebase. Phone-only staff ask the owner; phone
 * owners can use Google or the email they added in Account.
 */
@Composable
fun ForgotPasswordScreen() {
    val auth = useAuth()
    Form(
        defaultValues = mapOf("email" to ""),
        schema = forgotSchema,
        onSubmit = {
            val email = data.string("email").trim()
            auth.sendResetLink(email)
            onSuccess("We sent a link to $email. Open it to choose a new password.")
        },
    ) {
        Screen(top = { TopBar("Forgot password") }, bottom = { ForgotBar(this) }) {
            Lead("Type the email you used to sign up. We send you a link to make a new password.")
            message?.let { Notice(it, kind = NoticeKind.Success) }
            if (error != null && errors.isEmpty()) Notice("Could not send", error, NoticeKind.Error)
            TextInput(register("email"), "Email", placeholder = "name@gmail.com", keyboard = KeyboardType.Email)
            Notice(
                "Signed up with a phone number?",
                "Staff: ask your owner. They can make a new password for you in Staff. Owners: sign in with Google, or add an email in Account while you are logged in.",
                icon = null,
            )
        }
    }
}

@Composable
private fun ForgotBar(form: FormScope) = ActionBar {
    PrimaryButton("Send reset link", form.submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = form.loading)
    GoogleButton(Modifier.fillMaxWidth())
}

/** New password + type it again. Also used by Change password in Account. */
internal val newPasswordSchema = schema {
    minLength("password", 6, "At least 6 letters or numbers.")
    matches("password2", "password", "The two passwords are not the same.")
}

/** Opened from the reset link; [code] is the link's one-time code. */
@Composable
fun ResetPasswordScreen(code: String) {
    val auth = useAuth()
    val router = LocalRouter.current
    Form(
        defaultValues = mapOf("password" to "", "password2" to ""),
        schema = newPasswordSchema,
        onSubmit = {
            auth.confirmReset(code, data.string("password"))
            router.reset(Route.Login)
        },
    ) {
        Screen(top = { TopBar("New password") }, spacing = 16.dp, bottom = {
            SaveBar(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp)) {
                PrimaryButton("Save password", submit, Modifier.weight(1f), ButtonSize.Block, loading = loading)
            }
        }) {
            Notice("Link is correct.", "Now choose a new password.", NoticeKind.Success)
            if (error != null) Notice("Could not save", error, NoticeKind.Error, Modifier.fillMaxWidth())
            PasswordInput(register("password"), "New password", hint = "At least 6 letters or numbers.")
            PasswordInput(register("password2"), "Type it again")
        }
    }
}
