package app.woodyard.feature.people

import app.woodyard.platform.showToast
import androidx.compose.ui.platform.LocalContext
import app.woodyard.ui.overlay.MenuItem
import app.woodyard.ui.overlay.MenuGroup
import app.woodyard.ui.overlay.DropDown
import app.woodyard.data.intlPhone
import app.woodyard.ui.theme.Wy
import androidx.compose.runtime.Composable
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
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.SheetHost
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
    val context = LocalContext.current
    fun open(link: String) = try { uri.openUri(link) } catch (_: Exception) { showToast(context, "Could not open this action.") }
    val edit = if (person.type == PersonType.Workshop) Route.WorkshopForm(person.id) else Route.PersonForm(person.id)

    DropDown("More actions", {
        listOf(MenuGroup(null, buildList {
            if (digits.isNotBlank()) {
                add(MenuItem("Call", WyIcons.Phone) { open("tel:$phone") })
                add(MenuItem("WhatsApp", WyIcons.Message) { open("https://wa.me/$intl") })
            }
            if (exportAllowed) add(MenuItem("Share PDF", WyIcons.Share, onClick = ledgerShare.show))
            add(MenuItem("Remind", WyIcons.Bell, onClick = reminder.show))
            if (editAllowed) add(MenuItem("Edit", WyIcons.Edit) { router.push(edit) })
        }))
    }) { open -> IconButton(WyIcons.MoreVertical, "More actions", open, color = Wy.Text) }
    SheetHost(reminder.takeIf { it.state }, portal = true) { AddReminderSheet(it.hide, person.id) }
    SheetHost(ledgerShare.takeIf { it.state }, portal = true) { if (person.type == PersonType.Partner) PartnerShareSheet(person, it.hide) else LedgerShareSheet(person, it.hide) }
}
