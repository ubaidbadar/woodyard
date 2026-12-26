package app.woodyard.feature.warehouse

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import app.woodyard.app.can
import app.woodyard.app.useRepo
import app.woodyard.data.model.Permission
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Role
import app.woodyard.data.useLive
import app.woodyard.feature.people.QuickPersonForm
import app.woodyard.ui.components.Choice
import app.woodyard.ui.components.SelectField
import app.woodyard.ui.form.Field
import app.woodyard.ui.theme.Tones

/** Who looks after a warehouse: staff or a labourer, saved by name. Left empty, it is the owner. */
@Composable
internal fun InChargeField(field: Field<String>, modifier: Modifier = Modifier, height: Dp = 56.dp) {
    val repo = useRepo()
    val staff = useLive { repo.staff() }.data.orEmpty().filter { it.role != Role.Owner }
        .map { Choice(it.name, it.name, it.role.label, tone = Tones.Off) }
    val labourers = useLive { repo.people() }.data.orEmpty().filter { PersonType.Labourer in it.types }
        .map { Choice(it.name, it.name, PersonType.Labourer.label, tone = Tones.Labour) }
    val known = (staff + labourers).distinctBy { it.value }
    // Someone who has left stays readable on the warehouse they were chosen for.
    val gone = field.value.takeIf { name -> name.isNotBlank() && known.none { it.value == name } }?.let { Choice(it, it, tone = Tones.Off) }
    val owner = Choice("", "You (owner)", tone = Tones.Off)
    SelectField(
        field, "In charge", "In charge", listOf(owner) + known + listOfNotNull(gone), modifier, height = height,
        addLabel = "New labourer".takeIf { can(Permission.EditPeople) }, addForm = { choose -> QuickPersonForm(PersonType.Labourer) { choose(it.name) } },
    )
}
