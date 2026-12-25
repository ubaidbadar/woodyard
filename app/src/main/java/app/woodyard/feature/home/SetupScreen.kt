package app.woodyard.feature.home

import app.woodyard.ui.components.EndIconButton
import app.woodyard.ui.components.CardRows
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.StepHeader
import app.woodyard.ui.components.Screen
import app.woodyard.feature.auth.SetupBar
import app.woodyard.feature.auth.SETUP_STEPS
import androidx.compose.ui.Alignment
import app.woodyard.ui.form.live
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import app.woodyard.app.useAuth
import app.woodyard.app.useRepo
import app.woodyard.data.BusinessRepository
import app.woodyard.data.HomeSummary
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Warehouse
import app.woodyard.data.useLive
import app.woodyard.feature.auth.BusinessTitle
import app.woodyard.feature.auth.LogoutAction
import app.woodyard.feature.common.CityField
import app.woodyard.feature.people.QuickPersonFields
import app.woodyard.feature.people.addQuickPerson
import app.woodyard.feature.people.quickPersonSchema
import app.woodyard.feature.people.quickPersonValues
import app.woodyard.feature.warehouse.InChargeField
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.platform.SystemBackHandler
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.LinkText
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.WeightInput
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormValues
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt
import kotlinx.coroutines.launch

/**
 * Setup steps 2 to 4. Step 1, the business itself, is `SetUpBusinessScreen`. Labourers and workshops can
 * also be added while saving a stock in; a warehouse cannot, so that step is the one that is [needed].
 */
private enum class SetupStep(val title: String, val hint: String, val one: String, val add: String, val needed: Boolean = false) {
    Labourers("Who works for you?", "Add your labourers one by one. Only the name is needed.", "New labourer", "Add labourer"),
    Warehouses("Where do you keep the sawdust?", "Add at least one. Every stock in goes to a warehouse.", "New warehouse", "Add warehouse", needed = true),
    Workshops("Which workshops do you buy from?", "Their price fills in by itself on every stock in.", "New workshop", "Add workshop"),
}

/** One line under the form: something already added in this step. */
private class SetupItem(val name: String, val detail: String, val edit: Route)

/**
 * The first visit to a new business: labourers, then warehouses, then workshops. Each step is one
 * small form that empties after "Add", with everything added so far below it. Every "Add" is saved
 * at once, so closing the app loses nothing. [onDone] runs when the last step is finished or skipped.
 */
