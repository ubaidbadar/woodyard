package app.woodyard.feature.records

import app.woodyard.ui.components.SheetButton
import androidx.compose.foundation.layout.size
import app.woodyard.feature.common.PhotosField
import app.woodyard.feature.common.PhotoTile
import app.woodyard.ui.components.ChipFlow
import app.woodyard.ui.components.LabelRow
import app.woodyard.ui.components.CardGroup
import app.woodyard.ui.components.Rows
import app.woodyard.ui.components.LazyPage
import androidx.compose.foundation.lazy.items
import app.woodyard.data.withSearch
import app.woodyard.app.useSearches
import app.woodyard.app.useAuth
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import app.woodyard.ui.components.ScrollRow
import app.woodyard.app.LocalAccess
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.SkeletonTiles
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import app.woodyard.feature.common.matchingPeople
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.woodyard.app.useRepo
import app.woodyard.data.model.ReminderKind
import app.woodyard.data.model.Slip
import app.woodyard.data.model.SlipKind
import app.woodyard.data.useLive
import app.woodyard.data.matching
import app.woodyard.feature.common.asChoices
import app.woodyard.feature.people.PersonRow
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.feature.common.AddPhoto
import app.woodyard.feature.common.PhotoThumb
import app.woodyard.feature.common.PhotoViewer
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.CheckBox
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.DateField
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.InfoBox
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SearchBar
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.SelectField
import app.woodyard.ui.components.TabHeader
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.press
import app.woodyard.ui.components.rounded
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.LocalDate
import kotlinx.coroutines.launch
import java.time.temporal.ChronoUnit

// ---------- Slips and photos ----------

private val slipFilters = listOf(
    null to "All", SlipKind.StockIn to "Stock in", SlipKind.Weighbridge to "Weighbridge slip",
    SlipKind.Receipt to "Receipts", SlipKind.Person to "People",
)

