package app.woodyard.feature.home

import app.woodyard.data.model.Permission
import app.woodyard.app.can
import app.woodyard.data.model.Role
import app.woodyard.data.useLive
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.runtime.collectAsState
import app.woodyard.app.useAuth
import androidx.compose.ui.unit.dp
import app.woodyard.feature.auth.BusinessAvatar
import app.woodyard.feature.auth.LogoutAction
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.theme.Wy
import androidx.compose.runtime.Composable
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.MenuRow
import app.woodyard.ui.components.TabHeader
import app.woodyard.ui.components.TabScreen
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones

/** The extra main destinations share the same menu rows as Settings. */
@Composable
fun MoreScreen() {
    val router = LocalRouter.current
    TabScreen(header = { TabHeader("More") }) {
        BusinessLink()
        Card {
            MenuRow(WyIcons.Factory, "Workshops", onClick = { router.push(Route.Workshops) }, tone = Tones.Plain)
            MenuRow(WyIcons.People, "People", onClick = { router.push(Route.People) }, tone = Tones.Plain)
            MenuRow(WyIcons.Warehouse, "Warehouses", onClick = { router.push(Route.Warehouses) }, tone = Tones.Plain)
            if (can(Permission.SeeProfit) || can(Permission.SeeMoneyTotals)) MenuRow(WyIcons.Chart, "Reports", onClick = { router.push(Route.Reports) }, tone = Tones.Plain)
            // Everyone else finds it in Reports.
            else MenuRow(WyIcons.Slip, "Day book", onClick = { router.push(Route.DayBook) }, tone = Tones.Plain)
            MenuRow(WyIcons.Settings, "Settings", onClick = { router.push(Route.Settings) }, last = true, tone = Tones.Plain)
        }
        LogoutAction(Modifier.fillMaxWidth())
    }
}

@Composable
private fun BusinessLink() {
    val router = LocalRouter.current
    val auth = useAuth()
    val current = auth.business.collectAsState().value ?: return
    val uid = auth.session.collectAsState().value?.userId
    // Switching only makes sense for someone who is also staff in another business.
    val several = (useLive(uid) { auth.businesses() }.data?.size ?: 0) > 1
    // Someone with several businesses switches here; an owner with one edits it here (also in Settings).
    val open: (() -> Unit)? = when {
        several -> ({ router.push(Route.ChooseBusiness) })
        current.role == Role.Owner -> ({ router.push(Route.BusinessDetails) })
        else -> null
    }
    Card {
        ListRow(
            current.name,
            subtitle = if (several) "Switch business" else current.detail.ifBlank { current.role.label },
            last = true,
            onClick = open,
            leading = { BusinessAvatar(current, 38.dp) },
            trailing = if (open != null) ({ WyIcon(WyIcons.ChevronRight, 18.dp, Wy.Icon) }) else null,
        )
    }
}
