package app.woodyard.feature.auth

import app.woodyard.ui.theme.WyType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.woodyard.app.useAuth
import app.woodyard.data.LoginId
import androidx.compose.ui.text.input.KeyboardType
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.ActionBar
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.LinkText
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.PasswordInput
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.Switch
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.press
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight

private val loginSchema = schema {
    rule("login") { v -> if (LoginId.parse(v.string("login")) == null) LoginId.INVALID else null }
    required("password", "Type your password.")
}

@Composable
fun LoginScreen(canGoBack: Boolean) {
    val auth = useAuth()
    val router = LocalRouter.current
    Form(
        defaultValues = mapOf("login" to "", "password" to "", "stay" to true),
        schema = loginSchema,
        onSubmit = {
            auth.login(data.string("login"), data.string("password"), data.bool("stay"))
            router.reset(Route.ChooseBusiness)
        },
    ) {
        Screen(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
            spacing = 14.dp,
            bottom = { LoginActions(this) },
        ) {
            // Logo and name with the language beside them, small enough to share one line with Back.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (canGoBack) IconButton(WyIcons.Back, "Back", router::back, Modifier.offset(x = (-8).dp), color = Wy.Text)
                BrandRow(Modifier.weight(1f), size = 34, textSize = 19)
                LanguageTabs(Modifier.width(144.dp), height = 34.dp, fontSize = 13)
            }
            GoogleOneTap()
            PageTitle("Log in", "Use your phone number or email and your password. No code to wait for.")
            if (error != null && errors.isEmpty()) Notice("Could not log in", error, NoticeKind.Error)
            LoginField(this@Form)
            PasswordInput(register("password"), "Password")
            StayLoggedIn(this@Form)
            Notice("Staff log in here too.", "Use the phone or email and password the owner made for you.")
        }
    }
}

@Composable
private fun StayLoggedIn(form: FormScope) {
    val stay = form.register<Boolean>("stay")
    val router = LocalRouter.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Switch(stay.value, stay.onChange)
            Text("Stay logged in", style = WyType.Body)
        }
        LinkText("Forgot password?", { router.push(Route.ForgotPassword) })
    }
}

@Composable
private fun LoginActions(form: FormScope) {
    val router = LocalRouter.current
    ActionBar {
        PrimaryButton("Log in", form.submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = form.loading)
        GoogleButton(Modifier.fillMaxWidth())
        Text(
            buildAnnotatedString {
                append("New to WoodYard? ")
                withStyle(SpanStyle(color = Wy.Primary700, fontWeight = FontWeight.Bold)) { append("Create account") }
            },
            Modifier.fillMaxWidth().padding(top = 2.dp).press { router.push(Route.CreateAccount) },
            style = ts(15),
            textAlign = TextAlign.Center,
        )
    }
}
