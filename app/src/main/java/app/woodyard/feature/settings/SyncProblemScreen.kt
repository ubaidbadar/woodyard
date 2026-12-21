package app.woodyard.feature.settings

import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.util.Fmt
import app.woodyard.app.useRepo
import app.woodyard.data.model.WaitReason
import app.woodyard.data.model.WaitingEntry
import app.woodyard.data.useLive
import app.woodyard.feature.common.visual
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.platform.useShareText
import app.woodyard.ui.components.ActionBar
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.Tag
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.form.Form
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts

/** Entries saved on the phone that have not reached the server, why, and what to do. */
@Composable
fun SyncProblemScreen() {
    val repo = useRepo()
    val waiting = useLive { repo.waiting() }
    Screen(top = { TopBar("Sending entries") }, bottom = { SyncActions(waiting.data.orEmpty()) }) {
        QueryView(waiting) { list ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (list.isEmpty()) Notice("Everything is sent.", "All your entries are saved online.", NoticeKind.Success)
                else {
                    Notice(
                        "${list.size} ${if (list.size == 1) "entry is" else "entries are"} not sent yet.",
                        "They are safe on this phone. Nothing is lost. They will send when the problem is fixed.",
                        NoticeKind.Offline,
                    )
                    SectionHeader("Waiting entries", note = "Last sent 8:10 PM")
                    Card { list.forEachIndexed { i, w -> WaitingRow(w, i == list.lastIndex) } }
                }
                Card(padding = WySize.PagePadding, spacing = 6.dp) {
                    Text("What you can do", style = WyType.Section)
                    Text(
                        "1. Turn on Wi-Fi or mobile data.\n2. Keep the app open for a minute.\n3. If it says \"Log in again\", log in with your password. Your entries stay.",
                        style = ts(14, 400, Wy.Label, lineHeight = 1.5.em),
                    )
                }
            }
        }
    }
}

private fun WaitingEntry.reasonTag() = when (reason) {
    WaitReason.NoInternet -> "No internet" to Tones.Warn
    WaitReason.Retrying -> "Trying again in $retryInMinutes min" to Tones.Green.copy(fg = Wy.Primary900)
    WaitReason.LoginAgain -> "Log in again to send" to Tones.Danger
}

@Composable
private fun WaitingRow(w: WaitingEntry, last: Boolean) {
    val router = LocalRouter.current
    val (icon, _) = w.kind.visual()
    val (text, tone) = w.reasonTag()
    ListRow(
        w.title, last = last, titleStyle = WyType.Body,
        // "Log in again" rows open Login; the entry stays on the phone meanwhile.
        onClick = if (w.reason == WaitReason.LoginAgain) ({ router.push(Route.Login) }) else null,
        leading = { IconCircle(icon, Tones.Green, 40.dp) },
        subtitleContent = {
            Text(w.detail, style = WyType.Muted)
            Tag(text, tone, Modifier.padding(top = 6.dp))
        },
    )
}

/** Try again (its own Form for the loading state) and share details. */
@Composable
private fun SyncActions(list: List<WaitingEntry>) {
    val repo = useRepo()
    val share = useShareText()
    ActionBar {
        Form(onSubmit = { repo.retrySync() }) {
            PrimaryButton("Try again now", submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = loading)
        }
        OutlineButton(
            "Share details with support",
            { share("WoodYard: ${Fmt.count(list.size, "entry", "entries")} waiting\n" + list.joinToString("\n") { "- ${it.title} (${it.detail}): ${it.reasonTag().first}" }) },
            Modifier.fillMaxWidth(),
        )
    }
}
