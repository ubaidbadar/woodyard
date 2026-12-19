package app.woodyard.feature.auth

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.useAuth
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

private val forgotSchema = schema {
    required("username", "Type your username.")
    required("code", "Type the recovery code.")
}

@Composable
private fun BlockBar(text: String, form: FormScope) =
    SaveBar(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp)) {
        PrimaryButton(text, form.submit, Modifier.weight(1f), ButtonSize.Block, loading = form.loading)
    }

/** Username + recovery code. Owners can also reset staff passwords from Staff. */
@Composable
fun ForgotPasswordScreen() {
    val auth = useAuth()
    val router = LocalRouter.current
    Form(
        defaultValues = mapOf("username" to "", "code" to ""),
        schema = forgotSchema,
        onSubmit = {
            auth.checkRecoveryCode(data.string("username"), data.string("code"))
            router.push(Route.ResetPassword(data.string("username"), data.string("code")))
        },
    ) {
        Screen(top = { TopBar("Forgot password") }, spacing = 16.dp, bottom = { BlockBar("Next", this) }) {
            Lead("Type your username and the recovery code you saved when you made your account.")
            TextInput(register("username"), "Username")
            TextInput(register("code"), "Recovery code")
            Notice("Are you staff?", "Ask your owner. They can make a new password for you in Staff.")
            Notice("Lost the code too?", "If the owner is still logged in on another phone, open Account and make a new code.", NoticeKind.Warning)
        }
    }
}

private val resetSchema = schema {
    minLength("password", 6, "At least 6 letters or numbers.")
    matches("password2", "password", "The two passwords are not the same.")
}

@Composable
fun ResetPasswordScreen(username: String, code: String) {
    val auth = useAuth()
    val router = LocalRouter.current
    Form(
        defaultValues = mapOf("password" to "", "password2" to ""),
        schema = resetSchema,
        onSubmit = {
            auth.resetPassword(username, code, data.string("password"))
            router.reset(Route.Login)
        },
    ) {
        Screen(top = { TopBar("New password") }, spacing = 16.dp, bottom = { BlockBar("Save password", this) }) {
            Notice("Code is correct.", "Now choose a new password.", NoticeKind.Success)
            if (error != null) Notice("Could not save", error, NoticeKind.Error, Modifier.fillMaxWidth())
            PasswordInput(register("password"), "New password", hint = "At least 6 letters or numbers.")
            PasswordInput(register("password2"), "Type it again")
        }
    }
}
