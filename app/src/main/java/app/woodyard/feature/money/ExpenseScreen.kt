package app.woodyard.feature.money

import app.woodyard.data.rememberById
import app.woodyard.util.Fmt
import app.woodyard.feature.common.PhotosField
import app.woodyard.ui.components.ChipField
import app.woodyard.app.LocalAccess
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.woodyard.app.useRepo
import app.woodyard.data.ExpenseDraft
import app.woodyard.data.useLive
import app.woodyard.feature.common.asChoices
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.FormCard
import app.woodyard.ui.components.MoneyInput
import androidx.compose.foundation.layout.Column
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.Choice
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.SelectField
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormErrorNotice
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.WyType
import java.time.LocalDate

/** Any cost: type chips, amount, which warehouse or truck it belongs to, paid now or later. */
@Composable
fun ExpenseScreen() {
    val repo = useRepo()
    val router = LocalRouter.current
    Form(
        defaultValues = mapOf(
            "typeId" to "", "amount" to "", "warehouseId" to "", "truckId" to "", "paidToId" to "",
            "paidNow" to true, "photos" to emptyList<String>(),
        ),
        schema = schema {
            required("typeId", "Choose what it was for.")
            positive("amount", "Type how much it was.")
            // Pay later must say who is owed, or the bill would not show in "To give".
            rule("paidToId", required = false) { v -> "Choose who you will pay later.".takeIf { !v.bool("paidNow") && v.string("paidToId").isBlank() } }
        },
        onSubmit = {
            repo.saveExpense(
                ExpenseDraft(
                    typeId = data.string("typeId"), amount = data.number("amount").toLong(),
                    warehouseId = data.string("warehouseId").ifBlank { null }, truckId = data.string("truckId").ifBlank { null },
                    paidToId = data.string("paidToId").ifBlank { null }, paidNow = data.bool("paidNow"),
                    photos = data.get("photos"), date = LocalDate.now(),
                ),
            )
            router.back()
        },
    ) {
        val onTruck = watch<String>("truckId").isNotBlank()
        Screen(
            top = { TopBar("Expense") },
            bottom = { MoneySaveBar(if (onTruck) "Counts in truck profit" else "Saved with date and time") },
        ) {
            FormErrorNotice()
            FormCard {
                TypeChips()
                MoneyInput(register("amount"), "Amount")
                WhereFields()
            }
            FormCard {
                val paidNow = register<Boolean>("paidNow")
                Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
                    SegmentedTabs(listOf(true to "Paid now", false to "Pay later"), paidNow.value, paidNow.onChange)
                    Text("Pay later keeps it in \"To give\" until you pay.", style = WyType.Muted)
                }
                PaidTo()
                PhotosField("Bill photo", "Add bill photo")
            }
        }
    }
}

/** First five shown types as chips, then "More" for the full list in Settings. */
@Composable
private fun FormScope.TypeChips() {
    val repo = useRepo()
    val router = LocalRouter.current
    val types = useLive { repo.expenseTypes() }.data.orEmpty().filter { it.shown }
    ChipField(register<String>("typeId"), "Type", types.take(5).map { it.id to it.name }) {
        Chip("More", false, { router.push(Route.ExpenseTypes) })
    }
}

@Composable
private fun FormScope.WhereFields() {
    val repo = useRepo()
    val warehouses = useLive { repo.warehouses() }.data.orEmpty()
    val trucks = useLive { repo.trucks() }.data.orEmpty()
    val people = useLive { repo.people() }.data.orEmpty()
    val byId = rememberById(people)
    Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
        SelectField(
            register<String>("warehouseId"), "Warehouse", "Warehouse",
            warehouses.map { Choice(it.id, it.city, it.name, icon = WyIcons.Warehouse, tone = Tones.Green) },
            Modifier.weight(1f), none = "None",
        )
        SelectField(
            register<String>("truckId"), "Truck", "Truck",
            trucks.filter { it.soldTo == null && !it.cancelled }.map { Choice(it.id, it.name(byId), listOf(Fmt.dayMonth(it.date), it.number).filter(String::isNotEmpty).joinToString(" · "), icon = WyIcons.Truck, tone = Tones.Buyer) },
            Modifier.weight(1f), none = "None",
        )
    }
}

@Composable
private fun FormScope.PaidTo() {
    val repo = useRepo()
    val people = LocalAccess.current.visible(useLive { repo.people() }.data.orEmpty())
    val later = !watch<Boolean>("paidNow")
    SelectField(
        register<String>("paidToId"), if (later) "Pay to" else "Paid to (optional)", "Paid to",
        people.asChoices { it.type.label },
    )
}
