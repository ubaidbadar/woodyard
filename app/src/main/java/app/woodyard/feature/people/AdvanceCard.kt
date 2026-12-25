package app.woodyard.feature.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.ui.components.Figure
import app.woodyard.ui.components.ProgressTrack
import app.woodyard.ui.components.SummaryCard
import app.woodyard.ui.theme.Wy
import app.woodyard.util.Fmt

/** A workshop's advance, the same on its own page and on its ledger: what is left, a bar, and what was given and used. */
@Composable
internal fun AdvanceCard(w: Person) {
    val visible = can(Permission.SeeAdvance)
    val youOwe = visible && w.balance < 0
    SummaryCard(
        if (youOwe) "You owe" else "Advance left", money(Permission.SeeAdvance, Fmt.rs(w.balance)),
        color = if (youOwe) Wy.MoneyOut else Wy.Primary700,
    ) {
        if (!visible) return@SummaryCard
        ProgressTrack(if (w.advanceGiven > 0) w.balance.toFloat() / w.advanceGiven else 0f)
        // What the workshop had, or was owed, before the app. With it the figures add up to what is left.
        val earlier = w.balance - w.advanceLeft
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Figure("Advance given", Fmt.rs(w.advanceGiven), Modifier.weight(1f))
            Figure("Used in bills", Fmt.rs(w.advanceUsed), Modifier.weight(1f))
            if (earlier != 0L) Figure("Earlier balance", Fmt.rsMinus(earlier), Modifier.weight(1f))
        }
    }
}
