package app.woodyard.feature.people

import app.woodyard.data.model.Permission
import app.woodyard.app.can
import app.woodyard.ui.theme.WySize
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
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.woodyard.app.useRepo
import app.woodyard.data.Names
import app.woodyard.data.model.Person
import app.woodyard.feature.common.CityField
import app.woodyard.feature.common.NameFields
import app.woodyard.feature.common.nameValues
import app.woodyard.feature.common.names
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.ratePerMunnText
import app.woodyard.data.useLive
import app.woodyard.navigation.LocalRouter
import app.woodyard.feature.common.AddPhoto
import app.woodyard.feature.common.PhotoThumb
import app.woodyard.feature.common.PhotoCircle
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

private enum class Opening(val label: String) { TheyOwe("They owe me"), IOwe("I owe them"), None("None") }

/** Workshops have their own form ([workshop] = true) and list, so they are not a person type here. */
private val typeChoices = listOf(
    PersonType.Buyer, PersonType.Labourer, PersonType.TruckOwner, PersonType.Driver, PersonType.Other,
)

private fun Person?.asValues(): Map<String, Any?> = nameValues(this?.names ?: Names()) + mapOf(
    "phone" to (this?.phone ?: ""),
    "types" to (this?.types ?: emptySet<PersonType>()),
    "whatsapp" to (this?.whatsapp ?: true),
    "city" to (this?.cityId ?: ""),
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
 * [preset] is the type already ticked for a new person (setup asks for labour).
 */
@Composable
fun PersonFormScreen(personId: String?, workshop: Boolean = false, preset: PersonType? = null) {
    val repo = useRepo()
    val router = LocalRouter.current
    val existing = useLive(personId) { repo.person(personId.orEmpty()) }
    val isWorkshop = workshop || existing.data?.type == PersonType.Workshop
    val noun = when {
        isWorkshop -> "workshop"
        preset == PersonType.Labourer -> "labourer"
        else -> "person"
    }
    if (personId != null && existing.loading) return SkeletonScreen("Edit $noun") { SkeletonForm(5) }

    Form(
        defaultValues = existing.data.asValues() + when {
            isWorkshop -> mapOf("types" to setOf(PersonType.Workshop))
            personId == null && preset != null -> mapOf("types" to setOf(preset))
            else -> emptyMap()
        },
        schema = schema {
            rule("name") { v -> "Type a name".takeIf { v.names().isBlank } }
            rule("types") { v -> "Choose at least one".takeIf { v.get<Set<PersonType>>("types").isEmpty() } }
            required("city", "Choose the city")
        },
        onSubmit = {
            val types = data.get<Set<PersonType>>("types")
            val base = existing.data ?: Person("", "", types.first(), "")
            repo.savePerson(
                base.copy(
                    name = data.names().shown(), names = data.names(), cityId = data.string("city"), phone = data.string("phone"),
                    whatsapp = data.bool("whatsapp"), photo = data.get("photo"), cnicPhoto = data.get("cnicPhoto"), fatherName = data.string("fatherName"),
                    cnic = data.string("cnic"), area = data.string("address"), phone2 = data.string("phone2"),
                    note = data.string("note"), rate = ratePerMunnText(data.string("rate")) ?: base.rate.takeIf { base.dailyWage != null }, // an emptied rate is cleared
                ),
                types,
                data.openingBalance(types.first()),
                initialAdvance = if (isWorkshop && personId == null) data.number("advanceNow").toLong() else 0,
            )
            router.back()
        },
    ) {
        Screen(
            top = { TopBar(if (personId == null) "Add $noun" else "Edit $noun") },
            bottom = {
                Column {
                    (error ?: errors.values.firstOrNull())?.let {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { FieldError(it) }
                    }
                    SaveBar {
                        Text("You can edit later", Modifier.weight(1f), style = WyType.Muted)
                        PrimaryButton("Save", submit, loading = loading)
                    }
                }
            },
        ) {
            // Photo on top, centred (rehan), then the fields at full width.
            val photo = register<String?>("photo")
            PhotoCircle(photo.value, photo.onChange)
            if (isWorkshop) NameFields("Workshop name") else TextInput(register("name"), "Name")
            TextInput(register("phone"), "Phone", keyboard = KeyboardType.Phone, placeholder = "0300 1234567")
            if (!isWorkshop) TypeChips()
            val whatsapp = register<Boolean>("whatsapp")
            SwitchRow("Same number on WhatsApp", whatsapp.value, whatsapp.onChange, height = 52.dp)
            CityField(register("city"))
            // A workshop sells at its own price (filled in on stock in); its advance can be given right here.
            if (isWorkshop) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MoneyInput(register("rate"), "Usual rate per munn", Modifier.weight(1f), placeholder = "Optional")
                if (personId == null && can(Permission.AddMoney)) MoneyInput(register("advanceNow"), "Advance given now", Modifier.weight(1f), placeholder = "Optional")
            }
            Overlay(trigger = { MoreRow(it.show) }) { tools -> MoreDetails(tools.hide) }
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
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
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
            Text("More details (optional)", style = WyType.Body)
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
        } else TextInput(register("fatherName"), "Father's name")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            TextInput(register("cnic"), "CNIC", Modifier.weight(1f), keyboard = KeyboardType.Number, placeholder = "35202-XXXXXXX-X")
            CnicPhoto()
        }
        if (workshop) TextInput(register("phone2"), "Second phone", keyboard = KeyboardType.Phone)
        else {
            TextInput(register("address"), "Address")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MoneyInput(register("rate"), if (PersonType.Labourer in watch<Set<PersonType>>("types")) "Wage per munn" else "Usual rate per munn", Modifier.weight(1f))
                TextInput(register("phone2"), "Second phone", Modifier.weight(1f), keyboard = KeyboardType.Phone)
            }
        }
        val opening = register<Opening>("opening")
        Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
            FieldLabel("Balance before using the app")
            SegmentedTabs(Opening.entries.map { it to it.label }, opening.value, opening.onChange)
        }
        if (opening.value != Opening.None) MoneyInput(register("openingAmount"), "How much")
        TextInput(register("note"), "Note")
        PrimaryButton("Done", onDone, Modifier.fillMaxWidth(), ButtonSize.Block)
    }
}
