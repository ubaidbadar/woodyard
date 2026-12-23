package app.woodyard.feature.auth

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.woodyard.app.useAuth
import app.woodyard.data.LoginId
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.LinkText
import app.woodyard.ui.components.PasswordInput
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.WyType

private val accountSchema = schema {
    rule("name", required = false) { v -> "Type your name.".takeIf { v.string("name").isEmpty() } }
    rule("login", required = false) { v -> if (LoginId.parse(v.string("login")) == null) LoginId.INVALID else null }
    rule("password", required = false) { v -> "At least 6 letters or numbers.".takeIf { v.string("password").length < 6 } }
}

/** Google, or a name with a phone number or an email. Nothing to confirm; goes straight to the business. */
@Composable
fun CreateAccountScreen() {
    val auth = useAuth()
    val router = LocalRouter.current
    Form(
        defaultValues = mapOf("name" to "", "login" to "", "password" to ""),
        schema = accountSchema,
        onSubmit = {
            auth.createAccount(data.string("name"), LoginId.parse(data.string("login"))!!, data.string("password"))
            router.reset(Route.SetUpBusiness)
        },
    ) {
        AuthFrame("Create account", onBack = router::back) {
            GoogleButton(Modifier.fillMaxWidth(), "Sign up with Google")
            OrDivider()
            TextInput(register("name"), "Your name", placeholder = "Full name", leading = { BoxIcon(WyIcons.Person) })
            LoginField(this@Form)
            PasswordInput(register("password"), "Password", hint = "At least 6 letters or numbers.", leading = { BoxIcon(WyIcons.Lock) })
            AuthError(this@Form)
            PrimaryButton("Create account", submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = loading)
            Text("No code and no email to confirm. You can start right away.", style = WyType.Muted)
            LinkText("I already have an account", { router.swap(Route.Login) }, Modifier.fillMaxWidth(), size = 15)
        }
    }
}
