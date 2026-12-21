package app.woodyard.feature.auth

import app.woodyard.ui.components.StepHeader
import app.woodyard.data.hasOwnBusiness
import app.woodyard.data.NewBusiness
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.woodyard.app.useAuth
import app.woodyard.data.model.Business
import app.woodyard.data.model.Role
import app.woodyard.data.useLive
import app.woodyard.navigation.LocalRouter
import app.woodyard.feature.common.PhotoCircle
import app.woodyard.navigation.Route
import app.woodyard.platform.PhotoKind
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Choice
import app.woodyard.ui.components.DashedButton
import app.woodyard.ui.components.FieldError
import app.woodyard.ui.components.FieldLabel
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SelectField
import app.woodyard.ui.components.Tag
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.TabHeader
import app.woodyard.ui.components.SkeletonList
import androidx.compose.ui.platform.testTag
import app.woodyard.ui.components.press
import app.woodyard.ui.components.rounded
import app.woodyard.ui.components.softShadow
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormErrorNotice
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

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

    Screen(
        top = {
            if (canGoBack) TopBar("Choose business")
            else TabHeader("Choose business") { if (!opening) LogoutAction() }
        },
        spacing = 12.dp,
    ) {
        Text("Choose the business to open.", style = ts(15, 400, Wy.Muted))
        openError?.let { FieldError(it) }
        QueryView(if (needsFirstBusiness) businesses.copy(data = null, loading = true) else businesses, loading = {
            SkeletonList(3, Modifier.testTag("business-loading"), circle = 48.dp)
        }) { items ->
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

@Composable
private fun BusinessCard(b: Business, selected: Boolean, busy: Boolean, pending: Boolean, onClick: () -> Unit) {
    val shape = rounded(20)
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (selected) Modifier else Modifier.softShadow(shape))
            .background(Wy.Card, shape)
            .border(2.dp, if (selected) Wy.Primary else Color.Transparent, shape)
            .press(enabled = !busy, onClick = onClick)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BusinessAvatar(b)
        Column(Modifier.weight(1f)) {
            Text(b.name, style = WyType.Button)
            Text(b.detail, style = WyType.Muted)
            val tag = when {
                b.trialDaysLeft != null -> "Free trial · ${b.trialDaysLeft} days left" to Tones.DefaultBadge
                b.role != Role.Owner -> "Staff" to Tones.Off
                else -> null
            }
            if (tag != null) Tag(tag.first, tag.second, Modifier.padding(top = 6.dp))
        }
        if (pending) CircularProgressIndicator(Modifier.size(20.dp), color = Wy.Primary, strokeWidth = 2.dp)
        else WyIcon(WyIcons.ChevronRight, 20.dp, Wy.Icon)
    }
}

private val munnChoices = listOf(
    Choice(40.0, "40 kg", "Usual munn today", icon = WyIcons.Trend, tone = Tones.Green),
    Choice(37.32, "37.32 kg", "Old munn", icon = WyIcons.Trend, tone = Tones.Green),
)

/** Rules in the same order as the boxes. Google sign-ups are also asked for a phone. */
private fun setupSchema(askPhone: Boolean) = schema {
    required("name", "Type the business name.")
    if (askPhone) rule("phone") { v -> phoneRule(v.string("phone")) }
    required("city", "Type the city.")
    required("address", "Type the office address.")
}

/** Setup step 1. A new owner lands here; staff without a business of their own come from the picker. */
@Composable
fun SetUpBusinessScreen(canGoBack: Boolean) {
    val auth = useAuth()
    val router = LocalRouter.current
    // Google sign-ups have no phone yet; it is required, so it is asked here once.
    val needsPhone = auth.session.collectAsState().value?.phone.isNullOrBlank()
    var preparingLogo by remember { mutableStateOf(false) }
    var logoError by remember { mutableStateOf<String?>(null) }
    Form(
        defaultValues = mapOf("name" to "", "city" to "", "address" to "", "kgPerMunn" to 40.0, "phone" to "", "logo" to null),
        schema = remember(needsPhone) { setupSchema(needsPhone) },
        onSubmit = {
            if (preparingLogo) return@Form
            if (needsPhone) auth.setPhone(data.string("phone"))
            auth.createBusiness(
                NewBusiness(data.string("name"), data.string("city"), data.string("address"), data.get("kgPerMunn"), data.get("logo")),
            )
            // Step 2 opens on top of Home, so going back shows the setup list.
            router.reset(Route.Home)
            router.push(Route.SetUpWarehouse)
        },
    ) {
        val logo = register<String?>("logo")
        Screen(
            top = {
                Column {
                    if (canGoBack) TopBar("Create a new business")
                    else TabHeader("Set up your business") { if (!loading) LogoutAction() }
                    StepHeader(1, 3, "Business details")
                }
            },
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            spacing = 16.dp,
            bottom = {
                Column {
                    FormErrorNotice(
                        Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                        summarizeFields = true,
                    )
                    SaveBar(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp)) {
                        PrimaryButton("Next", submit, Modifier.weight(1f), ButtonSize.Hero, enabled = !preparingLogo, loading = loading)
                    }
                }
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
                FieldLabel("Language")
                LanguageTabs(Modifier.fillMaxWidth())
            }
            PhotoCircle(
                logo.value, logo.onChange, Modifier.testTag("business-logo-preview"),
                kind = PhotoKind.Logo, enabled = !loading, busy = preparingLogo, error = logoError,
                onSaving = { preparingLogo = it; if (it) logoError = null },
                onFailed = { logoError = "Could not read the logo. Choose it again." },
                onRemove = { logo.value = null; logoError = null },
            )
            TextInput(register("name"), "Business name")
            if (needsPhone) TextInput(register("phone"), "Your phone number", placeholder = "0300 1234567", keyboard = KeyboardType.Phone)
            TextInput(register("city"), "City")
            TextInput(register("address"), "Office address", placeholder = "Shop, street, area")
            SelectField(
                register<Double>("kgPerMunn"), "1 munn is", "How heavy is 1 munn?", munnChoices,
                showPicture = false,
                footer = "The app saves everything in kg, so your old entries never change.",
                display = { it.title to "You can change this later in Settings" },
            )
        }
    }
}
