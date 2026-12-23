package app.woodyard.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.useAuth
import app.woodyard.data.LoginId
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.CheckRow
import app.woodyard.ui.components.LinkText
import app.woodyard.ui.components.PasswordInput
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.Text
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts

// Both boxes are always needed here, so they carry no red star.
private val loginSchema = schema {
    rule("login", required = false) { v -> if (LoginId.parse(v.string("login")) == null) LoginId.INVALID else null }
    rule("password", required = false) { v -> "Type your password.".takeIf { v.string("password").isEmpty() } }
}

@Composable
fun LoginScreen() {
    val auth = useAuth()
    val router = LocalRouter.current
    GoogleOneTap()
    Form(
        defaultValues = mapOf("login" to "", "password" to "", "stay" to true),
        schema = loginSchema,
        onSubmit = {
            auth.login(data.string("login"), data.string("password"), data.bool("stay"))
            router.reset(Route.ChooseBusiness)
        },
    ) {
        AuthFrame("Welcome back", "Owners and staff log in here.") {
            LoginField(this@Form)
            PasswordInput(register("password"), "Password", leading = { BoxIcon(WyIcons.Lock) })
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val stay = register<Boolean>("stay")
                CheckRow("Stay logged in", stay.value, stay.onChange, Modifier.weight(1f))
                LinkText("Forgot password?", { router.push(Route.ForgotPassword) })
            }
            AuthError(this@Form)
            PrimaryButton("Log in", submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = loading)
            OrDivider()
            GoogleButton(Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Text("New to WoodYard?", style = ts(14, 400, Wy.Muted))
                LinkText("Create account", { router.swap(Route.CreateAccount) })
            }
        }
    }
}