@Composable
fun SetupScreen(summary: HomeSummary, onDone: () -> Unit) {
    val repo = useRepo()
    val scope = rememberCoroutineScope()
    val city = useAuth().business.collectAsState().value?.cityId.orEmpty()
    // Opens on the last step that has something in it.
    var index by rememberSaveable {
        mutableStateOf(when {
            !summary.hasWarehouse -> 0
            summary.hasWorkshop -> 2
            else -> 1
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
        defaultValues = quickPersonValues(city) + mapOf("stock" to "", "inCharge" to ""),
        schema = quickPersonSchema,
        onSubmit = {
            val leave = leaving
            leaving = false
            repo.add(step, data)
            onReset()
            // Labourers usually earn the same, so the wage stays for the next one.
            if (step == SetupStep.Labourers && !leave) setValue("rate", data.string("rate"))
            if (leave) next() else name.requestFocus()
        },
    ) {
        fun move(change: () -> Unit) { form.reset(); change() }
        SystemBackHandler(index > 0) { move { index-- } }
        val items = setupItems(step)
        val typed = live { watch<String>("name").isNotBlank() || watch<String>("urdu").isNotBlank() }
        Screen(
            step = index,
            top = {
                Row(Modifier.fillMaxWidth().height(WySize.Header).padding(start = if (index > 0) 4.dp else WySize.Gutter, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (index > 0) IconButton(WyIcons.Back, "Back", { move { index-- } }, color = Wy.Text)
                    BusinessTitle(Modifier.weight(1f))
                    if (!step.needed && items.isNullOrEmpty()) LinkText("Skip", { move(::next) }, Modifier.padding(horizontal = 8.dp), enabled = !loading)
                    if (!loading) LogoutAction()
                }
                StepHeader(index + 2, SETUP_STEPS, step.title)
            },
            bottom = {
                SetupBar {
                    PrimaryButton(
                        if (step == SetupStep.entries.last()) "Finish" else "Next",
                        { if (typed) { leaving = true; submit() } else move(::next) },
                        it, ButtonSize.Hero, enabled = typed || !items.isNullOrEmpty(), loading = loading,
                    )
                }
            },
        ) {
            Text(step.hint, style = WyType.BodyMuted)
            QuickAdd(step, Modifier.focusRequester(name)) { leaving = false; submit() }
            if (!items.isNullOrEmpty()) AddedItems(step, items)
        }
    }
}

private suspend fun BusinessRepository.add(step: SetupStep, data: FormValues) {
    when (step) {
        SetupStep.Labourers -> addQuickPerson(PersonType.Labourer, data)
        SetupStep.Workshops -> addQuickPerson(PersonType.Workshop, data)
        SetupStep.Warehouses -> saveWarehouse(
            Warehouse("", data.string("name"), "", 0.0, cityId = data.string("city"), inCharge = data.string("inCharge").ifBlank { null }),
            data.number("stock") * Fmt.KG_PER_MUNN,
        )
    }
}

@Composable
private fun FormScope.QuickAdd(step: SetupStep, nameModifier: Modifier, onAdd: () -> Unit) {
    Card(padding = PaddingValues(WySize.Gutter), spacing = WySize.SectionGap) {
        // The keyboard's last Next adds too, and the button at the bottom saves what is still typed here.
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionHeader(step.one, Modifier.weight(1f))
            EndIconButton(WyIcons.Plus, step.add, onAdd)
        }
        when (step) {
            SetupStep.Labourers -> QuickPersonFields(PersonType.Labourer, nameModifier)
            SetupStep.Workshops -> QuickPersonFields(PersonType.Workshop, nameModifier)
            SetupStep.Warehouses -> {
                TextInput(register("name"), "Warehouse name", nameModifier, placeholder = "Main warehouse")
                Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
                    WeightInput(register("stock"), "Stock now", Modifier.weight(1f))
                    CityField(register("city"), Modifier.weight(1f))
                }
                InChargeField(register("inCharge"))
            }
        }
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
            .map { SetupItem(it.name, line(it.phone, it.city, it.rate), Route.PersonForm(it.id)) }
        SetupStep.Warehouses -> warehouses
            .map { SetupItem(it.name, line(it.city, Fmt.munn(it.stockKg), it.inCharge), Route.EditWarehouse(it.id)) }
        SetupStep.Workshops -> people.filter { it.type == PersonType.Workshop }
            .map { SetupItem(it.name, line(it.city, it.rate, it.advanceGiven.takeIf { rs -> rs > 0 }?.let(Fmt::rs)), Route.WorkshopForm(it.id)) }
    }
}

private fun line(vararg parts: String?) = parts.filter { !it.isNullOrBlank() }.joinToString(" · ")

/** "Edit" opens the full form, where a photo, address and the rest can be added. */
@Composable
private fun AddedItems(step: SetupStep, items: List<SetupItem>) {
    val router = LocalRouter.current
    SectionHeader("Added", note = "${items.size}")
    CardRows(items, { it.edit }) { item, last ->
        ListRow(
            item.name, subtitle = item.detail, last = last, onClick = { router.push(item.edit) },
            leading = {
                when (step) {
                    SetupStep.Labourers -> Avatar(Fmt.initials(item.name), Tones.Labour, 40.dp)
                    SetupStep.Warehouses -> IconCircle(WyIcons.Warehouse, Tones.Green, 40.dp)
                    SetupStep.Workshops -> Avatar(Fmt.initials(item.name), Tones.Workshop, 40.dp)
                }
            },
            trailing = { Text("Edit", style = WyType.Action) },
        )
    }
}
