package app.woodyard.feature.settings

import app.woodyard.feature.auth.LanguageTabs
import app.woodyard.app.tr
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.woodyard.ui.components.SkeletonForm
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.app.useAuth
import app.woodyard.app.useRepo
import app.woodyard.data.model.AppSettings
import app.woodyard.data.model.PersonType
import app.woodyard.data.useLive
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.platform.NastaliqUrdu
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.FieldLabel
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.MenuRow
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.Pill
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.Switch
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.press
import app.woodyard.ui.components.softShadow
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.schema
import app.woodyard.ui.components.PasswordInput
import app.woodyard.ui.components.DangerButton
import androidx.compose.ui.text.input.KeyboardType
import app.woodyard.app.useLock
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.icons.WyLogo
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.AppTheme
import app.woodyard.ui.theme.ThemeMode
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.components.SegmentedTabs
import androidx.compose.foundation.layout.width
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import kotlinx.coroutines.launch
import app.woodyard.app.can
import app.woodyard.data.model.Permission

/** Settings: the business, account, language, business setup and safety. Each row reads only what it shows. */
@Composable
fun SettingsScreen() {
    val router = LocalRouter.current
    Screen(top = { TopBar("Settings") }, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp), spacing = 16.dp) {
        BusinessCard()
        AccountCard()
        LanguageCard()
        ThemeCard()
        // Owner tools: staff with "Manage staff" see them too (same switch as the web).
        val owner = can(Permission.ManageStaff)
        if (owner || can(Permission.SeeRates)) Group("Business setup") {
            if (owner) {
                UnitsRow()
                ExpenseTypesRow()
                PeopleTypesRow()
                Row(WyIcons.Pin, "Cities", "The list workshops and people choose from") { router.push(Route.Cities) }
                WarehousesRow()
            }
            if (can(Permission.SeeRates)) UsualRatesRow(last = true)
        }
        Group("Safety") {
            PinRow()
            if (owner) {
                Row(WyIcons.Person, "Staff", "Who can use this business and what they see") { router.push(Route.Staff) }
                BackupRow()
            }
            Row(WyIcons.Slip, "Change history", "See every edit and delete", last = true) { router.push(Route.ChangeLog) }
        }
    }
}

/** Settings rows are 14 px titles with a plain grey icon. */
@Composable
private fun Row(icon: WyIconPath, title: String, subtitle: String?, last: Boolean = false, onClick: () -> Unit) =
    MenuRow(icon, title, subtitle, onClick, last, Tones.Plain, titleSize = 14)

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(title, Modifier.padding(start = 4.dp))
        Card { content() }
    }
}

@Composable
private fun BusinessCard() {
    val router = LocalRouter.current
    val business by useAuth().business.collectAsState()
    val repo = useRepo()
    val warehouses = useLive { repo.warehouses() }.data
    Card(onClick = { router.push(Route.ChooseBusiness) }, padding = PaddingValues(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            WyLogo(56.dp)
            Column(Modifier.weight(1f)) {
                Text(business?.name ?: "WoodYard", style = ts(17, 800))
                val count = warehouses?.size?.let { "$it " + tr(if (it == 1) "warehouse" else "warehouses") }
                Text(listOfNotNull(business?.role?.label?.let(::tr), count, tr("Rs")).joinToString(" · "), style = WyType.Muted)
            }
            WyIcon(WyIcons.ChevronRight, 18.dp, Wy.Icon)
        }
    }
}

@Composable
private fun AccountCard() {
    val router = LocalRouter.current
    val session by useAuth().session.collectAsState()
    Card {
        MenuRow(
            WyIcons.Person, "Account",
            listOfNotNull(session?.name, session?.login, tr("log out")).joinToString(" · "),
            { router.push(Route.Account) }, last = true, titleSize = 14,
        )
    }
}

/** English | اردو on a white track. Switching flips the whole app right to left. */
@Composable
private fun LanguageCard() {
    Card(padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconCircle(WyIcons.Globe, Tones.Plain, 38.dp)
            Text("Language", Modifier.weight(1f), style = ts(14, 600))
            LanguageTabs(Modifier.width(176.dp), height = 36.dp)
        }
    }
}

