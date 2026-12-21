package app.woodyard.feature.home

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
import app.woodyard.app.can
import app.woodyard.data.model.Permission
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
            MenuRow(WyIcons.Warehouse, "Warehouses", onClick = { router.push(Route.Warehouses) }, tone = Tones.Plain)
            MenuRow(WyIcons.Factory, "Workshops", onClick = { router.push(Route.Workshops) }, tone = Tones.Plain)
            MenuRow(WyIcons.People, "People", onClick = { router.push(Route.People) }, tone = Tones.Plain)
            if (can(Permission.SeeProfit) || can(Permission.SeeMoneyTotals)) {
                MenuRow(WyIcons.Chart, "Reports", onClick = { router.push(Route.Reports) }, tone = Tones.Plain)
            }
            MenuRow(WyIcons.Settings, "Settings", onClick = { router.push(Route.Settings) }, last = true, tone = Tones.Plain)
        }
        LogoutAction(Modifier.fillMaxWidth())
    }
}

@Composable
private fun BusinessLink() {
    val router = LocalRouter.current
    val current = useAuth().business.collectAsState().value ?: return
    Card {
        ListRow(
            current.name,
            subtitle = "Switch business",
            last = true,
            onClick = { router.push(Route.ChooseBusiness) },
            leading = { BusinessAvatar(current, 38.dp) },
            trailing = { WyIcon(WyIcons.ChevronRight, 18.dp, Wy.Icon) },
        )
    }
}
