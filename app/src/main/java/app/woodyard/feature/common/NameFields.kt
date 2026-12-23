package app.woodyard.feature.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import app.woodyard.app.AppLanguage
import app.woodyard.data.Names
import app.woodyard.data.completeCity
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormValues
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType

/** The two form values of a name; [names] reads them back. */
internal fun nameValues(names: Names = Names()) = mapOf("name" to names.en, "urdu" to names.ur)
internal fun FormValues.names() = Names(string("name"), string("urdu"))
internal fun FormScope.setNames(names: Names) { setValue("name", names.en); setValue("urdu", names.ur) }

/**
 * A name in English, in Urdu or in both: "Workshop name" or "City name". The box of the chosen language comes first.
 * [known] fills in the other name of a well-known city when the cursor leaves a box.
 */
@Composable
internal fun FormScope.NameFields(label: String, first: Modifier = Modifier, known: Boolean = false, trailing: (@Composable () -> Unit)? = null) {
    val keys = if (AppLanguage.urdu) listOf("urdu", "name") else listOf("name", "urdu")
    fun complete() {
        val typed = Names(watch<String>("name"), watch<String>("urdu"))
        completeCity(typed).let { if (it != typed) setNames(it) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        Column(verticalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
            keys.forEachIndexed { i, key ->
                TextInput(
                    watch<String>(key), { setValue(key, it); errors.remove("name") },
                    (if (i == 0) first else Modifier).then(if (known) Modifier.onFocusChanged { if (!it.hasFocus) complete() } else Modifier),
                    label = "$label (${if (key == "name") "English" else "Urdu"})",
                    error = errors["name"].takeIf { i == 0 }, trailing = trailing.takeIf { i == 0 },
                )
            }
        }
        Text("One is enough. With both, each language shows its own.", style = WyType.Caption)
    }
}
