package app.woodyard.feature.people

import app.woodyard.ui.components.SkeletonFormCards
import app.woodyard.ui.theme.WySize
import app.woodyard.feature.settings.SwitchLine
import app.woodyard.ui.components.FormCard
import app.woodyard.ui.theme.ts
import app.woodyard.data.model.HALF
import app.woodyard.app.tr
import app.woodyard.ui.components.ChipField
import app.woodyard.data.model.PartnerRole
import app.woodyard.ui.components.SubmitButton
import app.woodyard.ui.form.FormSaveBar
import app.woodyard.feature.common.PhotoError
import app.woodyard.feature.common.AddFormPhoto
import app.woodyard.feature.common.PhotoTile
import app.woodyard.feature.common.PhotoField
import app.woodyard.ui.components.WrapRow
import app.woodyard.ui.components.LabeledField
import app.woodyard.data.model.Permission
import app.woodyard.app.can
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.components.SkeletonScreen
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.card
import app.woodyard.ui.components.press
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
    PersonType.Buyer, PersonType.Labourer, PersonType.TruckOwner, PersonType.Driver, PersonType.Partner, PersonType.Other,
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
    "partnerRole" to (this?.partnerRole ?: PartnerRole.Collect),
    "sharePercent" to (this?.sharePercent ?: HALF).toString(),
    "partnerId" to this?.partnerId.orEmpty(),
)

private val roles = listOf(PartnerRole.Collect to "Collects sawdust", PartnerRole.Supply to "Sells to buyers")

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
    if (personId != null && existing.loading) return SkeletonScreen("Edit $noun") { SkeletonFormCards() }

    Form(
        defaultValues = existing.data.asValues() + when {
            isWorkshop -> mapOf("types" to setOf(PersonType.Workshop))
            personId == null && preset != null -> mapOf("types" to setOf(preset))
            else -> emptyMap()
        },
        schema = schema {
            rule("name") { v -> "Type a name".takeIf { v.names().isBlank } }
            rule("types") { v -> "Choose at least one".takeIf { v.get<Set<PersonType>>("types").isEmpty() } }
            rule("sharePercent") { v -> "Type 1 to 100".takeIf { PersonType.Partner in v.get<Set<PersonType>>("types") && v.number("sharePercent").toLong() !in 1L..100L } }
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
                    partnerRole = data.get<PartnerRole>("partnerRole").takeIf { PersonType.Partner in types }, sharePercent = data.number("sharePercent").toLong(), partnerId = data.string("partnerId").ifEmpty { null },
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
            spacing = WySize.SectionGap,
            bottom = {
                FormSaveBar {
                    Text("You can edit later", Modifier.weight(1f), style = WyType.Muted)
                    PrimaryButton("Save", submit, loading = loading)
                }
            },
        ) {
            FormCard {
                PhotoField(beside = if (isWorkshop) "Workshop photo" else "Photo")
                if (isWorkshop) NameFields("Name", inRow = true) else TextInput(register("name"), "Name")
            }
            FormCard {
                Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
                    TextInput(register("phone"), "Phone", Modifier.weight(1f), keyboard = KeyboardType.Phone, placeholder = "0300 1234567")
                    CityField(register("city"), Modifier.weight(1f))
                }
                val whatsapp = register<Boolean>("whatsapp")
                SwitchLine("Same number on WhatsApp", null, whatsapp.value, onChange = whatsapp.onChange)
            }
            FormCard {
                if (isWorkshop) {
                    // A workshop sells at its own price (filled in on stock in); its advance can be given right here.
                    MoneyInput(register("rate"), "Usual rate per munn", placeholder = "Optional")
                    if (personId == null && can(Permission.AddMoney)) MoneyInput(register("advanceNow"), "Advance given now", placeholder = "Optional")
                    WhoseProfit()
                } else {
                    TypeChips()
                    // A buyer's own price is asked up front too; Send truck fills it in.
                    if (can(Permission.SeeRates) && watch<Set<PersonType>>("types").buysOnly) MoneyInput(register("rate"), "Usual rate per munn", placeholder = "Optional")
                }
                if (PersonType.Partner in watch<Set<PersonType>>("types")) {
                    LabeledField("What he does") { SegmentedTabs(register<PartnerRole>("partnerRole"), roles) }
                    HisShare()
                }
            }
            Overlay(trigger = { MoreRow(it.show) }) { tools -> MoreDetails(tools.hide) }
        }
    }
}

