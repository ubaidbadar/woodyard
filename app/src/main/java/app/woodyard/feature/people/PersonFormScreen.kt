package app.woodyard.feature.people

import app.woodyard.data.PaymentDraft
import app.woodyard.data.model.PayMethod
import androidx.compose.foundation.layout.Box
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.components.SkeletonForm
import app.woodyard.ui.components.SkeletonScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.woodyard.app.useRepo
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.useLive
import app.woodyard.navigation.LocalRouter
import app.woodyard.feature.common.AddPhoto
import app.woodyard.feature.common.PhotoThumb
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.FieldError
import app.woodyard.ui.components.FieldLabel
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.SwitchRow
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.card
import app.woodyard.ui.components.dashedBorder
import app.woodyard.ui.components.press
import app.woodyard.ui.components.rounded
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormValues
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts

private enum class Opening(val label: String) { TheyOwe("They owe me"), IOwe("I owe them"), None("None") }

/** Workshops have their own form ([workshop] = true) and list, so they are not a person type here. */
private val typeChoices = listOf(
    PersonType.Buyer, PersonType.Labourer, PersonType.TruckOwner, PersonType.Driver, PersonType.Other,
)

private fun Person?.asValues(): Map<String, Any?> = mapOf(
    "name" to (this?.name ?: ""),
    "phone" to (this?.phone ?: ""),
    "types" to (this?.types ?: emptySet<PersonType>()),
    "whatsapp" to (this?.whatsapp ?: true),
    "city" to (this?.city ?: ""),
    "photo" to this?.photo,
    "cnicPhoto" to this?.cnicPhoto,
    "fatherName" to (this?.fatherName ?: ""),
    "cnic" to (this?.cnic ?: ""),
    "address" to (this?.area ?: ""),
    "rate" to (this?.ratePerMunn?.toString() ?: ""),
    "phone2" to (this?.phone2 ?: ""),
    "opening" to Opening.None,
    "openingAmount" to "",
    "advanceNow" to "",
    "note" to (this?.note ?: ""),
)

/** Opening balance in the sign the app uses for this type (see [Person]). */
private fun FormValues.openingBalance(main: PersonType): Long {
    val amount = number("openingAmount").toLong()
    val theyOwe = when (get<Opening>("opening")) {
        Opening.None -> return 0
        Opening.TheyOwe -> true
        Opening.IOwe -> false
    }
    return when (main) {
        PersonType.Workshop, PersonType.Buyer -> if (theyOwe) amount else -amount
        else -> if (theyOwe) -amount else amount
    }
}

/**
 * Add or edit a person: photo, name, phone, type, city. Everything else is under "More details".
 * With [workshop] it is the workshop form: no type choice, and its address and price are asked up front.
 */
@Composable
fun PersonFormScreen(personId: String?, workshop: Boolean = false) {
    val repo = useRepo()
    val router = LocalRouter.current
    val existing = useLive(personId) { repo.person(personId.orEmpty()) }
    val isWorkshop = workshop || existing.data?.type == PersonType.Workshop
    val noun = if (isWorkshop) "workshop" else "person"
    if (personId != null && existing.loading) return SkeletonScreen("Edit $noun") { SkeletonForm(5) }

    Form(
        defaultValues = existing.data.asValues() + (if (isWorkshop) mapOf("types" to setOf(PersonType.Workshop)) else emptyMap()),
        schema = schema {
            required("name", "Type a name")
            rule("types") { v -> "Choose at least one".takeIf { v.get<Set<PersonType>>("types").isEmpty() } }
            required("city", "Choose the city")
        },
        onSubmit = {
            val types = data.get<Set<PersonType>>("types")
            val base = existing.data ?: Person("", "", types.first(), "")
            val rate = data.string("rate")
            val saved = repo.savePerson(
                base.copy(
                    name = data.string("name"), phone = data.string("phone"), city = data.string("city"),
                    whatsapp = data.bool("whatsapp"), photo = data.get("photo"), cnicPhoto = data.get("cnicPhoto"), fatherName = data.string("fatherName"),
                    cnic = data.string("cnic"), area = data.string("address"), phone2 = data.string("phone2"),
                    note = data.string("note"), rate = if (rate.isBlank()) base.rate else "Rs $rate per munn",
                ),
                types,
                data.openingBalance(types.first()),
            )
            // Add workshop: "Advance given now" is saved as a normal cash advance right after.
            val advance = data.number("advanceNow").toLong()
            if (isWorkshop && personId == null && advance > 0) repo.savePayment(
                PaymentDraft(saved.id, moneyIn = false, amount = advance, method = PayMethod.Cash, isAdvance = true,
                    linkTo = null, photos = emptyList(), date = java.time.LocalDate.now()),
            )
            router.back()
        },
    ) {
        Screen(
            top = { TopBar(if (personId == null) "Add $noun" else "Edit $noun") },
            bottom = {
                SaveBar {
                    Text("You can edit later", Modifier.weight(1f), style = WyType.Muted)
                    PrimaryButton("Save", submit, loading = loading)
                }
            },
        ) {
            // Photo on top, centred (rehan), then the fields at full width.
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { PhotoCircle() }
            TextInput(register("name"), "Name")
            TextInput(register("phone"), "Phone", keyboard = KeyboardType.Phone, placeholder = "0300 1234567")
            if (!isWorkshop) TypeChips()
            val whatsapp = register<Boolean>("whatsapp")
            SwitchRow("Same number on WhatsApp", whatsapp.value, whatsapp.onChange, height = 52.dp)
            app.woodyard.feature.common.CityField(register("city"))
            // A workshop sells at its own price (filled in on stock in); its advance can be given right here.
            if (isWorkshop) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MoneyInput(register("rate"), "Usual rate per munn", Modifier.weight(1f))
                if (personId == null) MoneyInput(register("advanceNow"), "Advance given now", Modifier.weight(1f))
            }
            Overlay(trigger = { MoreRow(it.show) }) { tools -> MoreDetails(tools.hide) }
        }
    }
}

