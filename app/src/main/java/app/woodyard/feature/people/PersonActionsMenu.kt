package app.woodyard.feature.people

import app.woodyard.ui.theme.WySize
import androidx.compose.foundation.layout.Column
import app.woodyard.data.intlPhone
import app.woodyard.ui.theme.Wy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import app.woodyard.app.can
import app.woodyard.app.useRepo
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.feature.records.AddReminderSheet
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.MenuRow
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.SheetHost
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.overlay.useShow

/** The same contact and ledger actions on every person's detail screen. */
@Composable
fun PersonActionsMenu(person: Person) {
    val router = LocalRouter.current
    val uri = LocalUriHandler.current
    val repo = useRepo()
    val reminder = useShow()
    val ledgerShare = useShow()
    val phone = person.phone.filter { it.isDigit() || it == '+' }
    val digits = phone.filter(Char::isDigit)
    val intl = person.intlPhone ?: digits
    val moneyPermission = if (person.type == PersonType.Buyer) Permission.SeeBuyerBalances else Permission.SeeAdvance
    val exportAllowed = can(Permission.Export) && can(moneyPermission)
    val editAllowed = can(Permission.EditPeople)
    var error by remember(person.id) { mutableStateOf<String?>(null) }

    Overlay(trigger = { tools ->
        IconButton(WyIcons.MoreVertical, "More actions", { error = null; tools.show() }, color = Wy.Text)
    }) { tools ->
        data class Item(val title: String, val icon: WyIconPath, val detail: String? = null, val action: (() -> Unit)?)
        fun open(link: String) {
            try {
                uri.openUri(link)
                tools.hide()
            } catch (e: Exception) {
                error = e.message ?: "Could not open this action."
            }
        }
        val items = buildList {
            add(Item("Call", WyIcons.Phone, "No phone number".takeIf { digits.isBlank() }, if (digits.isBlank()) null else { { open("tel:$phone") } }))
            add(Item("WhatsApp", WyIcons.Message, "No phone number".takeIf { digits.isBlank() }, if (digits.isBlank()) null else { { open("https://wa.me/$intl") } }))
            if (exportAllowed) add(Item("Share PDF", WyIcons.Share, action = { tools.hide(); ledgerShare.show() }))
            add(Item("Remind", WyIcons.Bell, action = { tools.hide(); reminder.show() }))
            if (editAllowed) add(Item("Edit", WyIcons.Edit, action = {
                tools.hide()
                router.push(if (person.type == PersonType.Workshop) Route.WorkshopForm(person.id) else Route.PersonForm(person.id))
            }))
        }
        Sheet(person.name, tools.hide) {
            Column { items.forEachIndexed { i, item ->
                MenuRow(item.icon, item.title, subtitle = item.detail, onClick = item.action, last = i == items.lastIndex, trailing = null, padding = WySize.SheetRow)
            } }
            error?.let { Notice(it, kind = NoticeKind.Error) }
        }
    }
    SheetHost(reminder.takeIf { it.state }, portal = true) { AddReminderSheet(it.hide, person.id) }
    SheetHost(ledgerShare.takeIf { it.state }, portal = true) { LedgerShareSheet(person, it.hide) }
}
