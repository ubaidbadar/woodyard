package app.woodyard.feature.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import app.woodyard.app.can
import app.woodyard.app.useAuth
import app.woodyard.app.useRepo
import app.woodyard.data.BusinessRepository
import app.woodyard.data.Names
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.ratePerMunnText
import app.woodyard.feature.common.CityField
import app.woodyard.feature.common.NameFields
import app.woodyard.feature.common.nameValues
import app.woodyard.feature.common.names
import app.woodyard.feature.common.setNames
import app.woodyard.platform.useContactPicker
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormErrorNotice
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormValues
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize

/*
 * A labourer or workshop added in a few seconds: name, phone, city and rate. Used by the first-time
 * setup and inside the pick lists of Stock in. Photo, CNIC and the rest are on the full form.
 */

/** [cityId] is already chosen: the office city. */
internal fun quickPersonValues(cityId: String) = nameValues() + mapOf("phone" to "", "city" to cityId, "rate" to "", "advance" to "")

internal val quickPersonSchema = schema {
    rule("name") { v -> "Type a name".takeIf { v.names().isBlank } }
    required("city", "Choose the city")
}

internal suspend fun BusinessRepository.addQuickPerson(type: PersonType, data: FormValues) = savePerson(
    Person("", data.names().shown(), type, "", names = data.names(), cityId = data.string("city"), phone = data.string("phone"), rate = ratePerMunnText(data.string("rate"))),
    setOf(type), openingBalance = 0, initialAdvance = data.number("advance").toLong(),
)

@Composable
internal fun FormScope.QuickPersonFields(type: PersonType, nameModifier: Modifier = Modifier) {
    val workshop = type == PersonType.Workshop
    val pick = useContactPicker { name, phone -> if (workshop) setNames(Names.of(name)) else setValue("name", name); setValue("phone", phone) }
    val contacts = @Composable { IconButton(WyIcons.People, "From contacts", pick, color = Wy.Primary700) }
    if (workshop) NameFields("Workshop name", nameModifier, trailing = contacts)
    else TextInput(register("name"), "Name", nameModifier, trailing = contacts)
    Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
        TextInput(register("phone"), "Phone", Modifier.weight(1f), placeholder = "0300 1234567", keyboard = KeyboardType.Phone)
        CityField(register("city"), Modifier.weight(1f))
    }
    val money = workshop && can(Permission.AddMoney)
    val rated = can(Permission.SeeRates) && type != PersonType.Other
    if (rated || money) Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
        if (rated) MoneyInput(register("rate"), if (type == PersonType.Labourer) "Wage per munn" else "Rate per munn", Modifier.weight(1f), placeholder = "Optional")
        if (money) MoneyInput(register("advance"), "Advance given now", Modifier.weight(1f), placeholder = "Optional")
    }
}

private fun addLabel(type: PersonType) = when (type) {
    PersonType.Workshop -> "Add workshop"
    PersonType.Labourer -> "Add labourer"
    PersonType.Buyer -> "Add buyer"
    else -> "Add person"
}

/** The same boxes with their own button, for a sheet over another form. [onAdded] gets the saved person. */
@Composable
internal fun QuickPersonForm(type: PersonType, onAdded: (Person) -> Unit) {
    val repo = useRepo()
    val city = useAuth().business.collectAsState().value?.cityId.orEmpty()
    Form(
        defaultValues = quickPersonValues(city),
        schema = quickPersonSchema,
        onSubmit = { onAdded(repo.addQuickPerson(type, data)) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(WySize.FormGap)) {
            QuickPersonFields(type)
            FormErrorNotice()
            PrimaryButton(addLabel(type), submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = loading)
        }
    }
}
