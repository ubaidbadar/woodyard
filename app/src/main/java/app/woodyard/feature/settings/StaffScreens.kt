package app.woodyard.feature.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
import kotlinx.coroutines.launch

/** Who can use this business, and what the chosen person may do. */
@Composable
fun StaffScreen() {
    val repo = useRepo()
    val router = LocalRouter.current
    // Shared by the list (which row is picked) and the permissions card, so it lives here.
    var pickedId by rememberSaveable { mutableStateOf<String?>(null) }
    Screen(top = { TopBar("Staff") }, contentPadding = PaddingValues(16.dp), spacing = 16.dp) {
        QueryView(useLive { repo.staff() }) { staff ->
            val picked = staff.firstOrNull { it.id == pickedId } ?: staff.firstOrNull { !it.isYou }
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Card { staff.forEachIndexed { i, m -> StaffRow(m, i == staff.lastIndex) { pickedId = m.id } } }
                DashedButton("+ Add staff", { router.push(Route.AddStaff) }, height = 52.dp, radius = 999.dp, fontSize = 15)
                if (picked != null) Permissions(picked)
                InfoBox(WyIcons.Shield, "Every entry shows who added it. Staff log in with the phone or email and password you give them.")
            }
        }
    }
}

@Composable
private fun StaffRow(m: StaffMember, last: Boolean, onPick: () -> Unit) {
    ListRow(
        if (m.isYou) "You (owner)" else "${m.name} (${m.role.label.lowercase()})",
        subtitle = m.warehouses, last = last, titleStyle = ts(14, 600),
        onClick = if (m.isYou) null else onPick,
        leading = { IconCircle(WyIcons.Person, if (m.isYou) Tones.Green else Tones.Labour, 40.dp) },
        trailing = { if (m.isYou) Tag("Owner", Tones.Green.copy(fg = Wy.Primary900), size = 13) else Text("Edit", style = WyType.Muted) },
    )
}

/** One switch per permission; each saves on its own. */
@Composable
private fun Permissions(m: StaffMember) {
    val repo = useRepo()
    val scope = rememberCoroutineScope()
    SectionHeader("What ${m.name} can do")
    Card(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
        Permission.entries.forEachIndexed { i, p ->
            ListRow(
                p.label, last = i == Permission.entries.lastIndex, titleStyle = ts(14, 600),
                padding = PaddingValues(vertical = 12.dp),
                onClick = { scope.launch { repo.setPermission(m.id, p, p !in m.permissions) } },
                trailing = {
                    app.woodyard.ui.components.Switch(p in m.permissions, { on -> scope.launch { repo.setPermission(m.id, p, on) } })
                },
            )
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
            "role" to Role.Assistant, "warehouses" to emptyList<String>(), "seeProfit" to false,
        ),
        schema = staffSchema,
        onSubmit = {
            val role = data.get<Role>("role")
            val perms = Permission.defaultsFor(role).let { if (data.get("seeProfit")) it + Permission.SeeProfit else it - Permission.SeeProfit }
            repo.addStaff(data.string("name"), data.string("login"), data.string("password"), role, data.get("warehouses"), perms)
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
            ProfitSwitch()
        }
    }
}

/** Picking a role also sets the profit switch to that role's usual value. */
@Composable
private fun FormScope.RoleTabs(field: Field<Role>) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        FieldLabel("Role")
        SegmentedTabs(
            listOf(Role.Assistant to "Assistant", Role.Manager to "Manager"), field.value,
            { field.onChange(it); setValue("seeProfit", it == Role.Manager) },
            height = 44.dp, fontSize = 15,
        )
    }
}

@Composable
private fun WarehouseChips(field: Field<List<String>>) {
    val repo = useRepo()
    val warehouses = useLive { repo.warehouses() }.data.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel("Warehouses they can use", required = true)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            warehouses.forEach { w ->
                val on = w.id in field.value
                Chip(w.city, on, { field.onChange(if (on) field.value - w.id else field.value + w.id) })
            }
        }
        field.error?.let { app.woodyard.ui.components.FieldError(it) }
    }
}

@Composable
private fun FormScope.ProfitSwitch() {
    val on = watch<Boolean>("seeProfit")
    val role = watch<Role>("role")
    SwitchRow("Can see profit", on, { setValue("seeProfit", it) }, subtitle = if (on) "On for ${role.label.lowercase()}" else "Off for ${role.label.lowercase()}")
}
