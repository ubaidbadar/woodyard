package app.woodyard.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.woodyard.app.useAuth
import app.woodyard.app.useRepo
import app.woodyard.data.BusinessRepository
import app.woodyard.data.HomeSummary
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Warehouse
import app.woodyard.data.model.ratePerMunnText
import app.woodyard.data.useLive
import app.woodyard.feature.auth.BusinessTitle
import app.woodyard.feature.common.CityField
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.platform.SystemBackHandler
import app.woodyard.platform.useContactPicker
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.LinkText
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.StepHeader
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.WeightInput
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormErrorNotice
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormValues
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt
import kotlinx.coroutines.launch

/** Setup steps 2 to 4. Step 1, the business itself, is `SetUpBusinessScreen`. */
private enum class SetupStep(val title: String, val hint: String, val one: String, val add: String) {
    Labourers("Who works for you?", "Add your labourers one by one. Only the name is needed.", "New labourer", "Add labourer"),
    Warehouses("Where do you keep the sawdust?", "Add one warehouse or more. You can change it later.", "New warehouse", "Add warehouse"),
    Workshops("Which workshops do you buy from?", "Their price fills in by itself on every stock in.", "New workshop", "Add workshop"),
}

/** One line under the form: something already added in this step. */
private class SetupItem(val id: String, val name: String, val detail: String, val edit: Route)

/**
 * The first visit to a new business: labourers, then warehouses, then workshops. Each step is one
 * small form that empties after "Add", with everything added so far below it. Every "Add" is saved
 * at once, so closing the app loses nothing. [onDone] runs when the last step is finished or skipped.
 */
@Composable
fun SetupScreen(summary: HomeSummary, onDone: () -> Unit) {
    val repo = useRepo()
    val scope = rememberCoroutineScope()
    val city = useAuth().business.collectAsState().value?.city.orEmpty()
    // Opens on the last step that has something in it.
    var index by rememberSaveable {
        mutableStateOf(when {
            summary.hasWorkshop -> 2
            summary.hasWarehouse -> 1
            else -> 0
        })
    }
    val step = SetupStep.entries[index]
    val name = remember { FocusRequester() }
    // "Next" also saves what is typed in the form but not added yet.
    var leaving by remember { mutableStateOf(false) }
    fun next() {
        if (index < SetupStep.entries.lastIndex) index++
        else scope.launch { repo.finishSetup(); onDone() }
    }
    Form(
        defaultValues = mapOf("name" to "", "phone" to "", "rate" to "", "city" to city, "stock" to "", "advance" to ""),
        schema = schema { required("name", "Type a name") },
        onSubmit = {
            val leave = leaving
            leaving = false
            repo.add(step, data, city)
            onReset()
            // Labourers usually earn the same, so the wage stays for the next one.
            if (step == SetupStep.Labourers && !leave) setValue("rate", data.string("rate"))
            if (leave) next() else name.requestFocus()
        },
    ) {
        fun move(change: () -> Unit) { form.reset(); change() }
        SystemBackHandler(index > 0) { move { index-- } }
        val items = setupItems(step)
        val typed = watch<String>("name").isNotBlank()
        Screen(
            step = index,
            top = {
                Column {
                    Row(Modifier.fillMaxWidth().height(WySize.Header).padding(horizontal = WySize.Gutter), verticalAlignment = Alignment.CenterVertically) {
                        if (index > 0) IconButton(WyIcons.Back, "Back", { move { index-- } }, color = Wy.Text)
                        BusinessTitle(Modifier.weight(1f))
                        if (items?.isEmpty() == true) LinkText("Skip", { move(::next) }, size = 16, enabled = !loading)
                    }
                    StepHeader(index + 2, SetupStep.entries.size + 1, step.title)
                }
            },
            bottom = {
                Column {
                    FormErrorNotice(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), summarizeFields = true)
                    SaveBar {
                        PrimaryButton(
                            if (step == SetupStep.entries.last()) "Finish" else "Next",
                            { if (typed) { leaving = true; submit() } else move(::next) },
                            Modifier.weight(1f), ButtonSize.Hero, enabled = typed || !items.isNullOrEmpty(), loading = loading,
                        )
                    }
                }
            },
        ) {
            Text(step.hint, style = WyType.Muted)
            QuickAdd(step, Modifier.focusRequester(name)) { leaving = false; submit() }
            if (!items.isNullOrEmpty()) AddedItems(items)
        }
    }
}

