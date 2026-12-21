package app.woodyard.feature.people

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import app.woodyard.app.can
import app.woodyard.app.useAuth
import app.woodyard.app.useRepo
import app.woodyard.data.export.Exports
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.feature.records.AddReminderSheet
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.platform.renderPdf
import app.woodyard.platform.useShareFile
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.MenuRow
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.Pill
import app.woodyard.ui.components.card
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.SheetHost
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.overlay.useShow
import app.woodyard.util.Fmt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The same contact and ledger actions on every person's detail screen. */
@Composable
fun PersonActionsMenu(person: Person) {
    val router = LocalRouter.current
    val uri = LocalUriHandler.current
    val repo = useRepo()
    val auth = useAuth()
    val share = useShareFile()
    val scope = rememberCoroutineScope()
    val reminder = useShow()
    val phone = person.phone.filter { it.isDigit() || it == '+' }
    val digits = phone.filter(Char::isDigit)
    val intl = if (digits.startsWith("0")) "92" + digits.drop(1) else digits
    val moneyPermission = if (person.type == PersonType.Buyer) Permission.SeeBuyerBalances else Permission.SeeAdvance
    val exportAllowed = can(Permission.Export) && can(moneyPermission)
    val editAllowed = can(Permission.EditPeople)
    var error by remember(person.id) { mutableStateOf<String?>(null) }
    var sharing by remember(person.id) { mutableStateOf(false) }

    Overlay(trigger = { tools ->
        IconButton(WyIcons.MoreVertical, "More actions", { error = null; tools.show() }, modifier = Modifier.card(Pill))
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
            if (exportAllowed) add(Item(if (sharing) "Preparing PDF…" else "Share PDF", WyIcons.Share, action = if (sharing) null else {
                {
                    sharing = true
                    error = null
                    scope.launch {
                        try {
                            val lines = repo.ledger(person.id).first()
                            val business = auth.business.value?.name ?: "WoodYard"
                            val bytes = withContext(Dispatchers.Default) { renderPdf(Exports.ledger(business, person, person.balanceWords(), lines)) }
                            share("${person.name.replace(Regex("[^A-Za-z0-9]+"), "-")}-ledger.pdf", Exports.PDF, bytes)
                            tools.hide()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.message ?: "Could not prepare PDF."
                        } finally {
                            sharing = false
                        }
                    }
                }
            }))
            add(Item("Remind", WyIcons.Bell, action = { tools.hide(); reminder.show() }))
            if (editAllowed) add(Item("Edit", WyIcons.Edit, action = {
                tools.hide()
                router.push(if (person.type == PersonType.Workshop) Route.WorkshopForm(person.id) else Route.PersonForm(person.id))
            }))
        }
        Sheet(person.name, tools.hide) {
            Card { items.forEachIndexed { i, item ->
                MenuRow(item.icon, item.title, subtitle = item.detail, onClick = item.action, last = i == items.lastIndex, trailing = null)
            } }
            error?.let { Notice(it, kind = NoticeKind.Error) }
        }
    }
    SheetHost(reminder.takeIf { it.state }, portal = true) { AddReminderSheet(it.hide, person.id) }
}

internal fun Person.balanceWords(): String = when {
    balance == 0L -> "all settled"
    type == PersonType.Buyer || type == PersonType.Workshop -> if (balance > 0) "owes ${Fmt.rs(balance)}" else "we owe ${Fmt.rs(balance)}"
    else -> if (balance > 0) "we owe ${Fmt.rs(balance)}" else "owes ${Fmt.rs(balance)}"
}
