package app.woodyard.feature.auth

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.woodyard.app.useAuth
import app.woodyard.data.LoginId
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.BackButton
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.FieldLabel
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.PasswordInput
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.StepHeader
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.schema
import androidx.compose.foundation.layout.PaddingValues

private val accountSchema = schema {
    required("name", "Type your name.")
    rule("login") { v -> if (LoginId.parse(v.string("login")) == null) LoginId.INVALID else null }
    minLength("password", 6, "At least 6 letters or numbers.")
    matches("password2", "password", "The two passwords are not the same.")
}

/** Step 1 of 2: name, phone or email, password. Or Google. Nothing to confirm, nothing sent. */
@Composable
fun CreateAccountScreen() {
    val auth = useAuth()
    val router = LocalRouter.current
    Form(
        defaultValues = mapOf("name" to "", "login" to "", "password" to "", "password2" to ""),
        schema = accountSchema,
        onSubmit = {
            val code = auth.createAccount(data.string("name"), data.string("login"), data.string("password"))
            router.replace(Route.RecoveryCode(code))
        },
    ) {
        Screen(
            top = {
                TopBar("Create account")
                StepHeader(1, 2, "About you", barHeight = 6.dp)
            },
            spacing = 12.dp,
            bottom = {
                SaveBar(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp)) {
                    BackButton(router::back)
                    PrimaryButton("Next", submit, Modifier.weight(1f), ButtonSize.Block, loading = loading)
                }
            },
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FieldLabel("Language", Modifier.weight(1f))
                LanguageTabs()
            }
            if (error != null && errors.isEmpty()) Notice("Could not create the account", error, NoticeKind.Error)
            TextInput(register("name"), "Your name")
            TextInput(register("login"), "Phone or email", placeholder = "0300 1234567", keyboard = KeyboardType.Email,
                hint = "You log in with this. We never send codes.")
            PasswordInput(register("password"), "Password", hint = "At least 6 letters or numbers.")
            PasswordInput(register("password2"), "Type password again")
            GoogleButton(Modifier.fillMaxWidth())
        }
    }
}