/** Saves one labourer, warehouse or workshop with the few things asked here; the rest can be added later. */
private suspend fun BusinessRepository.add(step: SetupStep, data: FormValues, city: String) {
    val name = data.string("name")
    val rate = ratePerMunnText(data.string("rate"))
    when (step) {
        SetupStep.Labourers -> savePerson(
            Person("", name, PersonType.Labourer, city, phone = data.string("phone"), rate = rate), setOf(PersonType.Labourer), 0,
        )
        SetupStep.Warehouses -> saveWarehouse(Warehouse("", name, data.string("city"), 0.0), data.number("stock") * Fmt.KG_PER_MUNN)
        SetupStep.Workshops -> savePerson(
            Person("", name, PersonType.Workshop, city, rate = rate), setOf(PersonType.Workshop), 0, data.number("advance").toLong(),
        )
    }
}

@Composable
private fun FormScope.QuickAdd(step: SetupStep, nameModifier: Modifier, onAdd: () -> Unit) {
    val pick = useContactPicker { name, phone -> setValue("name", name); setValue("phone", phone) }
    Card(padding = PaddingValues(WySize.Gutter), spacing = WySize.SectionGap) {
        SectionHeader(step.one, action = "From contacts".takeIf { step == SetupStep.Labourers }, onAction = pick)
        when (step) {
            SetupStep.Labourers -> {
                TextInput(register("name"), "Name", nameModifier)
                Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
                    TextInput(register("phone"), "Phone", Modifier.weight(1f), placeholder = "0300 1234567", keyboard = KeyboardType.Phone)
                    MoneyInput(register("rate"), "Wage per munn", Modifier.weight(1f))
                }
            }
            SetupStep.Warehouses -> {
                TextInput(register("name"), "Warehouse name", nameModifier, placeholder = "Main warehouse")
                Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
                    CityField(register("city"), Modifier.weight(1f))
                    WeightInput(register("stock"), "Stock now", Modifier.weight(1f))
                }
            }
            SetupStep.Workshops -> {
                TextInput(register("name"), "Workshop name", nameModifier)
                Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
                    MoneyInput(register("rate"), "Rate per munn", Modifier.weight(1f))
                    MoneyInput(register("advance"), "Advance given now", Modifier.weight(1f))
                }
            }
        }
        OutlineButton(step.add, onAdd, Modifier.fillMaxWidth(), icon = WyIcons.Plus, height = 48.dp)
    }
}

/** What this step already has, or null while it loads. */
@Composable
private fun setupItems(step: SetupStep): List<SetupItem>? {
    val repo = useRepo()
    val people = useLive { repo.people() }.data ?: return null
    val warehouses = useLive { repo.warehouses() }.data ?: return null
    return when (step) {
        SetupStep.Labourers -> people.filter { PersonType.Labourer in it.types }
            .map { SetupItem(it.id, it.name, line(it.phone, it.rate).ifBlank { it.city }, Route.PersonForm(it.id)) }
        SetupStep.Warehouses -> warehouses
            .map { SetupItem(it.id, it.name, line(it.city, Fmt.munn(it.stockKg)), Route.EditWarehouse(it.id)) }
        SetupStep.Workshops -> people.filter { it.type == PersonType.Workshop }
            .map { SetupItem(it.id, it.name, line(it.rate, it.advanceGiven.takeIf { rs -> rs > 0 }?.let(Fmt::rs)).ifBlank { it.city }, Route.WorkshopForm(it.id)) }
    }
}

private fun line(vararg parts: String?) = parts.filter { !it.isNullOrBlank() }.joinToString(" · ")

/** "Edit" opens the full form, where a photo, address and the rest can be added. */
@Composable
private fun AddedItems(items: List<SetupItem>) {
    val router = LocalRouter.current
    SectionHeader("Added", note = "${items.size}")
    Card {
        items.forEachIndexed { i, item ->
            ListRow(
                item.name, subtitle = item.detail, last = i == items.lastIndex, onClick = { router.push(item.edit) },
                leading = { Avatar(Fmt.initials(item.name), Tones.Green, 40.dp) },
                trailing = { Text("Edit", style = WyType.Action) },
            )
        }
    }
}