/** Small camera square next to CNIC; shows the card photo once taken. */
@Composable
private fun FormScope.CnicPhoto() {
    val photo = register<String?>("cnicPhoto")
    AddFormPhoto(photo.name, photo.onChange) { open ->
        PhotoTile(photo.value, if (photo.value == null) "Add photo" else "Change photo", open, Modifier.size(48.dp))
    }
}

@Composable
private fun FormScope.TypeChips() {
    val types = register<Set<PersonType>>("types")
    LabeledField("Type (choose one or more)", error = types.error, required = true) {
        WrapRow {
            typeChoices.forEach { t ->
                val on = t in types.value
                // A partner's balance is his share of the trucks, so he is nothing else beside it.
                Chip(t.label, on, { types.value = if (on) types.value - t else if (t == PersonType.Partner) setOf(t) else types.value - PersonType.Partner + t })
            }
        }
    }
}

/** A partner's percentage, with what is left for you under it. */
@Composable
private fun FormScope.HisShare() {
    val share = register<String>("sharePercent")
    val percent = share.value.toDoubleOrNull()?.toLong() ?: 0
    TextInput(
        share, "His share of the profit", keyboard = KeyboardType.Number, hint = if (percent in 1L..100L) "${tr("You keep")} ${100 - percent}%" else null,
        trailing = { Text("%", Modifier.padding(end = 14.dp), style = ts(16, 400, Wy.Muted)) },
    )
}

/** A workshop's profit is all yours, or part of it goes to a partner who collects. Nothing to ask while there is no such partner. */
@Composable
private fun FormScope.WhoseProfit() {
    val repo = useRepo()
    val partners = useLive { repo.people() }.data.orEmpty().filter { it.partnerRole == PartnerRole.Collect }
    if (partners.isEmpty()) return
    val partner = register<String>("partnerId")
    val options = partners.map { it.id to "${it.sharePercent}% ${tr("with")} ${it.name}" } + ("" to "Only mine")
    // Tabs hold two; more partners than one need the room of chips.
    if (options.size > 2) ChipField(partner, "Profit of this workshop", options)
    else LabeledField("Profit of this workshop") { SegmentedTabs(partner, options) }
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
            Text(if (PersonType.Workshop in watch<Set<PersonType>>("types")) "Owner name, address, photos, note" else if (watch<Set<PersonType>>("types").buysOnly) "CNIC, address, balance" else "CNIC, address, rate, balance", style = WyType.Muted)
        }
        WyIcon(WyIcons.ChevronRight, 18.dp, Wy.Muted)
    }
}

/** The rate is what he pays per munn. Of someone who also labours it is his wage. */
private val Set<PersonType>.buysOnly get() = PersonType.Buyer in this && PersonType.Labourer !in this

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
        PhotoError("cnicPhoto")
        if (workshop) TextInput(register("phone2"), "Second phone", keyboard = KeyboardType.Phone)
        else {
            TextInput(register("address"), "Address")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // A buyer's is on the page itself.
                if (!watch<Set<PersonType>>("types").buysOnly) MoneyInput(register("rate"), if (PersonType.Labourer in watch<Set<PersonType>>("types")) "Wage per munn" else "Usual rate per munn", Modifier.weight(1f))
                TextInput(register("phone2"), "Second phone", Modifier.weight(1f), keyboard = KeyboardType.Phone)
            }
        }
        val opening = register<Opening>("opening")
        LabeledField("Balance before using the app") {
            SegmentedTabs(Opening.entries.map { it to it.label }, opening.value, opening.onChange)
        }
        if (opening.value != Opening.None) MoneyInput(register("openingAmount"), "How much")
        TextInput(register("note"), "Note")
        SubmitButton("Done", onDone)
    }
}
