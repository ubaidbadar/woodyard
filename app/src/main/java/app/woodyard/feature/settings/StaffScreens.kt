package app.woodyard.feature.settings

import app.woodyard.ui.theme.WySize
import app.woodyard.ui.components.SkeletonHeading
import app.woodyard.ui.components.SkeletonFormCards
import app.woodyard.ui.form.SaveButtonBar
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.FormCard
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.CardRows
import app.woodyard.ui.components.Rows
import app.woodyard.ui.components.WrapRow
import app.woodyard.ui.components.LabeledField
import app.woodyard.ui.components.ScrollRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.AppLanguage
import app.woodyard.app.tr
import app.woodyard.app.useRepo
import app.woodyard.data.LoginId
import androidx.compose.ui.text.input.KeyboardType
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Role
import app.woodyard.data.model.StaffMember
import app.woodyard.data.useLive
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.FieldLabel
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.PasswordInput
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.Tag
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.form.Field
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.data.model.PermissionGroup
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.Switch
import app.woodyard.util.Fmt
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Who can use this business (design "Staff"). Tap a person to set what they can see and do. */
@Composable
fun StaffScreen() {
    val repo = useRepo()
    val router = LocalRouter.current
    Screen(top = {
        TopBar("Staff") { IconButton(WyIcons.Plus, "Add staff", { router.push(Route.AddStaff) }, color = Wy.Text) }
    }) {
        val rows = useLive {
            combine(repo.staff(), repo.warehouses(), repo.cities()) { staff, warehouses, cities ->
                staff.map { m -> Triple(m, warehouses.filter { it.id in m.warehouseIds }.map { it.name }, cities.filter { it.id in m.cities }.map { it.name }) }
            }
        }
        QueryView(rows, loading = { SkeletonList(3) }) { staff ->
            CardRows(staff, { it.first.id }) { (m, warehouses, cities), last ->
                StaffRow(m, whereLine(m, warehouses, cities), last) { router.push(Route.StaffPermissions(m.id)) }
            }
        }
        Notice("Tap a person to set what they can see and do.", "Every entry shows who added it. Staff log in with the phone or email and password you give them.", icon = null)
    }
}

/** "Main warehouse · Lahore only" or "All warehouses · all cities". */
private fun whereLine(m: StaffMember, warehouses: List<String>, cities: List<String>) = listOf(
    if (m.role == Role.Owner) tr("All warehouses") else warehouses.joinToString().ifBlank { tr("No warehouse") },
    when {
        m.role == Role.Owner || m.cities.isEmpty() -> tr("all cities")
        cities.size == 1 -> if (AppLanguage.urdu) "صرف ${cities.first()}" else "${cities.first()} only"
        else -> cities.joinToString()
    },
).joinToString(" · ")

@Composable
private fun StaffRow(m: StaffMember, where: String, last: Boolean, onPick: () -> Unit) {
    val seesMoney = m.role == Role.Owner || m.permissions.any { it.group == PermissionGroup.Money }
    ListRow(
        if (m.isYou) "You (${m.role.label.lowercase()})" else "${m.name} (${m.role.label.lowercase()})",
        subtitle = where, last = last, titleLines = 2,
        onClick = if (m.role == Role.Owner) null else onPick,
        leading = { Avatar(Fmt.initials(m.name), if (m.role == Role.Owner) Tones.Green else Tones.Labour) },
        trailing = {
            when {
                m.role == Role.Owner -> Tag("Owner", Tones.Green.copy(fg = Wy.Primary900), size = 13)
                seesMoney -> Tag("Sees money", Tones.Green.copy(fg = Wy.Primary900), size = 12)
                else -> Tag("Money hidden", Tones.Off, size = 12)
            }
        },
    )
}

/**
 * Design "Permissions": a preset (Assistant / Manager / Custom), one switch per permission in the
 * web's groups and names, then where they work. Each change saves at once.
 */
@Composable
fun StaffPermissionsScreen(staffId: String) {
    val repo = useRepo()
    Screen(top = { TopBar("Permissions") }) {
        QueryView(useLive { repo.staff() }, loading = {
            Column(verticalArrangement = Arrangement.spacedBy(WySize.CardGap)) { SkeletonList(1); SkeletonFormCards(1); SkeletonHeading(); SkeletonList(5) }
        }) { staff ->
            val m = staff.firstOrNull { it.id == staffId }
            if (m == null) Notice("This person is no longer on your staff.")
            else Column(verticalArrangement = Arrangement.spacedBy(WySize.CardGap)) {
                Card { ListRow(m.name, subtitle = "${m.role.label} · ${m.login}", last = true, leading = { Avatar(Fmt.initials(m.name), Tones.Labour) }) }
                FormCard { PresetTabs(m) }
                PermissionGroup.entries.forEach { g -> PermissionCard(m, g) }
                WhereCard(m)
            }
        }
    }
}

@Composable
private fun PresetTabs(m: StaffMember) {
    val repo = useRepo()
    val scope = rememberCoroutineScope()
    LabeledField("Start from") {
        SegmentedTabs(
            listOf<Pair<Role?, String>>(Role.Assistant to "Assistant", Role.Manager to "Manager", null to "Custom"),
            Permission.presetOf(m.permissions),
            { role -> if (role != null) scope.launch { repo.setPermissions(m.id, Permission.defaultsFor(role)) } },
        )
        Text("A preset fills the switches. You can still change each one.", style = WyType.Muted)
    }
}

