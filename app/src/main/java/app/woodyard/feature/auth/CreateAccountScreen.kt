package app.woodyard.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.schema
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts

private val accountSchema = schema {
    required("name", "Type your name.")
    rule("login") { v -> if (LoginId.parse(v.string("login")) == null) LoginId.INVALID else null }
    minLength("password", 6, "At least 6 letters or numbers.")
}

/** One screen: Google, or name + phone/email + password. Nothing to confirm; goes straight to Set up business. */
@Composable
fun CreateAccountScreen() {
    val auth = useAuth()
    val router = LocalRouter.current
    Form(
        defaultValues = mapOf("name" to "", "login" to "", "password" to ""),
        schema = accountSchema,
        onSubmit = {
            auth.createAccount(data.string("name"), data.string("login"), data.string("password"))
            router.reset(Route.SetUpBusiness)
        },
    ) {
        Screen(top = { TopBar("Create account") }, bottom = { CreateBar(this) }) {
            GoogleButton(Modifier.fillMaxWidth(), "Sign up with Google")
            OrDivider()
            if (error != null && errors.isEmpty()) Notice("Could not create the account", error, NoticeKind.Error)
            TextInput(register("name"), "Your name")
            LoginField(this@Form)
            PasswordInput(register("password"), "Password", hint = "At least 6 letters or numbers.")
        }
    }
}

@Composable
private fun CreateBar(form: FormScope) =
    SaveBar(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            PrimaryButton("Create account", form.submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = form.loading)
            Text("No code and no email to confirm. You can start right away.", style = ts(13, 400, Wy.Muted))
        }
    }
