package app.woodyard.feature.workshop

import app.woodyard.ui.theme.WySize
import app.woodyard.ui.components.Figure
import app.woodyard.ui.components.SkeletonHeading
import app.woodyard.ui.components.SkeletonFigures
import app.woodyard.ui.components.SkeletonButton
import app.woodyard.feature.people.AdvanceCard
import app.woodyard.ui.components.SkeletonSummary
import app.woodyard.ui.components.CardRows
import app.woodyard.feature.people.PersonTopBar
import app.woodyard.feature.people.RateHistory
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.tr
import app.woodyard.app.useAuth
import app.woodyard.app.useRepo
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.useLive
import app.woodyard.feature.people.LedgerActivityRow
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.CompactStats
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.LinkText
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.TabScreen
import app.woodyard.ui.components.Text
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt
import java.time.YearMonth

/** Workshop overview, using the same components and navigation as the other main screens. */
@Composable
fun WorkshopDetailScreen(workshopId: String) {
    val repo = useRepo()
    val workshop = useLive(workshopId) { repo.person(workshopId) }

    TabScreen(header = { PersonTopBar(workshop.data, showType = false) }) {
        if (!workshop.loading && workshop.data == null && workshop.error == null) {
            EmptyState(WyIcons.Factory, "Workshop not found", "It may have been removed.")
        } else QueryView(workshop, loading = {
            SkeletonSummary(bar = true)
            SkeletonButton(2)
            SkeletonFigures(3)
            SkeletonHeading()
            SkeletonList(3)
        }) { w ->
            if (w == null) return@QueryView
            AdvanceCard(w)
            Actions(w)
            WorkshopStats(w)
            Recent(w)
            if (can(Permission.SeeRates)) RateHistory(w)
        }
    }
}

@Composable
private fun Actions(w: Person) {
    val router = LocalRouter.current
    if (!can(Permission.AddStockIn) && !can(Permission.AddMoney)) return
    Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap), modifier = Modifier.fillMaxWidth()) {
        if (can(Permission.AddStockIn)) PrimaryButton(
            "Stock in", { router.push(Route.StockIn(workshopId = w.id)) },
            Modifier.weight(1f), icon = WyIcons.StockIn, padding = 10.dp,
        )
        if (can(Permission.AddMoney)) OutlineButton(
            "Give advance", { router.push(Route.GiveAdvance(w.id)) },
            Modifier.weight(1f), icon = WyIcons.Cash, padding = 10.dp,
        )
    }
}

@Composable
private fun WorkshopStats(w: Person) {
    val repo = useRepo()
    val month = YearMonth.now()
    val totals = useLive(w.id, month) { repo.workshopPurchases(w.id, month) }
    val kgPerMunn = useAuth().business.collectAsState().value?.kgPerMunn?.takeIf { it.isFinite() && it > 0 } ?: Fmt.KG_PER_MUNN
    fun weight(kg: Double?) = kg?.let { "${Fmt.num(it / kgPerMunn)} ${tr("munn")}" } ?: "—"
    CompactStats(
        Figure("Bought", weight(totals.data?.boughtKg)),
        Figure("This month", weight(totals.data?.monthKg)),
        Figure("Usual rate", money(Permission.SeeRates, w.ratePerMunn?.let { Fmt.rs(it) } ?: "Not set")),
    )
    if (totals.error != null) {
        LinkText("Try again", totals.refetch)
    } else if (totals.data?.fromCache == true) {
        Text("Cached totals", Modifier.padding(start = 2.dp), style = WyType.Caption)
    }
}

/** Last three ledger lines, using the existing list row and icon badges. */
@Composable
private fun Recent(workshop: Person) {
    val repo = useRepo()
    val router = LocalRouter.current
    val workshopId = workshop.id
    SectionHeader("Recent", action = "Full ledger ›", onAction = { router.push(Route.Ledger(workshopId)) })
    QueryView(useLive(workshopId) { repo.ledger(workshopId) }, loading = { SkeletonList(3) }) { lines ->
        val shown = lines.take(3)
        if (shown.isEmpty()) EmptyState(WyIcons.History, "Nothing yet", "Advances and stock in from this workshop show here.", fill = false)
        else CardRows(shown, { it.id }) { line, last -> LedgerActivityRow(line, workshop, last) }
    }
}