@Composable
private fun PermissionCard(m: StaffMember, g: PermissionGroup) {
    val repo = useRepo()
    val scope = rememberCoroutineScope()
    val items = Permission.entries.filter { it.group == g }
    SectionHeader(g.title)
    Card {
        g.note?.let { Text(it, Modifier.padding(start = WySize.Gutter, end = WySize.Gutter, top = 12.dp), style = WyType.Muted) }
        Rows(items, { it }) { p, last ->
            val on = p in m.permissions
            ListRow(
                p.label, subtitle = p.detail, last = last, titleLines = 2,
                onClick = { scope.launch { repo.setPermission(m.id, p, !on) } },
                trailing = { Switch(on, { v -> scope.launch { repo.setPermission(m.id, p, v) } }) },
            )
        }
    }
}

/** Warehouses they can use, and the cities whose workshops and people they see. */
@Composable
private fun WhereCard(m: StaffMember) {
    val repo = useRepo()
    val scope = rememberCoroutineScope()
    val warehouses = useLive { repo.warehouses() }.data.orEmpty()
    val cities = useLive { repo.cities() }.data.orEmpty().filter { !it.hidden }
    SectionHeader("Where they can work")
    Card(padding = WySize.PagePadding, spacing = 10.dp) {
        if (warehouses.size > 1) FieldLabel("Warehouses")
        if (warehouses.size > 1) WrapRow {
            warehouses.forEach { w ->
                val on = w.id in m.warehouseIds
                Chip(w.city, on, { scope.launch { repo.setStaffScope(m.id, warehouseIds = if (on) m.warehouseIds - w.id else m.warehouseIds + w.id) } })
            }
        }
        FieldLabel("Cities they can see (workshops and people)")
        val only = m.cities.isNotEmpty()
        SegmentedTabs(
            listOf(false to "All cities", true to "Only these"), only,
            { pick ->
                if (pick != only) scope.launch {
                    repo.setStaffScope(m.id, cities = if (pick) listOfNotNull(cities.firstOrNull()?.id) else emptyList())
                }
            },
        )
        if (only) WrapRow {
            cities.forEach { c ->
                val on = c.id in m.cities
                Chip(c.name, on, {
                    val next = if (on) m.cities - c.id else m.cities + c.id
                    // Keep at least one city; none would mean "all cities".
                    if (next.isNotEmpty()) scope.launch { repo.setStaffScope(m.id, cities = next) }
                })
            }
        }
    }
}

private val staffSchema = schema {
    required("name", "Type a name")
    rule("login") { v -> if (LoginId.parse(v.string("login")) == null) LoginId.INVALID else null }
    minLength("password", 6, "At least 6 letters or numbers")
    rule("warehouses") { v -> if (v.get<List<String>>("warehouses").isEmpty()) "Choose at least one" else null }
}

/** One Form: name, phone or email, password, role, warehouses and the profit switch. */
@Composable
fun AddStaffScreen() {
    val repo = useRepo()
    val router = LocalRouter.current
    Form(
        defaultValues = mapOf(
            "name" to "", "login" to "", "password" to "",
            "role" to Role.Assistant, "warehouses" to emptyList<String>(),
        ),
        schema = staffSchema,
        onSubmit = {
            val role = data.get<Role>("role")
            repo.addStaff(data.string("name"), data.string("login"), data.string("password"), role, data.get("warehouses"), Permission.defaultsFor(role))
            router.back()
        },
    ) {
        Screen(
            top = { TopBar("Add staff") },
            bottom = { SaveButtonBar() },
        ) {
            FormCard {
                TextInput(register("name"), "Name", placeholder = "Full name")
                TextInput(register("login"), "Phone or email", placeholder = "0300 1234567", keyboard = KeyboardType.Email, hint = "They log in with this and the password below.")
                PasswordInput(register("password"), "Password for them", hint = "Tell it to them. They can change it later.", startVisible = true)
            }
            FormCard {
                RoleTabs(register("role"))
                WarehouseChips(register("warehouses"))
                PresetNote()
            }
        }
    }
}

/** Assistant or Manager: fills their switches (same presets as the web). */
@Composable
private fun RoleTabs(field: Field<Role>) {
    LabeledField("Start from") {
        SegmentedTabs(listOf(Role.Assistant to "Assistant", Role.Manager to "Manager"), field.value, field.onChange)
    }
}

@Composable
private fun WarehouseChips(field: Field<List<String>>) {
    val repo = useRepo()
    val warehouses = useLive { repo.warehouses() }.data.orEmpty()
    // The only warehouse is ticked by itself.
    LaunchedEffect(warehouses) { if (warehouses.size == 1 && field.value.isEmpty()) field.onChange(listOf(warehouses.first().id)) }
    if (warehouses.size == 1) return
    LabeledField("Warehouses they can use", error = field.error, required = true) {
        ScrollRow {
            warehouses.forEach { w ->
                val on = w.id in field.value
                Chip(w.city, on, { field.onChange(if (on) field.value - w.id else field.value + w.id) })
            }
        }
    }
}

/** What the preset means; the switches are on the Permissions page once saved. */
@Composable
private fun FormScope.PresetNote() {
    val role = watch<Role>("role")
    Notice(
        "Permissions",
        if (role == Role.Manager) "Manager preset: sees money, adds and edits. Change after saving."
        else "Assistant preset: money hidden. Change after saving.",
        icon = WyIcons.Lock,
    )
}
