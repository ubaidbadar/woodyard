package app.woodyard.feature.auth

import java.net.URL
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.border
import app.woodyard.util.Fmt
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.components.Avatar
import app.woodyard.feature.common.PhotoImage
import app.woodyard.data.model.Session
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.background
import androidx.compose.ui.text.style.TextAlign
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.icons.GoogleMark
import app.woodyard.ui.components.rounded
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.SubmitButton
import app.woodyard.ui.form.SchemaBuilder
import app.woodyard.data.EMAIL_WRONG
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.woodyard.app.useAuth
import app.woodyard.data.LoginId
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.LinkText
import app.woodyard.ui.components.PasswordInput
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.WyType

private fun SchemaBuilder.phoneRule() = rule("phone", required = false) { v ->
    when {
        v.string("phone").isEmpty() -> "Type your phone number."
        LoginId.phone(v.string("phone")) == null -> "Check the number. It looks like 0300 1234567."
        else -> null
    }
}

private val accountSchema = schema {
    rule("name", required = false) { v -> "Type your name.".takeIf { v.string("name").isEmpty() } }
    phoneRule()
    rule("email", required = false) { v ->
        when {
            v.string("email").isEmpty() -> "Type your email."
            LoginId.email(v.string("email")) == null -> EMAIL_WRONG
            else -> null
        }
    }
    rule("password", required = false) { v -> "At least 6 letters or numbers.".takeIf { v.string("password").length < 6 } }
}

/** Google, or a name with a phone number and an email, both needed. Nothing to confirm; goes straight to the business. */
@Composable
fun CreateAccountScreen() {
    val auth = useAuth()
    val router = LocalRouter.current
    Form(
        defaultValues = mapOf("name" to "", "phone" to "", "email" to "", "password" to ""),
        schema = accountSchema,
        onSubmit = {
            router.enter(auth.createAccount(data.string("name"), LoginId.phone(data.string("phone"))!!, LoginId.email(data.string("email"))!!, data.string("password")))
        },
    ) {
        AuthFrame("Create account", onBack = router::back) {
            GoogleButton(Modifier.fillMaxWidth(), "Sign up with Google")
            OrDivider()
            TextInput(register("name"), "Your name", placeholder = "Full name", leading = { BoxIcon(WyIcons.Person) })
            PhoneInput(register("phone"))
            EmailInput(register("email"))
            PasswordInput(register("password"), "Password", hint = "At least 6 letters or numbers.", leading = { BoxIcon(WyIcons.Lock) })
            AuthError(this@Form)
            SubmitButton("Create account", submit, loading = loading)
            Text("Log in later with your phone or your email.", Modifier.fillMaxWidth(), style = WyType.Muted, textAlign = TextAlign.Center)
            LinkText("I already have an account", { router.swap(Route.Login) }, Modifier.fillMaxWidth(), size = 15)
        }
    }
}

private val phoneSchema = schema { phoneRule() }

/** For an account without a phone number, such as one made with Google, before its first business. Back logs out. */
@Composable
fun AddPhoneScreen() {
    val auth = useAuth()
    val router = LocalRouter.current
    val scope = rememberCoroutineScope()
    val session = auth.session.collectAsState().value
    Form(
        defaultValues = mapOf("phone" to ""),
        schema = phoneSchema,
        onSubmit = {
            auth.addPhone(LoginId.phone(data.string("phone"))!!)
            router.reset(Route.SetUpBusiness)
        },
    ) {
        AuthFrame("Your phone number", if (session?.google == true) "You signed up with Google, so we only need your phone number." else "You can log in with it too.", onBack = { scope.launch { auth.logout() } }) {
            if (session?.google == true) GoogleAccount(session)
            PhoneInput(register("phone"))
            AuthError(this@Form)
            SubmitButton("Continue", submit, loading = loading)
        }
    }
}

/** The Google account as Google shows it: the person's picture, name and email, and the "G". */
@Composable
private fun GoogleAccount(session: Session) = ListRow(
    session.name, Modifier.background(Wy.Card, rounded(16)).border(1.dp, Wy.Border, rounded(16)),
    subtitle = session.email, last = true, padding = PaddingValues(start = 14.dp, top = 12.dp, end = 20.dp, bottom = 12.dp),
    leading = {
        PhotoImage(session.photoUrl?.let { "google-${session.userId}" }, Modifier.size(44.dp), CircleShape, remote = { readWebPicture(session.photoUrl) }) {
            Avatar(Fmt.initials(session.name).take(1), Tones.Green, 44.dp, 18)
        }
    },
    trailing = { GoogleMark() },
)

private fun readWebPicture(address: String?) = address?.takeIf { it.startsWith("https://") }?.let { url -> runCatching { URL(url).readBytes() }.getOrNull() }
