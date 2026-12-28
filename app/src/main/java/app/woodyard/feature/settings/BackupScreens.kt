package app.woodyard.feature.settings

import app.woodyard.ui.components.ink
import app.woodyard.ui.components.Figure
import androidx.compose.material3.CircularProgressIndicator
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.icons.WyIconPath
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.app.useRepo
import app.woodyard.data.useLive
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormErrorNotice
import app.woodyard.app.useAuth
import app.woodyard.data.export.Exports
import app.woodyard.platform.useShareFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt

// ---------- Backup and sync ----------

/** Firestore keeps everything online and on the phone; this screen shows that and the export options. */
@Composable
fun BackupScreen() {
    Screen(top = { TopBar("Backup and sync") { BackUpNow() } }, spacing = 16.dp) {
        BackupCard()
        Card(padding = PaddingValues(16.dp), spacing = 14.dp) {
            SettingSwitch("Back up automatically", "Every night, when online", { it.autoBackup }) { copy(autoBackup = it) }
            SettingSwitch("Photos on Wi-Fi only", "Saves your mobile data", { it.photosOnWifiOnly }) { copy(photosOnWifiOnly = it) }
        }
        SectionHeader("Works without internet")
        Card(padding = PaddingValues(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                WyIcon(WyIcons.Wifi, 20.dp, Wy.Primary700)
                Text(
                    "In a warehouse with no signal, keep adding entries. They are saved on the phone and sent when internet returns. Waiting entries show a small clock.",
                    style = ts(13, 400, Wy.Label, lineHeight = 1.5.em),
                )
            }
        }
        SectionHeader("Your data")
        Card {
            DataRow(WyIcons.History, "Restore on a new phone", "Sign in and everything comes back")
            DownloadExcelRow()
        }
    }
}

@Composable
private fun BackupCard() {
    val repo = useRepo()
    val info = useLive { repo.backupInfo() }.data
    fun number(value: Int?) = value?.let { Fmt.int(it.toLong()) } ?: "…"
    Card {
        ListRow(
            if ((info?.waiting ?: 0) > 0) "Some entries are waiting" else "Everything is saved online",
            subtitle = "Last backup ${info?.lastBackup ?: "…"}", titleStyle = WyType.Button, titleLines = 2,
            leading = { IconCircle(WyIcons.Cloud, Tones.Green, 48.dp, 26.dp) },
        )
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Figure("Entries", number(info?.entries), Modifier.weight(1f), WyType.Button)
            Figure("Photos", number(info?.photos), Modifier.weight(1f), WyType.Button)
            Figure("Waiting", number(info?.waiting), Modifier.weight(1f), WyType.Button)
        }
    }
}

/** Sends everything that is waiting now. A cloud in the top bar that turns into a spinner; its own Form keeps that state. */
@Composable
private fun BackUpNow() {
    val repo = useRepo()
    Form(onSubmit = { repo.retrySync() }) {
        if (loading) Box(Modifier.ink(12.dp, 12.dp).size(44.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(20.dp), Wy.Primary, 2.5.dp) }
        else IconButton(WyIcons.Cloud, "Back up now", submit, color = Wy.Text)
    }
}

@Composable
private fun DataRow(
    icon: WyIconPath, title: String, subtitle: String, last: Boolean = false, onClick: (() -> Unit)? = null,
) = ListRow(title, subtitle = subtitle, last = last, onClick = onClick, titleStyle = WyType.Body, leading = { IconCircle(icon, Tones.Green, 40.dp) })

/** Makes one Excel file of everything and opens the share menu. Its own Form gives the row a loading state. */
@Composable
private fun DownloadExcelRow() {
    val repo = useRepo()
    val auth = useAuth()
    val share = useShareFile()
    Form(onSubmit = {
        val business = auth.business.value
        val bytes = withContext(Dispatchers.Default) {
            Exports.workbook(
                repo.entriesBetween(LocalDate.of(2000, 1, 1), LocalDate.now()), repo.people().first(), repo.warehouses().first(),
                business?.kgPerMunn ?: Fmt.KG_PER_MUNN,
            )
        }
        share("${fileName(business?.name)}-${LocalDate.now()}.xlsx", Exports.XLSX, bytes, null)
    }) {
        Column {
            DataRow(WyIcons.FileDown, "Download Excel", if (loading) "Making the file…" else "All entries, people and stock", last = true, onClick = submit)
            FormErrorNotice()
        }
    }
}

private fun fileName(business: String?) = (business ?: "WoodYard").replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').ifBlank { "WoodYard" }