/** Auto | Light | Dark. Auto follows the phone's own dark mode setting. */
@Composable
private fun ThemeCard() {
    Card(padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconCircle(WyIcons.Moon, Tones.Plain, 38.dp)
            Text("Dark mode", Modifier.weight(1f), style = ts(14, 600))
            SegmentedTabs(
                listOf(ThemeMode.System to "Auto", ThemeMode.Light to "Light", ThemeMode.Dark to "Dark"),
                AppTheme.mode, { AppTheme.mode = it },
                Modifier.width(186.dp), height = 34.dp, fontSize = 13,
            )
        }
    }
}

@Composable
private fun UnitsRow() {
    val router = LocalRouter.current
    val repo = useRepo()
    val units = useLive { repo.units() }.data
    val line = units?.take(3)?.joinToString(" · ") { if (it.kg == 1.0) tr(it.name) else "${tr(it.name)} = ${Fmt.num(it.kg)} ${tr("kg")}" }
    Row(WyIcons.Trend, "Units", line) { router.push(Route.Units) }
}

@Composable
private fun ExpenseTypesRow() {
    val router = LocalRouter.current
    val repo = useRepo()
    val count = useLive { repo.expenseTypes() }.data?.size
    Row(WyIcons.Tag, "Expense types", count?.let { "$it ${tr("types")} · ${tr("add your own")}" }) { router.push(Route.ExpenseTypes) }
}

/** People types are fixed; a person can be more than one (a workshop that also buys). */
@Composable
private fun PeopleTypesRow() {
    Overlay(trigger = { Row(WyIcons.People, "People types", PersonType.entries.take(5).joinToString(if (AppLanguage.urdu) "، " else ", ") { tr(it.label) }, onClick = it.show) }) { tools ->
        Sheet("People types", tools.hide) {
            Card {
                PersonType.entries.forEachIndexed { i, t ->
                    MenuRow(WyIcons.Person, t.label, null, last = i == PersonType.entries.lastIndex, titleSize = 14, trailing = null)
                }
            }
            Text("One person can have more than one type, like a workshop that also buys. Choose it in Add person.", style = WyType.Muted)
        }
    }
}

@Composable
private fun WarehousesRow() {
    val router = LocalRouter.current
    val repo = useRepo()
    val names = useLive { repo.warehouses() }.data?.joinToString { it.city }
    Row(WyIcons.Warehouse, "Warehouses", names) { router.push(Route.Warehouses) }
}

@Composable
private fun UsualRatesRow(last: Boolean) {
    Overlay(trigger = { Row(WyIcons.Cash, "Usual rates", "What workshops charge and buyers pay", last, it.show) }) { tools ->
        UsualRatesSheet(tools.hide)
    }
}

/**
 * Each workshop's and buyer's own rate per munn (the same `rate` field as the person form and the web).
 * Stock in fills in the workshop's rate, Send truck the buyer's. One Form saves every changed rate.
 */
@Composable
private fun UsualRatesSheet(onClose: () -> Unit) {
    val repo = useRepo()
    val people = useLive { repo.people() }.data
    Sheet("Usual rates", onClose, maxHeight = 640.dp) {
        if (people == null) return@Sheet SkeletonForm(3)
        val groups = listOf(
            "Workshops: what they charge per munn" to people.filter { it.type == PersonType.Workshop },
            "Buyers: what they pay per munn" to people.filter { it.type == PersonType.Buyer },
        )
        val all = groups.flatMap { it.second }
        Form(
            defaultValues = all.associate { "rate:${it.id}" to (it.ratePerMunn?.toString() ?: "") },
            onSubmit = {
                all.forEach { p ->
                    val typed = data.string("rate:${p.id}").replace(",", "").toLongOrNull()?.takeIf { it > 0 }
                    if (typed != p.ratePerMunn && p.dailyWage == null) {
                        repo.savePerson(p.copy(rate = typed?.let { "Rs ${Fmt.num(it.toDouble())} per munn" }), p.types, 0)
                    }
                }
                onClose()
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Stock in and Send truck fill these in for you. You can still change the rate in each entry.", style = WyType.Muted)
                groups.forEach { (title, list) ->
                    FieldLabel(title)
                    if (list.isEmpty()) Text("None added yet.", style = WyType.Muted)
                    list.forEach { p ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(p.name, style = ts(15, 600, Wy.Text), maxLines = 1)
                                if (p.place.isNotBlank()) Text(p.place, style = WyType.Muted, maxLines = 1)
                            }
                            MoneyInput(register("rate:${p.id}"), null, Modifier.width(132.dp))
                        }
                    }
                }
                PrimaryButton("Save rates", submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = loading)
            }
        }
    }
}

