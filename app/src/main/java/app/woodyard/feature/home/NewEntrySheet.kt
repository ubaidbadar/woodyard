package app.woodyard.feature.home

import app.woodyard.feature.truck.maySellStock
import app.woodyard.ui.theme.WyType
import app.woodyard.app.LocalAccess
import app.woodyard.data.model.Permission
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.navigation.BalanceTab
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.boxShadow
import app.woodyard.ui.components.press
import app.woodyard.ui.components.rounded
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Tone
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts

private data class EntryTile(val title: String, val hint: String, val icon: WyIconPath, val tone: Tone, val route: Route, val needs: Permission)

private val grey get() = Tones.Off.copy(fg = Wy.Label)

private val tiles get() = listOf(
    EntryTile("Stock in", "Sawdust bought and brought to warehouse", WyIcons.StockIn, Tones.Green, Route.StockIn(), Permission.AddStockIn),
    EntryTile("Send truck", "Sell to factory or brick kiln", WyIcons.Truck, Tones.Green, Route.SendTruck(), Permission.SendTrucks),
    EntryTile("Money in", "Payment taken from a buyer", WyIcons.Cash, Tones.Green, Route.Payment(moneyIn = true), Permission.AddMoney),
    EntryTile("Money out / advance", "Advance or payment to anyone", WyIcons.Upload, Tones.Danger, Route.Payment(), Permission.AddMoney),
    EntryTile("Pay wages", "Labourers who are still owed", WyIcons.Person, Tones.Green, Route.Balances(BalanceTab.ToGive), Permission.AddMoney),
    EntryTile("Expense", "Rent, diesel, bags, tea, repair", WyIcons.Receipt, grey, Route.Expense, Permission.AddExpenses),
    EntryTile("Sell stock", "To another business of yours", WyIcons.Tag, Tones.Green, Route.SellStock, Permission.SendTrucks),
    EntryTile("Move stock", "From one warehouse to another", WyIcons.Move, grey, Route.MoveStock(), Permission.MoveStock),
    EntryTile("Stock correction", "After weighing, waste, drying", WyIcons.Trend, grey, Route.StockCorrection(), Permission.MoveStock),
)

/** "Add new": the raised + opens this. Picking a tile replaces the sheet with that form. */
@Composable
fun NewEntrySheet() {
    val router = LocalRouter.current
    Sheet("Add new", router::back, background = Wy.Page, titleSize = 22, gap = 10.dp, maxHeight = 740.dp) {
        // Only what their switches allow (Settings › Staff); the owner sees all.
        val access = LocalAccess.current
        val sells = maySellStock()
        tiles.filter { access.can(it.needs) && (sells || it.route != Route.SellStock) }.chunked(2).forEach { row ->
            // Both tiles of a row are as tall as the taller one.
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { t -> Tile(t, Modifier.weight(1f).fillMaxHeight()) { router.replace(t.route) } }
            }
        }
        if (access.can(Permission.EditPeople)) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlineButton(
                "Add a person", { router.replace(Route.PersonForm()) }, Modifier.weight(1f),
                color = Wy.Primary700, icon = WyIcons.PersonAdd, fontSize = 15, weight = 600, padding = 12.dp,
            )
            OutlineButton(
                "Add a workshop", { router.replace(Route.WorkshopForm()) }, Modifier.weight(1f),
                color = Wy.Primary700, icon = WyIcons.Plus, fontSize = 15, weight = 600, padding = 12.dp,
            )
        }
    }
}

@Composable
private fun Tile(t: EntryTile, modifier: Modifier, onClick: () -> Unit) {
    val shape = rounded(20)
    Column(
        modifier
            .heightIn(min = 112.dp)
            .boxShadow(shape, 6.dp, 18.dp, Wy.TileShadow)
            .background(Wy.Card, shape)
            .border(1.dp, Wy.BarBorder, shape)
            .press(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconCircle(t.icon, t.tone, 42.dp, 22.dp)
        Text(t.title, style = WyType.Section)
        Text(t.hint, style = ts(13, 400, Wy.Muted, lineHeight = 1.4.em))
    }
}
