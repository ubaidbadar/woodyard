package app.woodyard.feature.common

import app.woodyard.app.tr
import app.woodyard.data.readyNow
import app.woodyard.data.model.Permission
import app.woodyard.data.model.ExpenseType
import androidx.compose.ui.graphics.Color
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.Person
import app.woodyard.data.model.owedByMe
import app.woodyard.data.model.PersonType
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tone
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.util.Fmt

/** Icon and soft colour for each kind of entry, same on Home, Day book and Search. */
fun EntryKind.visual(): Pair<WyIconPath, Tone> = when (this) {
    EntryKind.StockIn -> WyIcons.StockIn to Tones.Green
    EntryKind.Truck -> WyIcons.Truck to Tones.Buyer
    EntryKind.MoneyIn -> WyIcons.Cash to Tones.Success
    EntryKind.MoneyOut, EntryKind.Advance -> WyIcons.Cash to Tones.Workshop
    EntryKind.Wages -> WyIcons.Person to Tones.Labour
    EntryKind.Expense -> WyIcons.Receipt to Tones.Off.copy(fg = Wy.Label)
    EntryKind.Move -> WyIcons.Move to Tones.Off.copy(fg = Wy.Label)
    EntryKind.Correction -> WyIcons.Trend to Tones.Off.copy(fg = Wy.Label)
}

/** Which switch shows this person's balance: buyers' "What buyers owe you", everyone else's "Advance and what you owe". */
val Person.balancePermission get() = if (type == PersonType.Buyer) Permission.SeeBuyerBalances else Permission.SeeAdvance

/** "Words say who owes whom." Text and colour for a person's balance. A partner's share is only owed once the buyer has paid. */
fun Person.balanceLabel(): Pair<String, Color>? {
    val b = readyNow
    if (b == 0L) return if (waiting > 0) "${tr("Waiting for buyer")} ${Fmt.rs(waiting)}" to Wy.Muted else null
    return when (type) {
        PersonType.Workshop -> if (b > 0) "Advance ${Fmt.rs(b)}" to Wy.Primary700 else "You owe ${Fmt.rs(b)}" to Wy.MoneyOut
        PersonType.Buyer -> if (b > 0) "Owes you ${Fmt.rs(b)}" to Wy.MoneyIn else "You owe ${Fmt.rs(b)}" to Wy.MoneyOut
        else -> if (b > 0) "You owe ${Fmt.rs(b)}" to Wy.MoneyOut else "Owes you ${Fmt.rs(b)}" to Wy.MoneyIn
    }
}

/** Grey line under a person's name in pickers: what matters for that field. */
fun Person.pickerLine(): String = when (type) {
    PersonType.Workshop -> "$city · " + if (advanceLeft > 0) "Advance left ${Fmt.rs(advanceLeft)}" else "No advance"
    PersonType.Labourer -> "You owe ${Fmt.rs(owedByMe)} · Advance left ${Fmt.rs(advanceLeft)}"
    PersonType.Buyer -> "$city · owes you ${Fmt.rs(balance.coerceAtLeast(0))}"
    else -> "${type.label} · $city"
}

/** Icon saved with an expense type (a short name, so it can live in Firestore). */
fun ExpenseType.iconPath(): WyIconPath = when (icon) {
    "truck" -> WyIcons.Truck
    "cash" -> WyIcons.Cash
    "warehouse" -> WyIcons.Warehouse
    "edit" -> WyIcons.Edit
    "trend" -> WyIcons.Trend
    else -> WyIcons.Receipt
}
