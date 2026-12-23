package app.woodyard.feature.auth

import app.woodyard.ui.form.live
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.woodyard.app.useAuth
import app.woodyard.data.LoginId
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.PasswordInput
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.formErrorMessage
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.icons.WyLogo
import app.woodyard.ui.theme.Wy
import kotlinx.coroutines.CancellationException

private val forgotSchema = schema {
    rule("email", required = false) { v -> if (LoginId.parse(v.string("email")) !is LoginId.Email) "Type the email you signed up with." else null }
}

/**
 * Email accounts get a free reset link from Firebase. Phone-only staff ask the owner; phone
 * owners can use Google or the email they added in Account.
 */
@Composable
fun ForgotPasswordScreen() {
    val auth = useAuth()
    val router = LocalRouter.current
    var sentTo by remember { mutableStateOf<String?>(null) }
    Form(
        defaultValues = mapOf("email" to ""),
        schema = forgotSchema,
        onSubmit = {
            auth.sendResetLink(data.string("email"))
            sentTo = data.string("email")
        },
    ) {
        // Typing another email starts over.
        val sent = live { sentTo != null && sentTo == watch<String>("email").trim() }
        AuthFrame("Forgot password", "Type the email you used to sign up. We send you a link to make a new password.", onBack = router::back) {
            TextInput(register("email"), "Email", placeholder = "name@gmail.com", keyboard = KeyboardType.Email, leading = { BoxIcon(WyIcons.Mail) })
            if (sent) Notice("Check your email", "If an account exists, check your email for a reset link.")
            else Notice(
                "Signed up with a phone number?",
                "Staff: ask your owner. They can make a new password for you in Staff. Owners: sign in with Google, or add an email in Account while you are logged in.",
            )
            AuthError(this@Form)
            PrimaryButton(if (sent) "Send again" else "Send reset link", submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = loading)
            GoogleButton(Modifier.fillMaxWidth())
        }
    }
}

/** New password + type it again. Also used by Change password in Account. */
internal val newPasswordSchema = schema {
    minLength("password", 6, "At least 6 letters or numbers.")
    matches("password2", "password", "The two passwords are not the same.")
}

/** Opened from the reset link; [code] is the link's one-time code, checked before anything is typed. */
@Composable
fun ResetPasswordScreen(code: String) {
    val auth = useAuth()
    var link by remember { mutableStateOf<Result<Unit>?>(null) }
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(code) {
        link = try {
            auth.checkReset(code)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    val problem = link?.exceptionOrNull()
    when {
        done -> ResetMessage("Password changed", "Log in with your new password.", NoticeKind.Info, "Log in", Route.Login)
        link == null -> Box(Modifier.fillMaxSize().background(Wy.Card), contentAlignment = Alignment.Center) { WyLogo(88.dp) }
        problem != null -> ResetMessage("This link does not work", formErrorMessage(problem), NoticeKind.Error, "Send a new link", Route.ForgotPassword)
        else -> NewPassword(code) { done = true }
    }
}

@Composable
private fun NewPassword(code: String, onDone: () -> Unit) {
    val auth = useAuth()
    val router = LocalRouter.current
    Form(
        defaultValues = mapOf("password" to "", "password2" to ""),
        schema = newPasswordSchema,
        onSubmit = {
            auth.confirmReset(code, data.string("password"))
            onDone()
        },
    ) {
        AuthFrame("New password", onBack = { router.reset(Route.Login) }) {
            Notice("Link is correct.", "Now choose a new password.", icon = WyIcons.Check)
            PasswordInput(register("password"), "New password", hint = "At least 6 letters or numbers.", leading = { BoxIcon(WyIcons.Lock) })
            PasswordInput(register("password2"), "Type it again", leading = { BoxIcon(WyIcons.Lock) })
            AuthError(this@Form)
            PrimaryButton("Save password", submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = loading)
        }
    }
}

/** How a reset link ended, and the one thing to do next. */
@Composable
private fun ResetMessage(title: String, text: String, kind: NoticeKind, button: String, next: Route) {
    val router = LocalRouter.current
    AuthFrame(title, onBack = { router.reset(Route.Login) }) {
        Notice(text, kind = kind)
        PrimaryButton(button, {
            router.reset(Route.Login)
            if (next != Route.Login) router.push(next)
        }, Modifier.fillMaxWidth(), ButtonSize.Block)
    }
}
