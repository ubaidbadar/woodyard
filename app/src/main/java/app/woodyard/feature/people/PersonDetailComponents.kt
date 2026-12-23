package app.woodyard.feature.people

import app.woodyard.ui.theme.WySize
import app.woodyard.ui.components.TopBar
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.tr
import app.woodyard.data.model.LedgerLine
import app.woodyard.data.model.Permission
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
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt

/** Header of a person's page: back, photo, name and where they are, then the ⋮ actions. */
@Composable
fun PersonTopBar(person: Person?, showType: Boolean = true) {
    if (person == null) return TopBar("")
    TopBar(
        person.name,
        subtitle = listOf(if (showType) person.types.joinToString(", ") { tr(it.label) } else "", person.city, person.phone)
            .filter { it.isNotBlank() }.joinToString(" · "),
        leading = {
            val photo = person.photo
            if (photo != null) PhotoThumb(photo, Modifier.size(WySize.HeaderPhoto), CircleShape)
            else Avatar(Fmt.initials(person.name), person.type.tone, WySize.HeaderPhoto, 15)
        },
    ) { PersonActionsMenu(person) }
}

internal fun LedgerLine.isWagesEarned() =
    title.startsWith("Wages earned", ignoreCase = true) || title.startsWith("Wages · stock in", ignoreCase = true)

/** Transaction row shared by workshop recent activity and the labourer's ledger. */
@Composable
fun LedgerActivityRow(line: LedgerLine, person: Person, last: Boolean) {
    val visible = can(Permission.SeeAdvance)
    val stock = line.title.startsWith("Stock in", ignoreCase = true)
    val earned = line.isWagesEarned()
    val advance = line.title.startsWith("Advance given", ignoreCase = true)
    val icon = if (stock || earned) WyIcons.StockIn else WyIcons.Cash
    val tone = when {
        line.cancelled -> Tones.Off
        stock || earned -> Tones.Green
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
    val detail = listOfNotNull(Fmt.dayMonth(line.date), line.detail.takeIf { it.isNotBlank() }, line.partPaid?.let { money(Permission.SeeAdvance, it) },
        tr("Cancelled").takeIf { line.cancelled }).joinToString(" · ")
    val title = if (earned && line.title.startsWith("Wages ·")) line.title.replaceFirst("Wages ·", "Wages earned ·") else line.title
    ListRow(
        title, subtitle = detail, last = last, titleLines = 2,
        titleStyle = WyType.Body.let { if (line.cancelled) it.copy(textDecoration = TextDecoration.LineThrough) else it },
        leading = { IconCircle(icon, tone, 40.dp, 18.dp) },
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                // Paid on the spot: the balance did not move, so show what was handed over.
                val onlyCash = line.paid > 0 && line.change == 0L
                Text(if (onlyCash) "${tr("Paid")} ${money(Permission.SeeAdvance, Fmt.rs(line.paid))}" else money(Permission.SeeAdvance, Fmt.signedRs(line.change)),
                    style = ts(14, 700, when {
                        !visible || line.cancelled || onlyCash -> Wy.Muted
                        earned -> Wy.Text
                        line.change >= 0 -> Wy.MoneyIn
                        else -> Wy.MoneyOut
                    }))
                if (visible && !line.cancelled) {
                    val balance = if (person.type == PersonType.Labourer && line.balanceLabel == "Wages due") Fmt.int(line.balanceAfter) else Fmt.rs(line.balanceAfter)
                    Text("$label $balance", style = WyType.Muted, textAlign = TextAlign.End)
                }
            }
        }
    )
}
