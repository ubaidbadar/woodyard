package app.woodyard.feature.common

import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
            PrimaryButton("Done", { router.reset(Route.Home) }, Modifier.fillMaxWidth(), size = ButtonSize.Hero)
            route.again?.let { (label, next) -> OutlineButton(label, { router.replace(next) }, Modifier.fillMaxWidth()) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                route.entryId?.let { id ->
                    Box(Modifier.weight(1f)) {
                        Text(
                            "Cancel this entry",
                            Modifier.press { router.push(Route.CancelEntry(id)) }.padding(vertical = 12.dp),
                            style = ts(14, 700, Wy.MoneyOut),
                        )
                    }
                    ShareEntry(id)
                }
            }
        }
    }
}

/** "Share on WhatsApp": the entry in a few words, through the phone's share menu. */
@Composable
private fun ShareEntry(entryId: String) {
    val repo = useRepo()
    val share = useShareText()
    val entry = useLive(entryId) { repo.entry(entryId) }.data
    LinkText("Share on WhatsApp", {
        entry?.let { e ->
            share(listOfNotNull(
                e.title, e.detail.ifBlank { null }, if (e.weightKg != 0.0) Fmt.munn(kotlin.math.abs(e.weightKg)) else null,
                if (e.amount != 0L) Fmt.rs(e.amount) else null, Fmt.date(e.date), "WoodYard",
            ).joinToString("\n"))
        }
    })
}
