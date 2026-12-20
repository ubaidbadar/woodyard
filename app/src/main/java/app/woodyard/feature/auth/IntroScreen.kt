package app.woodyard.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.ActionBar
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.boxShadow
import app.woodyard.ui.components.rounded
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.icons.WyLogo
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts

/** First screen: what the app does, then Create account or Log in. */
@Composable
fun IntroScreen() {
    val router = LocalRouter.current
    Screen(
        contentPadding = PaddingValues(0.dp),
        spacing = 0.dp,
        bottom = {
            ActionBar {
                PrimaryButton("Create account", { router.push(Route.CreateAccount) }, Modifier.fillMaxWidth(), ButtonSize.Hero)
                OutlineButton("I already have an account", { router.push(Route.Login) }, Modifier.fillMaxWidth())
            }
        },
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp), horizontalArrangement = Arrangement.End) { LanguageTabs(Modifier) }
        IntroBanner()
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Feature(WyIcons.Warehouse, "Every warehouse, every city", "See stock in munn and kg for each warehouse.")
            Feature(WyIcons.Cash, "Advance and ledger for everyone", "Workshops, labourers, buyers and truck owners.")
            Feature(WyIcons.Cloud, "Works without internet", "Saves on the phone and syncs when you are online. Free to use.")
        }
    }
}

@Composable
private fun IntroBanner() {
    val shape = rounded(28)
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .boxShadow(shape, 12.dp, 28.dp, Color(0x4D3E6E22))
            .clip(shape)
            .background(Wy.Banner)
            .padding(horizontal = 20.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            WyLogo(44.dp, tile = Color.White, rings = Wy.Primary)
            Text("WoodYard", style = ts(22, 800, Color.White))
        }
        Text("Your sawdust business in one clear book", style = ts(30, 800, Color.White, (-0.01).em, 1.12.em))
        Text("Stock, advances, labour, trucks and money. Same numbers on every phone.", style = ts(15, 400, Wy.Primary50, lineHeight = 1.45.em))
        Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniCard("Stock in warehouses", "2,450 munn", progress = 0.62f)
            MiniCard("Advance given", "Rs 324,500", Modifier.padding(start = 60.dp))
        }
    }
}

@Composable
private fun MiniCard(label: String, value: String, modifier: Modifier = Modifier, progress: Float? = null) {
    val shape = rounded(18)
    Column(
        modifier
            .width(200.dp)
            .boxShadow(shape, 8.dp, 20.dp, Color(0x2E101828))
            .clip(shape)
            .background(Color.White)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(label, style = ts(12, 600, Wy.Muted))
        Text(value, style = ts(22, 800))
        if (progress != null) {
            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).clip(rounded(3)).background(Wy.BarBorder)) {
                Box(Modifier.fillMaxWidth(progress).height(6.dp).clip(rounded(3)).background(Wy.Primary))
            }
        }
    }
}

@Composable
private fun Feature(icon: WyIconPath, title: String, body: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(rounded(14)).background(Wy.Primary100), contentAlignment = Alignment.Center) {
            WyIcon(icon, 24.dp, Wy.Primary700)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = ts(16, 700))
            Text(body, style = ts(14, 400, Wy.Muted, lineHeight = 1.4.em))
        }
    }
}
