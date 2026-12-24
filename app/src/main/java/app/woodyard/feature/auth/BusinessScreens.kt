package app.woodyard.feature.auth

import app.woodyard.ui.components.LabeledField
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.StepHeader
import app.woodyard.ui.components.TabHeader
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormErrorNotice
import app.woodyard.platform.PhotoKind
import app.woodyard.feature.common.PhotoCircle
import androidx.compose.foundation.layout.PaddingValues
import kotlinx.coroutines.delay
import app.woodyard.ui.icons.WyLogo
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.woodyard.app.useAuth
import app.woodyard.data.Names
import app.woodyard.data.NewBusiness
import app.woodyard.feature.common.FirstCityField
import app.woodyard.data.hasOwnBusiness
import app.woodyard.data.model.Business
import app.woodyard.data.useLive
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.DashedButton
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.press
import app.woodyard.ui.components.rounded
import app.woodyard.ui.components.softShadow
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Only reached with something to choose: a login owns one business but can also be staff in others.
 * With just one, it opens straight away. The chosen card has a green border.
 */
@Composable
fun ChooseBusinessScreen(canGoBack: Boolean) {
    val auth = useAuth()
    val router = LocalRouter.current
    val scope = rememberCoroutineScope()
    val uid = auth.session.collectAsState().value?.userId
    val businesses = useLive(uid) { auth.businesses() }
    val active = auth.business.collectAsState().value?.id
    // The repository withholds an empty cache until the server confirms there are no businesses.
    // A first-time owner (including someone who logged out before setup) has no picker to return to.
    val needsFirstBusiness = !canGoBack && !businesses.loading && businesses.error == null &&
        businesses.data?.isEmpty() == true
    LaunchedEffect(uid, needsFirstBusiness) {
        if (needsFirstBusiness && router.root == Route.ChooseBusiness && router.screen == Route.ChooseBusiness) {
            router.reset(Route.SetUpBusiness)
        }
    }
    var chosen by remember { mutableStateOf<String?>(null) }
    var opening by remember { mutableStateOf(false) }
    var openError by remember { mutableStateOf<String?>(null) }
    val open: (String) -> Unit = { id ->
        if (!opening) {
            opening = true
            openError = null
            scope.launch {
                try {
                    auth.openBusiness(id)
                    router.reset(Route.Home)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    openError = e.message ?: "Could not open the business."
                } finally {
                    opening = false
                }
            }
        }
    }

    val only = businesses.data?.singleOrNull()?.takeIf { !canGoBack }
    var openedOnly by remember(uid) { mutableStateOf(false) }
    LaunchedEffect(only?.id) {
        // Once: if it fails, the card and the error stay here to try again.
        if (only != null && !openedOnly && router.screen == Route.ChooseBusiness) {
            openedOnly = true
            chosen = only.id
            open(only.id)
        }
    }

    // Nothing to choose yet, or ever: the app was opened before a first business existed, or there is only one.
    if (!canGoBack && (businesses.loading || needsFirstBusiness || (only != null && openError == null))) {
        OpeningScreen()
        return
    }

    Screen(
        top = {
            if (canGoBack) TopBar("Choose business")
            else TabHeader("Choose business") { if (!opening) LogoutAction() }
        },
        spacing = 12.dp,
    ) {
        Text("Choose the business to open.", style = WyType.BodyMuted)
        openError?.let { Notice(it, kind = NoticeKind.Error) }
        QueryView(businesses, loading = { SkeletonList(3, circle = 44.dp) }) { items ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items.forEach { b ->
                    BusinessCard(b, b.id == (chosen ?: active), opening, b.id == chosen && opening) {
                        if (!opening) { chosen = b.id; open(b.id) }
                    }
                }
                // Staff of another yard may still set up their own, once.
                if (!opening && !items.hasOwnBusiness()) DashedButton("Create a new business", { router.push(Route.SetUpBusiness) }, height = 56.dp, radius = 16.dp, icon = WyIcons.Plus)
            }
        }
    }
}

