package app.woodyard.feature.records

import app.woodyard.ui.theme.WySize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.useRepo
import app.woodyard.data.useLive
import app.woodyard.navigation.LocalRouter
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.DangerButton
import app.woodyard.ui.components.FieldLabel
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.form.Form
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt

private val reasons = listOf("Entered twice", "Wrong amount", "Wrong person", "Other")

/**
 * "Cancel this entry?" Entries are never deleted: the entry stays as Cancelled and
 * stock and balances go back. Shown as a sheet over the screen it was opened from.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CancelEntrySheet(entryId: String) {
    val repo = useRepo()
    val router = LocalRouter.current
    val entry = useLive(entryId) { repo.entry(entryId) }.data
    Sheet("Cancel this entry?", router::back, closeButton = false, gap = 14.dp) {
        val what = entry?.let { "${it.title}${if (it.amount != 0L) " · " + Fmt.rs(it.amount) else ""}. " }.orEmpty()
        Text(what + "The entry stays in the book as Cancelled. Stock and balances go back as before.", style = WyType.BodyLabel)
        Form(
            defaultValues = mapOf("reason" to reasons.first(), "note" to ""),
            onSubmit = {
                val note = data.string("note")
                repo.cancelEntry(entryId, data.string("reason") + if (note.isNotBlank()) " · $note" else "")
                router.back()
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val reason = register<String>("reason")
                Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
                    FieldLabel("Why are you cancelling?")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        reasons.forEach { r -> Chip(r, reason.value == r, { reason.value = r }) }
                    }
                }
                TextInput(register("note"), "Note (optional)")
                error?.let { Text(it, style = ts(13, 600, Wy.MoneyOut)) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlineButton("Keep entry", router::back, Modifier.weight(1f))
                    DangerButton(if (loading) "Cancelling…" else "Cancel entry", submit, Modifier.weight(1f), filled = true)
                }
                Text("Owners and managers can cancel. Assistants can only ask.", style = WyType.Muted)
            }
        }
    }
}

