package app.woodyard.ui.components

import app.woodyard.data.Names
import app.woodyard.ui.theme.WySize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.woodyard.ui.form.Field
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Tone
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts

/** What a choice shows: picture (initials or icon), name and a small grey line. */
@Immutable
data class Choice<T>(
    val value: T,
    val title: String,
    val subtitle: String? = null,
    val initials: String? = null,
    val icon: WyIconPath? = null,
    val tone: Tone? = null,
    /** Used by the city chips in long lists. */
    val group: String? = null,
    /** More words that find this row, such as its name in the other language. */
    val find: String = "",
)

@Composable
private fun ChoicePicture(choice: Choice<*>) {
    val tone = choice.tone ?: return
    when {
        choice.icon != null -> IconCircle(choice.icon, tone, 40.dp, 20.dp)
        choice.initials != null -> Avatar(choice.initials, tone, 40.dp)
    }
}

/** The field that opens a sheet (`.pick`): picture, name, grey line, chevron. */
@Composable
fun PickButton(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    height: Dp = 56.dp,
    error: Boolean = false,
    placeholder: Boolean = false,
    centered: Boolean = false,
    chevron: Boolean = !centered,
    leading: (@Composable () -> Unit)? = null,
    /** Shows a lock instead of the arrow (the choice was made on another screen). */
    locked: Boolean = false,
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(rounded(16))
            .background(Wy.Card)
            .fieldBorder(false, error, 16.dp)
            .press(onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, if (centered) Alignment.CenterHorizontally else Alignment.Start),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(if (centered) Modifier else Modifier.weight(1f)) {
            Text(
                title, style = ts(15, 600, if (placeholder) Wy.Muted else Wy.Text),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) Text(subtitle, style = WyType.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (locked) WyIcon(WyIcons.Lock, 18.dp, Wy.Muted)
        else if (chevron) WyIcon(WyIcons.ChevronDown, 18.dp, Wy.Muted)
    }
}

/** One big row in a sheet. Chosen = green tint, green border, tick. */
@Composable
fun SheetRow(choice: Choice<*>, selected: Boolean, multiple: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(rounded(14))
            .background(if (selected) Wy.Primary50 else Color.Transparent)
            .border(1.5.dp, if (selected) Wy.Primary else Color.Transparent, rounded(14))
            .press(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChoicePicture(choice)
        Column(Modifier.weight(1f)) {
            Text(choice.title, style = ts(15, if (selected) 700 else 600))
            if (choice.subtitle != null) Text(choice.subtitle, style = WyType.Muted)
        }
        if (multiple) CheckBox(selected) else RadioDot(selected)
    }
}

/** Last row of every sheet: dashed "+ New ...". */
@Composable
fun SheetAddRow(text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .padding(top = WySize.AddGap)
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .dashedBorder(Wy.Primary, 14.dp)
            .clip(rounded(14))
            .press(onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WyIcon(WyIcons.Plus, 20.dp, Wy.Primary700, 2.4f)
        Text(text, style = ts(15, 700, Wy.Primary700))
    }
}

/**
 * The sheet behind every dropdown. With more than 6 rows it shows a search box and city chips.
 * The search text and chosen chip live here, not in the screen.
 */
@Composable
fun <T> ChoiceSheet(
    title: String,
    choices: List<Choice<T>>,
    selected: T?,
    onPick: (T) -> Unit,
    onClose: () -> Unit,
    searchHint: String = "Search name or phone",
    addLabel: String? = null,
    addForm: (@Composable (onAdded: (T) -> Unit) -> Unit)? = null,
    footer: String? = null,
) {
    PickSheet(
        title, onClose, addLabel, addForm, onAdded = { onPick(it); onClose() },
        bottom = { if (footer != null) Text(footer, style = WyType.Muted) },
    ) {
        ChoiceRows(choices, searchHint) { c -> SheetRow(c, c.value == selected) { onPick(c.value); onClose() } }
    }
}

/**
 * A list that can also be added to: "+ [addLabel]" swaps the rows for [addForm] in the same sheet.
 * [addForm] hands back the new row, which [onAdded] chooses. The form under the sheet keeps everything typed so far.
 */
@Composable
private fun <T> PickSheet(
    title: String,
    onClose: () -> Unit,
    addLabel: String?,
    addForm: (@Composable (onAdded: (T) -> Unit) -> Unit)?,
    onAdded: (T) -> Unit,
    /** true: show the list again after adding, to tick more. false: [onAdded] closes the sheet. */
    backToList: Boolean = false,
    bottom: @Composable () -> Unit,
    rows: @Composable () -> Unit,
) {
    var adding by remember { mutableStateOf(false) }
    val canAdd = addLabel != null && addForm != null
    Sheet(if (adding && addLabel != null) addLabel else title, onClose) {
        if (adding && addForm != null) addForm { added ->
            onAdded(added)
            if (backToList) adding = false
        }
        else {
            rows()
            if (canAdd) SheetAddRow(addLabel.orEmpty()) { adding = true }
            bottom()
        }
    }
}

/** The rows of a sheet; a long list gets a search box and city chips above it. */
@Composable
private fun <T> ChoiceRows(choices: List<Choice<T>>, searchHint: String, row: @Composable (Choice<T>) -> Unit) {
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf<String?>(null) }
    val groups = remember(choices) { choices.mapNotNull { it.group }.distinct() }
    val long = choices.size > 6 || groups.size > 1

    if (long) SheetSearch(query, { query = it }, searchHint)
    if (long && groups.size > 1) {
        ChipRow(listOf<Pair<String?, String>>(null to "All cities") + groups.map { it to it }, group, { group = it })
    }
    val words = Names.fold(query)
    choices
        .filter { group == null || it.group == group }
        .filter { words.isEmpty() || words in Names.fold("${it.title} ${it.subtitle.orEmpty()} ${it.find}") }
        .forEach { row(it) }
}

