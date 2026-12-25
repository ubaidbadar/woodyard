package app.woodyard.feature.auth

import app.woodyard.ui.form.Field
import androidx.compose.runtime.remember
import app.woodyard.navigation.Router
import app.woodyard.data.Landing
import app.woodyard.ui.theme.WyType
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.icons.GoogleMark
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.app.useAuth
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.platform.useGoogleIdToken
import app.woodyard.ui.components.FieldError
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.form.Form
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import app.woodyard.data.LoginId
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.theme.Wy

/**
 * English | اردو tabs: the ONE language switch (Log in, Set up business, Settings).
 * Each name is drawn in its own script and centred, and every tab is wide enough for "English"
 * on a small phone (it was cut to "Engli" at 360 dp).
 */
@Composable
fun LanguageTabs(modifier: Modifier = Modifier.width(200.dp), height: Dp = 40.dp, fontSize: Int = 15) {
    // English | اردو in both languages: a switch that mirrors itself would seem not to move.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        SegmentedTabs(
            options = Language.entries.map { it to it.label },
            selected = AppLanguage.current,
            onSelect = { AppLanguage.current = it },
            modifier = modifier,
            height = height,
            fontSize = fontSize,
            translate = false,
            labelStyle = { WyType.languageTab(it == Language.Urdu) },
        )
    }
}

/** Grey icon at the start of a box. */
@Composable
internal fun BoxIcon(icon: WyIconPath) = WyIcon(icon, 20.dp, Wy.Muted, 1.8f)

/** What went wrong on the last try, when it is not about one box. */
@Composable
internal fun AuthError(form: FormScope) {
    val text = form.error ?: return
    if (form.errors.isEmpty()) Notice(text, kind = NoticeKind.Error)
}

/**
 * Phone | Email tabs over one "login" field. The tab is this component's own state: it only
 * changes the label and keyboard (and clears the field), so the Form keeps a single value.
 */
@Composable
fun LoginField(form: FormScope) {
    var email by rememberSaveable { mutableStateOf(LoginId.parse(form.watch<String>("login")) is LoginId.Email) }
    SegmentedTabs(
        options = listOf(false to "Phone", true to "Email"),
        selected = email,
        onSelect = { if (it != email) { email = it; form.setValue("login", "") } },
        modifier = Modifier.fillMaxWidth(),
        height = 44.dp,
        soft = true,
    )
    if (email) EmailInput(form.register("login")) else PhoneInput(form.register("login"))
}

@Composable
internal fun PhoneInput(field: Field<String>) =
    TextInput(field, "Phone number", placeholder = "0300 1234567", keyboard = KeyboardType.Phone, leading = { BoxIcon(WyIcons.Phone) })

@Composable
internal fun EmailInput(field: Field<String>) =
    TextInput(field, "Email", placeholder = "name@gmail.com", keyboard = KeyboardType.Email, leading = { BoxIcon(WyIcons.Mail) })

/** Thin line with "or" in the middle. */
@Composable
fun OrDivider() {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.dp).background(Wy.Border))
        Text("or", style = WyType.Muted)
        Box(Modifier.weight(1f).height(1.dp).background(Wy.Border))
    }
}

/** Shown once per app start: Google offers an account used here before, and waits for a tap. */
private var oneTapTried = false

/** Opens the first screen of a login. Its business is already loaded, so nothing shows in between. */
internal fun Router.enter(landing: Landing) = reset(
    when (landing) {
        Landing.Home -> Route.Home
        Landing.ChooseBusiness -> Route.ChooseBusiness
        Landing.SetUp -> Route.SetUpBusiness
        Landing.AddPhone -> Route.AddPhone
    },
)

/**
 * Google one tap when Log in or the first screen opens: if this phone signed in with Google
 * before, Google offers that account straight away. Nothing shows otherwise.
 * Returns true while the chosen account is being opened, for the Google button to show.
 */
@Composable
internal fun googleOneTap(): Boolean {
    val auth = useAuth()
    val router = LocalRouter.current
    val getToken = useGoogleIdToken(silent = true)
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (oneTapTried) return@LaunchedEffect
        oneTapTried = true
        val token = runCatching { getToken() }.getOrNull() ?: return@LaunchedEffect
        busy = true
        runCatching { auth.signInWithGoogle(token) }.onSuccess(router::enter)
        busy = false
    }
    return busy
}

/** "Continue with Google". Its own small Form gives it a loading state and shows errors. */
@Composable
fun GoogleButton(modifier: Modifier = Modifier, text: String = "Continue with Google", busy: Boolean = false) {
    val auth = useAuth()
    val router = LocalRouter.current
    val getToken = useGoogleIdToken()
    Form(modifier = modifier, onSubmit = {
        val token = getToken() ?: return@Form
        router.enter(auth.signInWithGoogle(token))
    }) {
        OutlineButton(
            if (loading || busy) "Opening Google…" else text, submit, Modifier.fillMaxWidth(),
            color = Wy.Text, border = Wy.Border, leading = { GoogleMark() },
        )
        error?.let { FieldError(it) }
    }
}
