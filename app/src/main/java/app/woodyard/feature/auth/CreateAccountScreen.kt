package app.woodyard.feature.auth

import app.woodyard.ui.theme.WyType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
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
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.schema
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts

internal val phoneRule = { v: String -> if (LoginId.parse(v) !is LoginId.Phone) "Type a phone number like 0300 1234567." else null }

private val accountSchema = schema {
    required("name", "Type your name.")
    rule("phone") { v -> phoneRule(v.string("phone")) }
    rule("email", required = false) { v ->
        val e = v.string("email")
        if (e.isNotEmpty() && LoginId.parse(e) !is LoginId.Email) "Type an email like name@gmail.com, or leave it empty." else null
    }
    minLength("password", 6, "At least 6 letters or numbers.")
}

/**
 * One screen: Google, or name + phone (required) + email (optional) + password.
 * Nothing to confirm; goes straight to Set up business.
 */
@Composable
fun CreateAccountScreen() {
    val auth = useAuth()
    val router = LocalRouter.current
    Form(
        defaultValues = mapOf("name" to "", "phone" to "", "email" to "", "password" to ""),
        schema = accountSchema,
        onSubmit = {
            auth.createAccount(data.string("name"), data.string("phone"), data.string("email"), data.string("password"))
            router.reset(Route.SetUpBusiness)
        },
    ) {
        Screen(top = { TopBar("Create account") }, bottom = { CreateBar(this) }) {
            GoogleButton(Modifier.fillMaxWidth(), "Sign up with Google")
            OrDivider()
            if (error != null && errors.isEmpty()) Notice("Could not create the account", error, NoticeKind.Error)
            TextInput(register("name"), "Your name")
            TextInput(register("phone"), "Phone number", placeholder = "0300 1234567", keyboard = KeyboardType.Phone)
            TextInput(
                register("email"), "Email (optional)", placeholder = "name@gmail.com", keyboard = KeyboardType.Email,
                hint = "Add it to reset your password by email. You can log in with phone or email.",
            )
            PasswordInput(register("password"), "Password", hint = "At least 6 letters or numbers.")
        }
    }
}

@Composable
private fun CreateBar(form: FormScope) =
    SaveBar(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            PrimaryButton("Create account", form.submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = form.loading)
            Text("No code and no email to confirm. You can start right away.", style = WyType.Muted)
        }
    }
