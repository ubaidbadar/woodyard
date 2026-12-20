package app.woodyard.ui.components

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
fun BottomNav(current: MainTab, modifier: Modifier = Modifier, labels: (MainTab) -> String = { it.label }) {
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
                NavItem(tab.icon, labels(tab), tab == current) {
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
    Row(
        Modifier
            .weight(if (active) 1.8f else 1f)
            .fillMaxHeight()
            .clip(Pill)
            .then(if (active) Modifier.background(Wy.Banner) else Modifier)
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
        val color = if (active) Wy.OnBanner else Wy.Nav
        WyIcon(icon, 24.dp, color, if (active) 2.2f else 2f)
        if (active) Text(label, style = ts(15, 700, color), maxLines = 1, softWrap = false,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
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

/** Existing subpages keep their usual frame when opened as part of setup, or the More tab bar
 * when opened from the regular menu. */
@Composable
fun MoreDestinationNav() {
    if (LocalRouter.current.root == Route.More) BottomNav(MainTab.More)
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

/** Frame of a main tab: header, scrolling body (16 px sides, 12 px gaps) and the bottom bar. */
@Composable
fun TabScreen(
    tab: MainTab,
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navLabels: (MainTab) -> String = { it.label },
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
        BottomNav(tab, labels = navLabels)
    }
}