/** The logo alone, as at first startup. It waits a moment, so a quick answer passes without a flash. */
@Composable
private fun OpeningScreen() {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(250); slow = true }
    Box(Modifier.fillMaxSize().background(Wy.Page), contentAlignment = Alignment.Center) {
        if (slow) WyLogo(64.dp, Modifier.testTag("opening"))
    }
}

@Composable
private fun BusinessCard(b: Business, selected: Boolean, busy: Boolean, pending: Boolean, onClick: () -> Unit) {
    val shape = rounded(20)
    Row(
        Modifier
            .fillMaxWidth()
            .softShadow(shape)
            .background(Wy.Card, shape)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) Wy.Primary else Wy.Line, shape)
            .press(enabled = !busy, onClick = onClick)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BusinessAvatar(b, 44.dp)
        Column(Modifier.weight(1f)) {
            Text(b.name, style = ts(15, 700))
            Text(b.detail.ifBlank { b.role.label }, style = WyType.Muted)
        }
        if (pending) CircularProgressIndicator(Modifier.size(20.dp), color = Wy.Primary, strokeWidth = 2.dp)
        else WyIcon(WyIcons.ChevronRight, 20.dp, Wy.Icon)
    }
}

private val setupSchema = schema {
    required("name", "Type the business name.")
    rule("city") { v -> "Choose the city".takeIf { v.get<Names>("city").isBlank } }
}

/** How many steps a new owner goes through; the last three are `SetupScreen`. */
internal const val SETUP_STEPS = 4

/** Setup step 1, with the same questions as the web. A new owner lands here; staff without a business of their own come from the picker. */
@Composable
fun SetUpBusinessScreen(canGoBack: Boolean) {
    val auth = useAuth()
    val router = LocalRouter.current
    val phone = auth.session.collectAsState().value?.phone.orEmpty()
    var preparingLogo by remember { mutableStateOf(false) }
    var logoFailed by remember { mutableStateOf(false) }
    Form(
        defaultValues = mapOf("name" to "", "phone" to phone, "city" to Names(), "address" to "", "logo" to null),
        schema = setupSchema,
        onSubmit = {
            if (preparingLogo) return@Form
            auth.createBusiness(NewBusiness(data.string("name"), data.get("city"), data.string("address"), data.string("phone"), data.get("logo")))
            // Home asks for labourers, warehouses and workshops next (SetupScreen).
            router.reset(Route.Home)
        },
    ) {
        val logo = register<String?>("logo")
        Screen(
            top = {
                if (canGoBack) TopBar("Create a new business")
                else TabHeader("Set up your business") { if (!loading) LogoutAction() }
                StepHeader(1, SETUP_STEPS, "Business details")
            },
            contentPadding = PaddingValues(16.dp),
            spacing = WySize.FormGap,
            bottom = { SetupBar { PrimaryButton("Next", submit, it, ButtonSize.Hero, enabled = !preparingLogo, loading = loading) } },
        ) {
            LabeledField("Language") { LanguageTabs(Modifier.fillMaxWidth()) }
            PhotoCircle(
                logo.value, logo.onChange, Modifier.testTag("business-logo-preview"),
                kind = PhotoKind.Logo, enabled = !loading, busy = preparingLogo,
                error = if (logoFailed) "Could not read the logo. Choose it again." else null,
                onSaving = { preparingLogo = it; if (it) logoFailed = false },
                onFailed = { logoFailed = true },
                onRemove = { logo.value = null; logoFailed = false },
            )
            TextInput(register("name"), "Business name")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(register("phone"), "Phone", Modifier.weight(1f), keyboard = KeyboardType.Phone)
                FirstCityField(register("city"), Modifier.weight(1f))
            }
            TextInput(register("address"), "Office address", placeholder = "Street, area, city")
        }
    }
}

/** The bottom of every setup step: what went wrong, above the one button. */
@Composable
internal fun FormScope.SetupBar(button: @Composable (Modifier) -> Unit) {
    Column {
        FormErrorNotice(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), summarizeFields = true)
        SaveBar { button(Modifier.weight(1f)) }
    }
}