/**
 * Like [SelectField] for more than one: the sheet stays open while ticking, "Done" closes it.
 * With only one to choose, a tap on the empty field takes it; the next tap opens the sheet (to add or untick).
 */
@Composable
fun <T> MultiSelectField(
    field: Field<List<T>>,
    label: String,
    sheetTitle: String,
    choices: List<Choice<T>>,
    modifier: Modifier = Modifier,
    placeholder: String = "Choose",
    addLabel: String? = null,
    addForm: (@Composable (onAdded: (T) -> Unit) -> Unit)? = null,
    searchHint: String = "Search name or phone",
) {
    val chosen = choices.filter { it.value in field.value }
    val onlyOne = choices.singleOrNull()?.takeIf { chosen.isEmpty() }
    LabeledField(label, modifier, field.error, null, field.required) {
        Overlay(
            trigger = { tools ->
                PickButton(
                    if (chosen.isEmpty()) placeholder else chosen.joinToString { it.title },
                    onClick = { if (onlyOne == null) tools.show() else field.onChange(listOf(onlyOne.value)) },
                    subtitle = if (chosen.size > 1) "${chosen.size} chosen" else chosen.firstOrNull()?.subtitle,
                    error = field.error != null, placeholder = chosen.isEmpty(),
                )
            },
        ) { tools ->
            PickSheet(
                sheetTitle, tools.hide, addLabel, addForm,
                onAdded = { field.value = field.value + it }, backToList = true,
                // As much room above "Done" as above the dashed row over it.
                bottom = { PrimaryButton("Done", tools.hide, Modifier.fillMaxWidth().padding(top = WySize.AddGap), size = ButtonSize.Block) },
            ) {
                ChoiceRows(choices, searchHint) { c ->
                    SheetRow(c, c.value in field.value, multiple = true) {
                        field.value = if (c.value in field.value) field.value - c.value else field.value + c.value
                    }
                }
            }
        }
    }
}

/**
 * Label + pick button + sheet, bound to a form field. The open/close state is owned here
 * through [Overlay], so the screen never has to hold it.
 */
@Composable
fun <T> SelectField(
    field: Field<T>,
    label: String?,
    sheetTitle: String,
    choices: List<Choice<T>>,
    modifier: Modifier = Modifier,
    placeholder: String = "Choose",
    height: Dp = 56.dp,
    showPicture: Boolean = true,
    addLabel: String? = null,
    addForm: (@Composable (onAdded: (T) -> Unit) -> Unit)? = null,
    searchHint: String = "Search name or phone",
    footer: String? = null,
    hint: String? = null,
    display: (Choice<T>) -> Pair<String, String?> = { it.title to it.subtitle },
    /** The choice is fixed (made on another screen): no sheet opens, a lock shows. */
    locked: Boolean = false,
) {
    val chosen = choices.firstOrNull { it.value == field.value }
    LabeledField(label, modifier, field.error, hint, field.required) {
        Overlay(
            trigger = { tools ->
                val (title, sub) = chosen?.let(display) ?: (placeholder to null)
                PickButton(
                    title, if (locked) ({}) else tools.show, subtitle = sub, height = height, error = field.error != null,
                    placeholder = chosen == null, locked = locked,
                    leading = if (showPicture && chosen?.tone != null) ({ ChoicePicture(chosen) }) else null,
                )
            },
        ) { tools ->
            ChoiceSheet(sheetTitle, choices, field.value, field.onChange, tools.hide, searchHint, addLabel, addForm, footer)
        }
    }
}
