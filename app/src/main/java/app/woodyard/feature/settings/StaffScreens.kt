package app.woodyard.feature.settings

import app.woodyard.ui.components.ScrollRow
import app.woodyard.ui.theme.WySize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.DashedButton
import app.woodyard.ui.components.FieldLabel
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.InfoBox
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.PasswordInput
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.SwitchRow
import app.woodyard.ui.components.Tag
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.form.Field
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormErrorNotice
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.Alignment
import app.woodyard.data.model.PermissionGroup
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.Switch
import app.woodyard.ui.icons.WyIcon
import app.woodyard.util.Fmt
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Who can use this business (design "Staff"). Tap a person to set what they can see and do. */
@Composable
fun StaffScreen() {
    val repo = useRepo()
    val router = LocalRouter.current
    Screen(top = { TopBar("Staff") }, contentPadding = PaddingValues(16.dp), spacing = 16.dp) {
        val rows = useLive {
            combine(repo.staff(), repo.warehouses(), repo.cities()) { staff, warehouses, cities ->
                staff.map { m -> Triple(m, warehouses.filter { it.id in m.warehouseIds }.map { it.name }, cities.filter { it.id in m.cities }.map { it.name }) }
            }
        }
        QueryView(rows, loading = { SkeletonList(3) }) { staff ->
            Card { staff.forEachIndexed { i, (m, warehouses, cities) -> StaffRow(m, whereLine(m, warehouses, cities), i == staff.lastIndex) { router.push(Route.StaffPermissions(m.id)) } } }
        }
        DashedButton("+ Add staff", { router.push(Route.AddStaff) }, height = 52.dp, radius = 999.dp, fontSize = 15)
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
        subtitle = where, last = last, titleStyle = ts(15, 600), titleLines = 2,
        onClick = if (m.role == Role.Owner) null else onPick,
        leading = { Avatar(Fmt.initials(m.name), if (m.role == Role.Owner) Tones.Green else Tones.Labour, 40.dp) },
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
    Screen(top = { TopBar("Permissions") }, contentPadding = PaddingValues(16.dp), spacing = 14.dp) {
        QueryView(useLive { repo.staff() }, loading = { SkeletonList(6) }) { staff ->
            val m = staff.firstOrNull { it.id == staffId }
            if (m == null) Notice("This person is no longer on your staff.")
            else Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(Fmt.initials(m.name), Tones.Labour, 44.dp)
                    Column {
                        Text(m.name, style = ts(17, 700))
                        Text("${m.role.label} · ${m.login}", style = WyType.Muted)
                    }
                }
                PresetTabs(m)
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
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        FieldLabel("Start from")
        SegmentedTabs(
            listOf<Pair<Role?, String>>(Role.Assistant to "Assistant", Role.Manager to "Manager", null to "Custom"),
            Permission.presetOf(m.permissions),
            { role -> if (role != null) scope.launch { repo.setPermissions(m.id, Permission.defaultsFor(role)) } },
            height = 44.dp, fontSize = 15,
        )
        Text("A preset fills the switches. You can still change each one.", style = WyType.Muted)
    }
}

@Composable
private fun PermissionCard(m: StaffMember, g: PermissionGroup) {
    val repo = useRepo()
    val scope = rememberCoroutineScope()
    val items = Permission.entries.filter { it.group == g }
    Card(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (g == PermissionGroup.Money) WyIcon(WyIcons.Lock, 16.dp, Wy.Text)
            Text(g.title, style = WyType.Button)
        }
        g.note?.let { Text(it, style = WyType.Muted) }
        items.forEachIndexed { i, p ->
            val on = p in m.permissions
            ListRow(
                p.label, subtitle = p.detail, last = i == items.lastIndex, titleStyle = ts(15, 600), titleLines = 2,
                padding = PaddingValues(vertical = 12.dp),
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
    Card(padding = PaddingValues(16.dp), spacing = 10.dp) {
        Text("Where they can work", style = WyType.Button)
        if (warehouses.size > 1) FieldLabel("Warehouses")
        if (warehouses.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            height = 44.dp, fontSize = 15,
        )
        if (only) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
    required("name", "Type their name.")
    rule("login") { v -> if (LoginId.parse(v.string("login")) == null) LoginId.INVALID else null }
    minLength("password", 6, "At least 6 letters or numbers.")
    rule("warehouses") { v -> if (v.get<List<String>>("warehouses").isEmpty()) "Choose at least one warehouse." else null }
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
            bottom = {
                SaveBar(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp)) {
                    Text("You can make a new password for them later", Modifier.weight(1f), style = WyType.Muted)
                    PrimaryButton("Save", submit, size = ButtonSize.Block, loading = loading)
                }
            },
            spacing = 12.dp,
        ) {
            FormErrorNotice()
            TextInput(register("name"), "Name", placeholder = "Imran")
            TextInput(register("login"), "Phone or email", placeholder = "0301 7654321", keyboard = KeyboardType.Email, hint = "They log in with this and the password below.")
            PasswordInput(register("password"), "Password for them", hint = "Tell it to them. They can change it later.", startVisible = true)
            RoleTabs(register("role"))
            WarehouseChips(register("warehouses"))
            PresetNote()
        }
    }
}

/** Assistant or Manager: fills their switches (same presets as the web). */
@Composable
private fun RoleTabs(field: Field<Role>) {
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        FieldLabel("Start from")
        SegmentedTabs(listOf(Role.Assistant to "Assistant", Role.Manager to "Manager"), field.value, field.onChange, height = 44.dp, fontSize = 15)
    }
}

@Composable
private fun WarehouseChips(field: Field<List<String>>) {
    val repo = useRepo()
    val warehouses = useLive { repo.warehouses() }.data.orEmpty()
    // The only warehouse is ticked by itself.
    LaunchedEffect(warehouses) { if (warehouses.size == 1 && field.value.isEmpty()) field.onChange(listOf(warehouses.first().id)) }
    if (warehouses.size == 1) return
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        FieldLabel("Warehouses they can use", required = true)
        ScrollRow {
            warehouses.forEach { w ->
                val on = w.id in field.value
                Chip(w.city, on, { field.onChange(if (on) field.value - w.id else field.value + w.id) })
            }
        }
        field.error?.let { app.woodyard.ui.components.FieldError(it) }
    }
}

/** What the preset means; the switches are on the Permissions page once saved. */
@Composable
private fun FormScope.PresetNote() {
    val role = watch<Role>("role")
    Card(padding = PaddingValues(16.dp), spacing = 2.dp) {
        Text("Permissions", style = WyType.Section)
        Text(
            if (role == Role.Manager) "Manager preset: sees money, adds and edits. Change after saving."
            else "Assistant preset: money hidden. Change after saving.",
            style = WyType.Muted,
        )
    }
}
