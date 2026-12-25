package app.woodyard.feature.common

import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.components.Rows
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.Avatar
import app.woodyard.data.whatsappNumber
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Person
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Entry
import app.woodyard.data.export.PdfLook
import app.woodyard.data.export.PdfLanguage
import app.woodyard.data.export.Exports
import app.woodyard.data.UserError
import app.woodyard.app.tr
import app.woodyard.app.LocalAccess
import app.woodyard.app.AppLanguage
import androidx.compose.runtime.remember
import kotlin.math.abs
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import app.woodyard.util.Fmt
import app.woodyard.platform.useShareText
import app.woodyard.data.useLive
import app.woodyard.app.useRepo
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.LinkText
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.Pill
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.press
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts

/** Big green tick after any save: what was saved, then Done / do another / cancel / share. */
@Composable
fun SavedScreen(route: Route.Saved) {
    val router = LocalRouter.current
    val pdf = rememberPdfSender()
    Column(Modifier.fillMaxSize().background(Wy.Page).statusBarsPadding().navigationBarsPadding()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        ) {
            Box(Modifier.size(96.dp).clip(CircleShape).background(Tones.Success.bg), contentAlignment = Alignment.Center) {
                WyIcon(WyIcons.Check, 52.dp, Wy.MoneyIn, 3f)
            }
            Text("Saved", style = ts(28, 800))
            Text(route.body, Modifier.widthIn(max = 280.dp), style = ts(15, 400, Wy.Muted), textAlign = TextAlign.Center)
            if (route.rows.isNotEmpty()) {
                Card(padding = WySize.PagePadding, spacing = 8.dp) {
                    route.rows.forEach { (k, v) ->
                        Row {
                            Text(k, Modifier.weight(1f), style = WyType.BodyMuted)
                            Text(v, style = WyType.BodyStrong)
                        }
                    }
                }
            }
            Row(
                Modifier.clip(Pill).background(Tones.Success.bg).padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WyIcon(WyIcons.Check, 16.dp, Tones.Success.fg, 3f)
                Text("Saved on this phone", style = ts(13, 600, Tones.Success.fg))
            }
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            pdf.error?.let { Notice(it, kind = NoticeKind.Error) }
            PrimaryButton("Done", router::leave, Modifier.fillMaxWidth(), size = ButtonSize.Hero)
            route.again?.let { (label, next) -> OutlineButton(label, { router.replace(next) }, Modifier.fillMaxWidth()) }
            route.entryId?.let { EntryActions(it, pdf, Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) }
        }
    }
}

/** Under a saved entry: cancel it, or send it to the person it is about. */
@Composable
internal fun EntryActions(entryId: String, pdf: PdfSender, modifier: Modifier = Modifier, mayCancel: Boolean = true) {
    val router = LocalRouter.current
    Row(modifier.fillMaxWidth()) {
        Box(Modifier.weight(1f)) {
            if (mayCancel) Text(
                "Cancel this entry",
                Modifier.press { router.push(Route.CancelEntry(entryId)) }.padding(vertical = 12.dp),
                style = ts(14, 700, Wy.MoneyOut),
            )
        }
        ShareEntry(entryId, pdf)
    }
}

/**
 * Sends what was saved to the person it is about, as a PDF: straight to their WhatsApp when their number is saved, else
 * through the share menu. With several people (a stock in) it asks who. Without the right to export, the entry goes in a few words.
 */
@Composable
private fun ShareEntry(entryId: String, pdf: PdfSender) {
    val repo = useRepo()
    val access = LocalAccess.current
    val entry = useLive(entryId) { repo.entry(entryId) }.data
    val people = useLive { repo.people() }.data
    val about = remember(entry, people, access) {
        if (!access.can(Permission.Export)) emptyList()
        else people.orEmpty().filter { it.id in entry?.personIds.orEmpty() && access.can(it.balancePermission) }.sortedBy { it.type != PersonType.Workshop }
    }
    val send = { p: Person ->
        pdf.send(PdfLook.Phone, { "${p.name}-receipt" }, p.whatsappNumber) { business ->
            // The line is written together with the entry; offline too it is there at once.
            val lines = withTimeoutOrNull(LINE_WAIT) { repo.ledger(p.id).map { l -> l.filter { it.entryId == entryId } }.first { it.isNotEmpty() } }
                ?: throw UserError("Could not prepare PDF.")
            Exports.receipt(business.name, p, lines, if (AppLanguage.urdu) PdfLanguage.Urdu else PdfLanguage.English)
        }
    }
    val label = if (pdf.busy) "Preparing PDF…" else "Send PDF on WhatsApp"
    when {
        entry == null || people == null -> Unit
        about.isEmpty() -> ShareWords(entry)
        about.size == 1 -> LinkText(label, { send(about.single()) }, enabled = !pdf.busy)
        else -> Overlay(trigger = { LinkText(label, it.show, enabled = !pdf.busy) }) { tools ->
            Sheet("Send PDF to", tools.hide) {
                Column {
                    Rows(about, { it.id }) { p, last ->
                        ListRow(
                            p.name, subtitle = if (p.whatsappNumber == null) tr("No phone number") else p.phone, last = last, padding = WySize.SheetRow,
                            onClick = { tools.hide(); send(p) },
                            leading = { Avatar(Fmt.initials(p.name), p.type.tone, 40.dp) },
                            trailing = { WyIcon(if (p.whatsappNumber == null) WyIcons.Share else WyIcons.Message, 20.dp, Wy.Primary700) },
                        )
                    }
                }
            }
        }
    }
}

/** How long to look for the new line in a ledger before saying it did not work. */
private const val LINE_WAIT = 5_000L

/** The entry in a few words, through the phone's share menu. */
@Composable
private fun ShareWords(e: Entry) {
    val share = useShareText()
    LinkText("Share on WhatsApp", {
        share(listOfNotNull(
            e.title, e.detail.ifBlank { null }, if (e.weightKg != 0.0) Fmt.munn(abs(e.weightKg)) else null,
            if (e.amount != 0L) Fmt.rs(e.amount) else null, Fmt.date(e.date), "WoodYard",
        ).joinToString("\n"))
    })
}
