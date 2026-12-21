package app.woodyard.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.app.useRepo
import app.woodyard.data.model.Change
import app.woodyard.data.model.ChangeKind
import app.woodyard.data.useLive
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.InfoBox
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.BannerCard
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.Pill
import app.woodyard.ui.components.Tag
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.card
import app.woodyard.ui.components.press
import app.woodyard.ui.components.rounded
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormErrorNotice
import app.woodyard.app.useAuth
import app.woodyard.data.UserError
import app.woodyard.data.export.Exports
import app.woodyard.platform.renderBusinessPdf
import app.woodyard.platform.useShareFile
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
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
    Screen(top = { TopBar("Backup and sync") }, contentPadding = PaddingValues(16.dp), spacing = 16.dp) {
        BackupBanner()
        BackUpNowButton()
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
            DownloadPdfRow()
        }
    }
}

@Composable
private fun BackupBanner() {
    val repo = useRepo()
    val info = useLive { repo.backupInfo() }.data
    BannerCard(spacing = 12.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).background(Color.White.copy(alpha = 0.2f), CircleShape), contentAlignment = Alignment.Center) {
                WyIcon(WyIcons.Cloud, 26.dp, Color.White)
            }
            Column {
                val waiting = (info?.waiting ?: 0) > 0
                Text(if (waiting) "Some entries are waiting" else "Everything is saved online", style = ts(18, 800, Color.White))
                Text("Last backup ${info?.lastBackup ?: "…"}", style = WyType.BannerLabel)
            }
        }
        Row {
            BannerNumber("Entries", info?.entries, Modifier.weight(1f))
            BannerNumber("Photos", info?.photos, Modifier.weight(1f))
            BannerNumber("Waiting", info?.waiting, Modifier.weight(1f))
        }
    }
}

@Composable
private fun BannerNumber(label: String, value: Int?, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = WyType.BannerLabel)
        Text(value?.let { Fmt.int(it.toLong()) } ?: "…", style = WyType.BannerValue)
    }
}

/** White pill button; its own Form gives it the loading state. */
@Composable
private fun BackUpNowButton() {
    val repo = useRepo()
    Form(onSubmit = { repo.retrySync() }) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).card(Pill).press(!loading, submit),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WyIcon(WyIcons.Cloud, 20.dp, Wy.Primary700)
            Text(if (loading) "Backing up…" else "Back up now", style = ts(15, 700, Wy.Primary700))
        }
    }
}

@Composable
private fun DataRow(
    icon: app.woodyard.ui.icons.WyIconPath, title: String, subtitle: String, last: Boolean = false, onClick: (() -> Unit)? = null,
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
                business?.kgPerMunn ?: 40.0,
            )
        }
        share("${fileName(business?.name)}-${LocalDate.now()}.xlsx", Exports.XLSX, bytes)
    }) {
        Column {
            DataRow(WyIcons.FileDown, "Download Excel", if (loading) "Making the file…" else "All entries, people and stock", onClick = submit)
            FormErrorNotice()
        }
    }
}

private enum class Period(val label: String) { ThisMonth("This month"), LastMonth("Last month"), ThreeMonths("3 months") }

/** Sheet: choose dates and warehouses, then a PDF opens in the share menu. */
@Composable
private fun DownloadPdfRow() {
    val repo = useRepo()
    val auth = useAuth()
    val share = useShareFile()
    val warehouses = useLive { repo.warehouses() }.data.orEmpty()
    Overlay(trigger = { DataRow(WyIcons.FileDown, "Download PDF reports", "Choose dates and warehouses", last = true, onClick = it.show) }) { tools ->
        Sheet("PDF report", tools.hide) {
            Form(
                defaultValues = mapOf("period" to Period.ThisMonth, "warehouses" to emptySet<String>()),
                onSubmit = {
                    val month = YearMonth.now()
                    val (from, to) = when (data.get<Period>("period")) {
                        Period.ThisMonth -> month.atDay(1) to LocalDate.now()
                        Period.LastMonth -> month.minusMonths(1).let { it.atDay(1) to it.atEndOfMonth() }
                        Period.ThreeMonths -> month.minusMonths(2).atDay(1) to LocalDate.now()
                    }
                    val business = auth.business.value ?: throw UserError("Choose a business first.")
                    val name = business.name
                    val report = withContext(Dispatchers.Default) {
                        Exports.report(name, from, to, repo.entriesBetween(from, to), warehouses, data.get("warehouses"))
                    }
                    val bytes = renderBusinessPdf(auth, business, report)
                    share("${fileName(name)}-$from-to-$to.pdf", Exports.PDF, bytes)
                    tools.hide()
                },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val period = register<Period>("period")
                    SegmentedTabs(Period.entries.map { it to it.label }, period.value, period.onChange)
                    val chosen = register<Set<String>>("warehouses")
                    Text("Warehouses", style = WyType.Body)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("All", chosen.value.isEmpty(), { chosen.value = emptySet() })
                        warehouses.forEach { w ->
                            Chip(w.name, w.id in chosen.value, { chosen.value = if (w.id in chosen.value) chosen.value - w.id else chosen.value + w.id })
                        }
                    }
                    FormErrorNotice()
                    PrimaryButton("Make PDF", submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = loading)
                }
            }
        }
    }
}

private fun fileName(business: String?) = (business ?: "WoodYard").replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').ifBlank { "WoodYard" }

// ---------- Change history ----------

/** Every edit and cancel, newest first. Nothing is really deleted. */
@Composable
fun ChangeLogScreen() {
    val repo = useRepo()
    var kind by rememberSaveable { mutableStateOf<ChangeKind?>(null) }
    Screen(top = { TopBar("Change history") }, contentPadding = PaddingValues(16.dp), spacing = 16.dp) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("All", kind == null, { kind = null })
            ChangeKind.entries.forEach { k -> Chip(k.label, kind == k, { kind = k }) }
        }
        QueryView(useLive { repo.changes() }) { all ->
            val list = all.filter { kind == null || it.kind == kind }
            if (list.isEmpty()) EmptyState(WyIcons.History, "Nothing here", "Edits and cancelled entries show here.")
            else Card { list.forEachIndexed { i, c -> ChangeItem(c, i == list.lastIndex) } }
        }
        InfoBox(WyIcons.History, "Nothing is ever really deleted. Cancelled entries stay here with a reason, and balances update automatically.")
    }
}

private val ChangeKind.tone get() = when (this) {
    ChangeKind.Edited -> Tones.Warn
    ChangeKind.Cancelled -> Tones.Off
    ChangeKind.Deleted -> Tones.Danger
}

@Composable
private fun ChangeItem(c: Change, last: Boolean) {
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(c.what, Modifier.weight(1f), style = WyType.Body)
                Tag(c.kind.label, c.kind.tone, size = 13)
            }
            Text("${c.who} · ${c.time}", style = WyType.Muted)
            if (c.from != null && c.to != null) Row(
                Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    c.from, Modifier.background(Tones.Danger.bg, rounded(8)).padding(horizontal = 8.dp, vertical = 2.dp),
                    style = ts(13, 400, Tones.Danger.fg).copy(textDecoration = TextDecoration.LineThrough),
                )
                WyIcon(WyIcons.ChevronRight, 14.dp, Wy.Icon)
                Text(c.to, Modifier.background(Tones.Success.bg, rounded(8)).padding(horizontal = 8.dp, vertical = 2.dp), style = ts(13, 600, Tones.Success.fg))
            }
            if (c.reason != null) Text("Reason: ${c.reason}", Modifier.padding(top = 4.dp), style = WyType.Muted)
        }
        if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(Wy.LineSoft))
    }
}
