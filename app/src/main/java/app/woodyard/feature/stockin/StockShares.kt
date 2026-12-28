package app.woodyard.feature.stockin

import app.woodyard.ui.components.SumTotal
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.tr
import app.woodyard.data.Share
import app.woodyard.data.model.Person
import app.woodyard.data.sourceName
import app.woodyard.ui.components.SumLine
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.lineAbove
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt

/** What each partner gets of a stock in, and how it is worked out: only the workshops he shares, with their part of the labour. [box] is the card around each. */
@Composable
internal fun StockShares(shares: List<Share>, people: Map<String, Person>, box: Modifier) = shares.forEach { s ->
    val name = people[s.partnerId]?.name ?: tr("Partner")
    Column(box.fillMaxWidth().padding(WySize.PagePadding), verticalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
        Text("$name, ${tr("collecting partner")}", style = WyType.Section)
        SumLine("Price to my business", Fmt.rs(s.inside), "${Fmt.munn(s.kg)} × ${Fmt.rs(s.insideRate)}")
        s.pickups.forEach { p -> SumLine(tr("Paid to {name}").replace("{name}", tr(p.sourceName(people))), "− ${Fmt.rs(p.bill)}") }
        if (s.labour > 0) SumLine("Labour, rickshaw", "− ${Fmt.rs(s.labour)}")
        SumLine(if (s.profit < 0) "Loss" else "Profit", Fmt.rs(s.profit))
        Column(Modifier.lineAbove(Wy.Line, 10.dp), verticalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
            SumTotal("$name ${tr("gets")} ${s.percent}%", Fmt.rs(s.amount), Wy.Primary700, rule = false)
            // A loss is all yours, whatever he shares.
            if (s.profit < 0) SumTotal("You", Fmt.rsMinus(s.profit), Wy.MoneyOut, rule = false)
            else SumTotal("${tr("You keep")} ${100 - s.percent}%", Fmt.rs(s.profit - s.amount), rule = false)
        }
    }
}
