package app.woodyard.feature.workshop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.tr
import app.woodyard.app.useAuth
import app.woodyard.app.useRepo
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.useLive
import app.woodyard.feature.people.PersonActionsMenu
import app.woodyard.feature.people.PersonDetailHeader
import app.woodyard.feature.people.LedgerActivityRow
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.BannerCard
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.CompactStats
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.LinkText
import app.woodyard.ui.components.MainTab
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.ProgressTrack
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.SkeletonBanner
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.TabScreen
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.YearMonth
import kotlin.math.roundToInt

/** Workshop overview, using the same components and navigation as the other main screens. */
@Composable
fun WorkshopDetailScreen(workshopId: String) {
    val repo = useRepo()
    val workshop = useLive(workshopId) { repo.person(workshopId) }

    TabScreen(MainTab.More, header = {
        TopBar("Workshop") {
            workshop.data?.let { PersonActionsMenu(it) }
        }
    }) {
        if (!workshop.loading && workshop.data == null && workshop.error == null) {
            EmptyState(WyIcons.Factory, "Workshop not found", "It may have been removed.")
        } else QueryView(workshop, loading = {
            SkeletonList(1, circle = 56.dp, inCard = false)
            SkeletonBanner()
            SkeletonList(3)
        }) { w ->
            if (w == null) return@QueryView
            PersonDetailHeader(w, showType = false)
            AdvanceBanner(w)
            Actions(w)
            WorkshopStats(w)
            Recent(w)
        }
    }
}

@Composable
private fun AdvanceBanner(w: Person) {
    val visible = can(Permission.SeeAdvance)
    val used = if (w.advanceGiven > 0L) w.advanceUsed.toDouble() / w.advanceGiven else 0.0
    BannerCard(spacing = 10.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(if (visible && w.balance < 0L) "You owe" else "Advance left", style = ts(14, 600, Wy.OnBanner))
            Text(money(Permission.SeeAdvance, Fmt.rs(w.balance)), style = ts(34, 800, Color.White, letterSpacing = (-0.02).em))
        }
        if (visible) {
            ProgressTrack(used.toFloat(), height = 10.dp, trackColor = Color.White.copy(alpha = .28f), fillColor = Color.White)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                val percent = if (w.advanceGiven > 0) " · ${(used * 100).roundToInt()}%" else ""
                Text("${tr("Used")} ${Fmt.rs(w.advanceUsed)}$percent", Modifier.weight(1f), style = ts(13, 600, Wy.OnBanner))
                Text("${tr("Given")} ${Fmt.rs(w.advanceGiven)}", style = ts(13, 600, Wy.OnBanner), textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
private fun Actions(w: Person) {
    val router = LocalRouter.current
    if (!can(Permission.AddStockIn) && !can(Permission.AddMoney)) return
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        if (can(Permission.AddStockIn)) PrimaryButton(
            "Stock in", { router.push(Route.StockIn(workshopId = w.id)) },
            Modifier.weight(1f), ButtonSize.Block, icon = WyIcons.StockIn, padding = 10.dp,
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
        listOf(
            "Bought" to weight(totals.data?.boughtKg),
            "This month" to weight(totals.data?.monthKg),
            "Usual rate" to money(Permission.SeeRates, w.ratePerMunn?.let { Fmt.rs(it) } ?: "Not set"),
        ),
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
    SectionHeader("Recent", action = "Full ledger ›") { router.push(Route.Ledger(workshopId)) }
    QueryView(useLive(workshopId) { repo.ledger(workshopId) }, loading = { SkeletonList(3) }) { lines ->
        val shown = lines.take(3)
        if (shown.isEmpty()) EmptyState(WyIcons.History, "Nothing yet", "Advances and stock in from this workshop show here.")
        else Card {
            shown.forEachIndexed { i, l ->
                LedgerActivityRow(l, workshop, i == shown.lastIndex)
            }
        }
    }
}