/** PIN is kept on this phone only. */
@Composable
private fun PinRow() {
    val repo = useRepo()
    val lock = useLock()
    val settings = useLive { repo.settings() }.data
    val on = settings?.pinOn == true && lock.pinOn
    Overlay(trigger = { Row(WyIcons.Lock, "PIN and fingerprint", settings?.let { if (on) "On" else "Off" }, onClick = it.show) }) { tools ->
        Sheet("PIN and fingerprint", tools.hide) {
            if (on) {
                // Its own small Form for the button's loading state.
                Form(onSubmit = { lock.setPin(null); settings?.let { repo.saveSettings(it.copy(pinOn = false)) }; tools.hide() }) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("The app asks for your PIN or fingerprint each time it opens on this phone.", style = ts(14, 400, Wy.Label))
                        DangerButton("Turn off PIN", submit, Modifier.fillMaxWidth())
                    }
                }
            } else {
                NewPinForm { pin ->
                    lock.setPin(pin)
                    settings?.let { repo.saveSettings(it.copy(pinOn = true)) }
                    tools.hide()
                }
            }
        }
    }
}

private val pinSchema = schema {
    rule("pin") { v -> if (!Regex("\\d{4}").matches(v.string("pin"))) "Type 4 numbers." else null }
    matches("pin2", "pin", "The two PINs are not the same.")
}

/** Choose a 4 digit PIN and type it again. Only this phone is locked. */
@Composable
private fun NewPinForm(onSave: suspend (String) -> Unit) {
    Form(defaultValues = mapOf("pin" to "", "pin2" to ""), schema = pinSchema, onSubmit = { onSave(data.string("pin")) }) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Choose 4 numbers. The app asks for them, or your fingerprint, each time it opens on this phone.", style = ts(14, 400, Wy.Label))
            PasswordInput(register("pin"), "New PIN", keyboard = KeyboardType.NumberPassword)
            PasswordInput(register("pin2"), "Type it again", keyboard = KeyboardType.NumberPassword)
            PrimaryButton("Turn on PIN", submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = loading)
        }
    }
}

@Composable
private fun BackupRow() {
    val router = LocalRouter.current
    val repo = useRepo()
    val last = useLive { repo.backupInfo() }.data?.lastBackup
    Row(WyIcons.Cloud, "Backup", last?.let { "${tr("Last saved online")} ${it.replace(",", "")}" }) { router.push(Route.Backup) }
}

/**
 * A switch bound to one setting, drawn as a line inside a card (several can share one card).
 * Saves straight away; works offline too.
 */
@Composable
internal fun SettingSwitch(
    label: String,
    subtitle: String?,
    read: (AppSettings) -> Boolean,
    write: AppSettings.(Boolean) -> AppSettings,
) {
    val repo = useRepo()
    val scope = rememberCoroutineScope()
    val settings = useLive { repo.settings() }.data
    SwitchLine(label, subtitle, settings?.let(read) ?: false) { on ->
        if (settings != null) scope.launch { repo.saveSettings(settings.write(on)) }
    }
}

/** Label with a grey line under it, and a switch on the right. The whole line is tappable. */
@Composable
internal fun SwitchLine(label: String, subtitle: String?, on: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    Row(
        modifier.fillMaxWidth().press { onChange(!on) },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = ts(14, 600))
            if (subtitle != null) Text(subtitle, style = WyType.Muted)
        }
        Switch(on, onChange)
    }
}