/** Every slip and photo, searchable by person, truck or date. */
@Composable
fun SlipsScreen() {
    val repo = useRepo()
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf<SlipKind?>(null) }
    val add: (String) -> Unit = { id ->
        val k = kind?.takeIf { it != SlipKind.Person && it != SlipKind.Cnic } ?: SlipKind.Receipt
        scope.launch { repo.addSlip(id, k, text.ifBlank { "Photo" }) }
    }
    Screen(
        top = {
            TopBar("Slips and photos") {
                AddPhoto(add) { open -> IconButton(WyIcons.Camera, "Take photo", open, iconSize = 20.dp) }
            }
        },
        contentPadding = PaddingValues(0.dp),
        scroll = false,
    ) {
        val slips = useLive { repo.slips() }
        val tiles = remember(slips.data, kind, text) {
            slips.data.orEmpty().filter {
                (kind == null || it.kind == kind || (kind == SlipKind.Person && it.kind == SlipKind.Cnic)) &&
                    (text.isBlank() || it.title.contains(text, true) || (it.date?.let(Fmt::dayMonth)?.contains(text, true) == true))
            }.chunked(3)
        }
        // Hundreds of photos: only the ones on screen are loaded.
        LazyPage(PaddingValues(16.dp), 16.dp, header = {
            SearchBar(text, { text = it }, "Person, truck or date", bordered = false)
            ScrollRow {
                slipFilters.forEach { (k, label) -> Chip(label, kind == k, { kind = k }) }
            }
        }) {
            if (tiles.isEmpty()) item(key = "empty") {
                QueryView(slips, loading = { SkeletonTiles(9) }) { EmptyState(WyIcons.Camera, "No photos", "Slips you add to entries show here.") }
            }
            items(tiles, key = { "row/" + it.first().id }, contentType = { "tiles" }) { row ->
                Row(Modifier.padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { SlipTile(it, Modifier.weight(1f)) }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun SlipTile(s: Slip, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PhotoViewer(listOfNotNull(s.uri), s.title) { open ->
            PhotoThumb(s.uri, Modifier.fillMaxWidth().aspectRatio(1f).press(onClick = open), rounded(14), 30.dp)
        }
        Text(s.kind.label, style = ts(13, 600))
        Text(listOfNotNull(s.title, s.date?.let(Fmt::dayMonth)).joinToString(" · "), style = WyType.Muted)
    }
}

// ---------- Search ----------

/** Search people, entries and photos at once. Typing waits a moment before asking the database. */
@Composable
fun SearchScreen() {
    val router = LocalRouter.current
    val store = useSearches()
    val auth = useAuth()
    val userId = auth.session.collectAsState().value?.userId.orEmpty()
    val businessId = auth.business.collectAsState().value?.id.orEmpty()
    var text by rememberSaveable { mutableStateOf("") }
    var recent by remember(store, userId, businessId) { mutableStateOf(store.read(userId, businessId)) }
    /** The last words that found something. */
    var found by remember { mutableStateOf("") }
    fun save(list: List<String>) { recent = list; store.write(userId, businessId, list) }
    fun keep() { if (userId.isNotEmpty() && found.isNotEmpty() && found == text.trim()) save(recent.withSearch(found)) }
    // Kept once typing has stopped for a moment, or at once when a result is opened.
    LaunchedEffect(found) { delay(1500); keep() }
    DisposableEffect(store, userId, businessId) { onDispose { keep() } }
    Screen(
        top = {
            Row(Modifier.height(60.dp).padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(WyIcons.Back, "Back", router::back, color = Wy.Text)
                SearchBar(text, { text = it }, "Name, truck, amount", Modifier.weight(1f), bordered = false)
            }
        },
        contentPadding = PaddingValues(16.dp),
        spacing = 16.dp,
    ) {
        if (text.isBlank()) RecentList(recent, { text = it }, { save(emptyList()) })
        else SearchResults(text.trim()) { found = it }
    }
}

/** This person's own last searches; a hint until there are any. */
@Composable
private fun RecentList(searches: List<String>, onPick: (String) -> Unit, onClear: () -> Unit) {
    if (searches.isEmpty()) {
        Text("Try a name, a truck number or an amount.", style = WyType.Muted)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LabelRow("Recent") {
            Text("Clear", Modifier.press(onClick = onClear).padding(horizontal = 8.dp, vertical = 10.dp), style = ts(13, 600, Wy.Primary700))
        }
        ChipFlow {
            searches.forEach { Chip(it, false, { onPick(it) }) }
        }
    }
}

/** How many entries this page shows; it also has people and photos. */
private const val SHOWN = 30

@Composable
private fun SearchResults(text: String, onFound: (String) -> Unit) {
    val repo = useRepo()
    val access = LocalAccess.current
    val all = useLive { repo.people() }.data.orEmpty()
    val visible = remember(access, all) { access.visible(all) }
    val people = remember(visible, text) { visible.matchingPeople(text) }
    val everyEntry = useLive { repo.allEntries() }
    val entries = remember(everyEntry.data, all, text) { everyEntry.data?.matching(text, all) }
    val photos = useLive { repo.slips() }.data.orEmpty()
    val slips = remember(photos, text) { photos.filter { it.title.contains(text, true) } }
    val any = people.isNotEmpty() || slips.isNotEmpty() || !entries.isNullOrEmpty()
    LaunchedEffect(text, any) { if (any) onFound(text) }
    if (people.isNotEmpty()) CardGroup("People") { Rows(people, { it.type to it.id }) { p, last -> PersonRow(p, last) } }
    if (entries == null && everyEntry.error == null) SkeletonList(3)
    entries?.takeIf { it.isNotEmpty() }?.let { list -> CardGroup("Entries") { Rows(list.take(SHOWN), { it.id }) { e, last -> EntryRow(e, last, showDay = true) } } }
    if ((entries?.size ?: 0) > SHOWN) Text("These are the newest. The Day book search shows all of them.", style = WyType.Muted)
    if (slips.isNotEmpty()) CardGroup("Photos") {
        Rows(slips, { it.id }) { s, last ->
            ListRow(
                "${s.kind.label} · ${s.title}", subtitle = s.date?.let(Fmt::dayMonth), last = last, titleStyle = WyType.Body,
                leading = { IconCircle(WyIcons.Slip, Tones.Off.copy(fg = Wy.Label), 40.dp) },
            )
        }
    }
    if (people.isEmpty() && slips.isEmpty() && entries?.isEmpty() == true) EmptyState(WyIcons.Search, "Nothing found", "Try a name, a truck number or an amount.")
}


// ---------- Reminders ----------

/** Payments to take or give, grouped Today / This week / Later / Done. */
@Composable
fun RemindersScreen() {
    val repo = useRepo()
    val router = LocalRouter.current
    var kind by rememberSaveable { mutableStateOf<ReminderKind?>(null) }
    Screen(
        top = { TabHeader("Reminders") { Overlay(trigger = { IconButton(WyIcons.Plus, "Add reminder", it.show, color = Wy.Text) }) { AddReminderSheet(it.hide) } } },
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
    ) {
        ScrollRow {
            Chip("All", kind == null, { kind = null })
            ReminderKind.entries.forEach { k -> Chip(k.label, kind == k, { kind = k }) }
        }
        QueryView(useLive { repo.reminders() }) { all ->
            val today = LocalDate.now()
            val list = all.filter { kind == null || it.kind == kind }
            val groups = listOf(
                "Today" to list.filter { !it.done && it.date <= today },
                "This week" to list.filter { !it.done && it.date > today && ChronoUnit.DAYS.between(today, it.date) <= 7 },
                "Later" to list.filter { !it.done && ChronoUnit.DAYS.between(today, it.date) > 7 },
                "Done" to list.filter { it.done },
            ).filter { it.second.isNotEmpty() }
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (groups.isEmpty()) EmptyState(WyIcons.Bell, "No reminders", "Add one for a payment you have to take or give.")
                groups.forEach { (title, items) ->
                    SectionHeader(title)
                    Card {
                        Rows(items, { it.id }) { r, last ->
                            ListRow(
                                r.title,
                                subtitle = if (r.date > today) "${r.detail} · ${Fmt.weekday(r.date).take(3)} ${Fmt.shortDate(r.date)}" else r.detail,
                                last = last,
                                titleStyle = if (r.done) ts(14, 600, Wy.Icon).copy(textDecoration = TextDecoration.LineThrough) else WyType.Body,
                                onClick = r.personId?.let { id -> { router.push(Route.Ledger(id)) } },
                                leading = { ReminderTick(r.id, r.done) },
                                trailing = {
                                    if (r.photos.isNotEmpty()) PhotoViewer(r.photos, r.title) { open -> PhotoTile(r.photos.first(), "See photo", open, Modifier.size(44.dp), radius = 10) }
                                    Text(Fmt.rs(r.amount), style = ts(13, 700))
                                },
                            )
                        }
                    }
                }
                if (groups.isNotEmpty()) InfoBox(WyIcons.Bell, "You get a phone notification at 9 AM on the day. It works without internet.")
            }
        }
    }
}

/** Tick box that saves straight away (works offline; Firestore queues the write). */
@Composable
private fun ReminderTick(id: String, done: Boolean) {
    val repo = useRepo()
    val scope = rememberCoroutineScope()
    Box(Modifier.press { scope.launch { repo.setReminderDone(id, !done) } }) { CheckBox(done) }
}

@Composable
fun AddReminderSheet(onClose: () -> Unit, personId: String = "") {
    val repo = useRepo()
    val people = useLive { repo.people() }.data.orEmpty()
    Sheet("Add reminder", onClose) {
        Form(
            defaultValues = mapOf("personId" to personId, "amount" to "", "date" to LocalDate.now().plusDays(1), "note" to "", "photos" to emptyList<String>()),
            schema = schema { required("personId", "Choose who it is") },
            onSubmit = {
                repo.addReminder(data.string("personId"), data.number("amount").toLong(), data.get("date"), data.string("note"), data.get("photos"))
                onClose()
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SelectField(register<String>("personId"), "Who", "Who", people.asChoices())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoneyInput(register("amount"), "Amount", Modifier.weight(1f))
                    DateField(register("date"), Modifier.weight(1f), coming = true)
                }
                TextInput(register("note"), "Note (optional)", placeholder = "Promised on phone")
                PhotosField("Photo (optional)", "Add photo")
                SheetButton("Add reminder", submit, loading = loading)
            }
        }
    }
}
