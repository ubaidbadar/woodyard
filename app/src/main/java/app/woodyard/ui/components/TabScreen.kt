package app.woodyard.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.woodyard.app.tr
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts

/** Main navigation. Warehouses, workshops and other destinations are grouped under More. */
enum class MainTab(val label: String, val icon: WyIconPath, val route: Route) {
    Home("Home", WyIcons.Home, Route.Home),
    Entries("Entries", WyIcons.Slip, Route.DayBook),
    More("More", WyIcons.Menu, Route.More),
}

/** Shared floating capsule: selected item has icon and text, others are icons with accessible labels. */
@Composable
fun BottomNav(current: MainTab, modifier: Modifier = Modifier) {
    val router = LocalRouter.current
    Row(
        modifier
            .fillMaxWidth()
            .background(Wy.Page)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).height(64.dp).softShadow(Pill).clip(Pill).background(Wy.Card).padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MainTab.entries.forEach { tab ->
                NavItem(tab.icon, tab.label, tab == current) {
                    // A tap on More while looking at one of its children returns to the menu.
                    if (router.current != tab.route) router.reset(tab.route)
                }
            }
        }
        PlusButton { router.push(Route.NewEntry) }
    }
}

@Composable
private fun RowScope.NavItem(icon: WyIconPath, label: String, active: Boolean, onClick: () -> Unit) {
    val weight by animateFloatAsState(if (active) 1.8f else 1f, tween(220), label = "tab width")
    val selectionAlpha by animateFloatAsState(if (active) 1f else 0f, tween(220), label = "tab background")
    val banner = Wy.Banner
    val color by animateColorAsState(if (active) Wy.OnBanner else Wy.Nav, tween(180), label = "tab icon")
    Row(
        Modifier
            .weight(weight)
            .fillMaxHeight()
            .clip(Pill)
            .drawBehind { drawRect(brush = banner, alpha = selectionAlpha) }
            .press(onClick = onClick)
            .semantics {
                selected = active
                role = androidx.compose.ui.semantics.Role.Tab
                contentDescription = tr(label)
            }
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WyIcon(icon, 24.dp, color, 2f)
        AnimatedVisibility(
            visible = active,
            enter = expandHorizontally(tween(220), expandFrom = Alignment.Start) + fadeIn(tween(180)),
            exit = shrinkHorizontally(tween(220), shrinkTowards = Alignment.Start) + fadeOut(tween(140)),
        ) {
            Text(label, style = ts(15, 700, color), maxLines = 1, softWrap = false,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

/** Separate circular add action, aligned to the navigation capsule. */
@Composable
private fun PlusButton(onClick: () -> Unit) {
    Box(
        Modifier
            .size(64.dp)
            .softShadow(CircleShape)
            .clip(CircleShape)
            .background(Wy.Primary)
            .press(onClick = onClick)
            .semantics { contentDescription = "New entry"; role = androidx.compose.ui.semantics.Role.Button },
        contentAlignment = Alignment.Center,
    ) { WyIcon(WyIcons.Plus, 30.dp, Color.White, 2.8f) }
}

/** The root app owns the one persistent bar; forms and onboarding never render one. */
fun mainTabForRoute(screen: Route, root: Route, homeReady: Boolean): MainTab? = when (screen) {
    Route.Home -> MainTab.Home.takeIf { homeReady }
    Route.DayBook -> MainTab.Entries
    Route.More, Route.Warehouses, Route.Workshops, is Route.WarehouseDetail, is Route.WorkshopDetail -> MainTab.More
    Route.People, Route.Reports, Route.Settings -> MainTab.More.takeIf { root == Route.More }
    else -> null
}

/** Header of a main tab: 22 px title (or the logo on Home) and icon buttons on the right. */
@Composable
fun TabHeader(title: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().height(60.dp).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = WyType.TabTitle)
        actions()
    }
}

/** Frame of a main tab: header and scrolling body. Navigation lives outside route transitions. */
@Composable
fun TabScreen(
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize().background(Wy.Page).statusBarsPadding()) {
        header()
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}
