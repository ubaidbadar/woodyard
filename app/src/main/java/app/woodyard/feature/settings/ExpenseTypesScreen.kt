package app.woodyard.feature.settings

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.woodyard.app.useRepo
import app.woodyard.data.model.ExpenseType
import app.woodyard.data.useLive
import app.woodyard.feature.common.iconPath
import app.woodyard.platform.NastaliqUrdu
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.Switch
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.card
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Expense types: drag to reorder, switch off to hide. Past entries keep their type. */
@Composable
fun ExpenseTypesScreen() {
    val repo = useRepo()
    Screen(
        top = { TopBar("Expense types") },
        bottom = {
            SaveBar {
                Text("Add a type you need", Modifier.weight(1f), style = WyType.Muted)
                Overlay(trigger = { PrimaryButton("+ New type", it.show) }) { tools -> NewTypeSheet(tools.hide) }
            }
        },
        contentPadding = PaddingValues(16.dp),
        spacing = 16.dp,
    ) {
        Text(
            "Drag to change the order. Turn off a type to hide it. Past entries are never lost.",
            style = WyType.Muted.copy(lineHeight = 1.5.em),
        )
        QueryView(useLive { repo.expenseTypes() }) { DragList(it) }
    }
}

/**
 * The list keeps its own order while a row is dragged by its grip, and saves the new
 * order once when the finger lifts (one write, not one per move).
 */
@Composable
private fun DragList(types: List<ExpenseType>) {
    val repo = useRepo()
    val scope = rememberCoroutineScope()
    var order by remember(types) { mutableStateOf(types) }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var rowPx by remember { mutableIntStateOf(1) }

    fun move(dy: Float) {
        val id = dragId ?: return
        dragY += dy
        val i = order.indexOfFirst { it.id == id }
        val to = when {
            dragY > rowPx / 2f && i < order.lastIndex -> i + 1
            dragY < -rowPx / 2f && i > 0 -> i - 1
            else -> return
        }
        order = order.toMutableList().apply { add(to, removeAt(i)) }
        dragY -= (to - i) * rowPx
    }

    Card {
        order.forEachIndexed { i, t ->
            val dragging = t.id == dragId
            Box(
                Modifier
                    .onSizeChanged { rowPx = it.height }
                    .zIndex(if (dragging) 1f else 0f)
                    .then(if (dragging) Modifier.offset { IntOffset(0, dragY.roundToInt()) }.card(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)) else Modifier),
            ) {
                TypeRow(
                    t, last = i == order.lastIndex || dragging,
                    grip = Modifier.pointerInput(t.id) {
                        detectDragGestures(
                            onDragStart = { dragId = t.id; dragY = 0f },
                            onDragEnd = { dragId = null; dragY = 0f; scope.launch { repo.orderExpenseTypes(order.map { it.id }) } },
                            onDragCancel = { dragId = null; dragY = 0f },
                        ) { change, amount -> change.consume(); move(amount.y) }
                    },
                )
            }
        }
    }
}

@Composable
private fun TypeRow(t: ExpenseType, last: Boolean, grip: Modifier) {
    val repo = useRepo()
    val scope = rememberCoroutineScope()
    ListRow(
        t.name, subtitle = null, last = last, titleStyle = ts(14, 600),
        leading = {
            Box(grip.padding(vertical = 8.dp)) { WyIcon(WyIcons.Grip, 20.dp, Color(0xFF667085)) }
            IconCircle(t.iconPath(), Tones.Off.copy(fg = Wy.Label), 38.dp)
        },
        subtitleContent = { if (t.urdu.isNotBlank()) Text(t.urdu, style = WyType.Muted.copy(fontFamily = NastaliqUrdu, lineHeight = 22.sp)) },
        trailing = { Switch(t.shown, { on -> scope.launch { repo.setExpenseTypeShown(t.id, on) } }) },
    )
}

@Composable
private fun NewTypeSheet(onClose: () -> Unit) {
    val repo = useRepo()
    Sheet("New expense type", onClose) {
        Form(
            defaultValues = mapOf("name" to "", "urdu" to ""),
            schema = schema { required("name", "Type a name, like Diesel.") },
            onSubmit = { repo.addExpenseType(data.string("name"), data.string("urdu")); onClose() },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextInput(register("name"), "Name", placeholder = "Diesel")
                TextInput(register("urdu"), "Name in Urdu (optional)", placeholder = "ڈیزل")
                PrimaryButton("Add type", submit, Modifier.fillMaxWidth(), ButtonSize.Block, loading = loading)
            }
        }
    }
}