/** Round dashed photo button; shows the photo once one is chosen (tap again to change it). */
@Composable
private fun FormScope.PhotoCircle() {
    val photo = register<String?>("photo")
    AddPhoto({ photo.value = it }) { open ->
        val id = photo.value
        if (id != null) {
            PhotoThumb(id, Modifier.size(88.dp).press(onClick = open), CircleShape)
        } else {
            Column(
                Modifier.size(88.dp).clip(CircleShape).background(Wy.Card)
                    .dashedBorder(Wy.Primary, 44.dp, 2.dp).press(onClick = open),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                WyIcon(WyIcons.Camera, 26.dp, Wy.Primary700)
                Text("Photo", style = ts(13, 600, Wy.Primary700))
            }
        }
    }
}

/** Small dashed camera square next to CNIC; shows the card photo once taken. */
@Composable
private fun FormScope.CnicPhoto() {
    val photo = register<String?>("cnicPhoto")
    AddPhoto({ photo.value = it }) { open ->
        val id = photo.value
        if (id != null) {
            PhotoThumb(id, Modifier.size(48.dp).press(onClick = open), rounded(14), 18.dp)
        } else {
            Column(
                Modifier.size(48.dp).background(Wy.Card, rounded(14)).dashedBorder(Wy.Primary, 14.dp).press(onClick = open),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) { WyIcon(WyIcons.Camera, 20.dp, Wy.Primary700) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FormScope.TypeChips() {
    val types = register<Set<PersonType>>("types")
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        FieldLabel("Type (choose one or more)", required = true)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            typeChoices.forEach { t ->
                val on = t in types.value
                Chip(t.label, on, { types.value = if (on) types.value - t else types.value + t })
            }
        }
        types.error?.let { FieldError(it) }
    }
}

@Composable
private fun FormScope.MoreRow(onClick: () -> Unit) {
    Row(
        // Same 16 dp inside on every side (rehan: equal spacing vertically and horizontally).
        Modifier.fillMaxWidth().heightIn(min = 52.dp).card().press(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text("More details (optional)", style = ts(14, 600))
            Text(if (PersonType.Workshop in watch<Set<PersonType>>("types")) "Owner name, address, photos, note" else "CNIC, address, rate, balance", style = WyType.Muted)
        }
        WyIcon(WyIcons.ChevronRight, 18.dp, Wy.Muted)
    }
}

/** "More details" opens as a bottom sheet over the same form: nothing here is required. "Done" closes it. */
@Composable
private fun FormScope.MoreDetails(onDone: () -> Unit) {
    val workshop = PersonType.Workshop in watch<Set<PersonType>>("types")
    Sheet("More details", onDone, gap = 14.dp, maxHeight = 640.dp) {
        if (workshop) {
            TextInput(register("fatherName"), "Owner name")
            TextInput(register("address"), "Workshop address", placeholder = "Street, market or area")
        } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextInput(register("fatherName"), "Father's name", Modifier.weight(1f))
            app.woodyard.feature.common.CityField(register("city"), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            TextInput(register("cnic"), "CNIC", Modifier.weight(1f), keyboard = KeyboardType.Number, placeholder = "35202-XXXXXXX-X")
            CnicPhoto()
        }
        if (workshop) TextInput(register("phone2"), "Second phone", keyboard = KeyboardType.Phone)
        else {
            TextInput(register("address"), "Address")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MoneyInput(register("rate"), "Usual rate", Modifier.weight(1f), hint = "per munn")
                TextInput(register("phone2"), "Second phone", Modifier.weight(1f), keyboard = KeyboardType.Phone)
            }
        }
        val opening = register<Opening>("opening")
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            FieldLabel("Balance before using the app")
            SegmentedTabs(Opening.entries.map { it to it.label }, opening.value, opening.onChange)
        }
        if (opening.value != Opening.None) MoneyInput(register("openingAmount"), "How much")
        TextInput(register("note"), "Note")
        PrimaryButton("Done", onDone, Modifier.fillMaxWidth(), ButtonSize.Block)
    }
}
