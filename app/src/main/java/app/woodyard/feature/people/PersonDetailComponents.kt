package app.woodyard.feature.people

import app.woodyard.feature.common.balancePermission
import app.woodyard.ui.components.EndFigure
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.components.TopBar
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.tr
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.Rows
import app.woodyard.ui.components.Card
import app.woodyard.data.model.RateChange
import app.woodyard.data.useLive
import app.woodyard.app.useRepo
import app.woodyard.data.model.LedgerLine
import app.woodyard.data.model.Permission
import app.woodyard.data.isPayment
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.feature.common.PhotoThumb
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.Text
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt

/** Header of a person's page: back, photo, name and where they are, then the ⋮ actions. */
@Composable
fun PersonTopBar(person: Person?, showType: Boolean = true) {
    if (person == null) return TopBar("")
    TopBar(
        person.name,
        subtitle = listOf(if (showType) (person.partnerRole?.let { tr(it.label) } ?: person.types.joinToString(", ") { tr(it.label) }) else "", person.city, person.phone)
            .filter { it.isNotBlank() }.joinToString(" · "),
        leading = {
            val photo = person.photo
            if (photo != null) PhotoThumb(photo, Modifier.size(WySize.HeaderPhoto), CircleShape)
            else Avatar(Fmt.initials(person.name), person.type.tone, WySize.HeaderPhoto, 15)
        },
    ) { PersonActionsMenu(person) }
}

/** A truck sent to a buyer is said as the sawdust it carried; before that it was said as "Truck". */
internal fun LedgerLine.isTruck() = title.startsWith("Sawdust") || title.startsWith("Truck")

internal fun LedgerLine.isWagesEarned() =
    title.startsWith("Wages earned", ignoreCase = true) || title.startsWith("Wages · stock in", ignoreCase = true)

/** What a tap on a ledger line does: a stock in opens in full, a payment opens to be changed, anything else can be cancelled. Trucks are changed on their own page. */
@Composable
internal fun LedgerLine.onTap(): (() -> Unit)? {
    val router = LocalRouter.current
    if (cancelled || entryId.isBlank() || isTruck()) return null
    if (title.startsWith("Stock in", true) || isWagesEarned()) return { router.push(Route.StockInDetail(entryId)) }
    if (!can(Permission.EditOld)) return null
    return { router.push(if (isPayment) Route.EditPayment(entryId) else Route.CancelEntry(entryId)) }
}

/** A line of any ledger: what it was and when, how it moved the balance and what the balance was after it. */
@Composable
fun LedgerActivityRow(line: LedgerLine, person: Person, last: Boolean, modifier: Modifier = Modifier) {
    val seen = person.balancePermission
    val visible = can(seen)
    val stock = line.title.startsWith("Stock in", ignoreCase = true)
    val earned = line.isWagesEarned()
    val advance = line.title.startsWith("Advance given", ignoreCase = true)
    val truck = line.isTruck()
    val icon = if (stock || earned) WyIcons.StockIn else if (truck) WyIcons.Truck else WyIcons.Cash
    val tone = when {
        line.cancelled -> Tones.Off
        stock || earned -> Tones.Green
        truck -> Tones.Buyer
        advance -> Tones.Workshop
        line.change < 0 || line.title.startsWith("Wages paid") -> Tones.Danger
        else -> Tones.Green
    }
    val label = when {
        person.type == PersonType.Workshop && line.balanceAfter < 0L -> tr("You owe")
        line.balanceLabel == "Advance left" -> tr("Left")
        line.balanceLabel == "Wages due" -> tr("Due")
        else -> tr(line.balanceLabel)
    }
    val detail = listOfNotNull(Fmt.dayMonth(line.date), line.detail.takeIf { it.isNotBlank() }, line.partPaid?.let { money(seen, it) },
        tr("Cancelled").takeIf { line.cancelled }).joinToString(" · ")
    val title = if (earned && line.title.startsWith("Wages ·")) line.title.replaceFirst("Wages ·", "Wages earned ·") else line.title
    ListRow(
        title, modifier, subtitle = detail, last = last, titleLines = 2, onClick = line.onTap(), cancelled = line.cancelled,
        leading = { IconCircle(icon, tone) },
        trailing = {
            // Paid on the spot: the balance did not move, so show what was handed over.
            val onlyCash = line.paid > 0 && line.change == 0L
            val balance = if (person.type == PersonType.Labourer && line.balanceLabel == "Wages due") Fmt.int(line.balanceAfter) else Fmt.rs(line.balanceAfter)
            EndFigure(
                if (onlyCash) "${tr("Paid")} ${money(seen, Fmt.rs(line.paid))}" else money(seen, Fmt.signedRs(line.change)),
                "$label $balance".takeIf { visible && !line.cancelled },
                when {
                    !visible || line.cancelled || onlyCash -> Wy.Muted
                    earned -> Wy.Text
                    line.change >= 0 -> Wy.MoneyIn
                    else -> Wy.MoneyOut
                },
            )
        }
    )
}

private const val RATES_SHOWN = 3

/** What this person's rate was before, newest first. Written by itself whenever the rate changes. */
@Composable
internal fun RateHistory(person: Person) {
    val repo = useRepo()
    val rates = useLive("rates", person.id) { repo.rateHistory(person.id) }.data.orEmpty()
    if (rates.isEmpty()) return
    Overlay(trigger = { tools ->
        SectionHeader("Rate history", action = if (rates.size > RATES_SHOWN) "See all ›" else null, onAction = tools.show)
    }) { tools -> Sheet("Rate history", tools.hide) { RateRows(rates, person.type) } }
    Card { RateRows(rates.take(RATES_SHOWN), person.type) }
}

@Composable
private fun RateRows(rates: List<RateChange>, type: PersonType) = Rows(rates, { it.id }) { r, last ->
    val entry = tr(if (type == PersonType.Buyer) "Truck" else "Stock in").takeIf { r.entryId != null }
    ListRow(
        r.to?.let { "${Fmt.rs(it)} ${tr("per munn")}" } ?: "Rate removed",
        subtitle = listOfNotNull(r.from?.let { "${tr("Before")} ${Fmt.rs(it)}" }, entry, r.by.ifBlank { null }).joinToString(" · "),
        last = last,
        trailing = { Text(Fmt.date(r.date), style = WyType.Muted) },
    )
}
