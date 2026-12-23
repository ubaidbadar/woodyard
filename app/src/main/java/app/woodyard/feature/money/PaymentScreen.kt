package app.woodyard.feature.money

import app.woodyard.ui.theme.Wy
import app.woodyard.ui.components.MoneyInput
import app.woodyard.data.WagesDraft
import app.woodyard.ui.components.ScrollRow
import app.woodyard.ui.theme.WySize
import app.woodyard.app.LocalAccess
import app.woodyard.ui.components.SkeletonScreen
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.tr
import app.woodyard.app.useRepo
import app.woodyard.data.PaymentDraft
import app.woodyard.data.model.PayMethod
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.owedByMe
import app.woodyard.data.useLive
import app.woodyard.feature.common.SlipPhotoButton
import app.woodyard.feature.common.asChoices
import app.woodyard.navigation.LocalRouter
import app.woodyard.ui.components.BigAmountInput
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.DateField
import app.woodyard.ui.components.FieldLabel
import app.woodyard.ui.components.InfoRow
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.SelectField
import app.woodyard.ui.components.SwitchRow
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormErrorNotice
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.schema
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt
import java.time.LocalDate

/** Bottom bar used by every money form: grey note on the left, Save on the right. */
@Composable
internal fun FormScope.MoneySaveBar(note: String) {
    SaveBar {
        Text(if (error != null) "Fill the red fields" else note, Modifier.weight(1f), style = WyType.Muted)
        PrimaryButton("Save", submit, loading = loading)
    }
}

/**
 * Money in or out with anyone. With [advance] it opens as "Give advance" (labourers, workshops):
 * the switch starts on and a note explains when the advance is cut.
 */
@Composable
fun PaymentScreen(personId: String?, moneyIn: Boolean, advance: Boolean = false) {
    val repo = useRepo()
    val router = LocalRouter.current
    // Wait for the list once, so the form starts with the right defaults (advance switch, names).
    val all = useLive { repo.people() }.data ?: return SkeletonScreen(if (advance) "Give advance" else "Payment")
    // Staff limited to some cities choose from those; a person opened from their page always shows.
    val people = LocalAccess.current.visible(all).let { v -> v + all.filter { it.id == personId && it !in v } }
    Form(
        defaultValues = mapOf(
            "moneyIn" to moneyIn, "personId" to (personId ?: ""), "amount" to "",
            "method" to PayMethod.Cash, // Advance is on only from "Give advance". A plain payment must never turn into advance by itself.
            "isAdvance" to advance,
            "date" to LocalDate.now(),
            "photos" to emptyList<String>(),
        ),
        schema = schema {
            required("personId", "Choose who it is")
            positive("amount", "Type how much you are giving.")
        },
        onSubmit = {
            repo.savePayment(
                PaymentDraft(
                    personId = data.string("personId"), moneyIn = data.bool("moneyIn"), amount = data.number("amount").toLong(),
                    method = data.get("method"), isAdvance = !data.bool("moneyIn") && data.bool("isAdvance"),
                    linkTo = null, photos = data.get("photos"), date = data.get("date"),
                ),
            )
            router.back()
        },
    ) {
        val isIn = watch<Boolean>("moneyIn")
        Screen(
            top = { TopBar(if (advance) "Give advance" else "Payment") },
            bottom = { MoneySaveBar(savedFor(watch("date"))) },
            spacing = if (advance) 12.dp else 14.dp,
        ) {
            FormErrorNotice()
            val inOut = register<Boolean>("moneyIn")
            SegmentedTabs(listOf(true to "Money in", false to "Money out"), inOut.value, inOut.onChange)
            Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap), verticalAlignment = Alignment.Top) {
                SelectField(
                    register<String>("personId"), if (isIn) "Take from" else "Give to", if (isIn) "Take from" else "Give to",
                    people.asChoices { "${it.type.label} · ${it.place}" }, Modifier.weight(1f),
                )
                DateField(register("date"), Modifier.width(96.dp))
            }
            BigAmountInput(register("amount"))
            MethodChips()
            if (!isIn) {
                val adv = register<Boolean>("isAdvance")
                SwitchRow("This is advance", adv.value, adv.onChange)
            }
            AdvanceNote(people, advance)
            SlipPhotoButton(register("photos"), label = if (advance) "Add photo" else "Add receipt photo")
        }
    }
}

/** Says the day before saving, so a wrong date is seen in time. */
private fun savedFor(date: LocalDate) =
    if (date == LocalDate.now()) "Saved for today" else tr("Saved for {date}").replace("{date}", Fmt.date(date))

@Composable
private fun FormScope.MethodChips() {
    val method = register<PayMethod>("method")
    Column(verticalArrangement = Arrangement.spacedBy(WySize.LabelGap)) {
        FieldLabel("Paid by")
        ScrollRow {
            PayMethod.entries.forEach { m -> Chip(m.label, method.value == m, { method.value = m }) }
        }
    }
}

/** "Advance with them: Rs 37,737 → Rs 137,737", live while typing. */
@Composable
private fun FormScope.AdvanceNote(people: List<Person>, big: Boolean) {
    val id = watch<String>("personId")
    val p = people.firstOrNull { it.id == id } ?: return
    val v = form.read("moneyIn", "isAdvance", "amount")
    if (v.bool("moneyIn") || !v.bool("isAdvance")) return
    val after = p.advanceLeft + v.number("amount").toLong()
    if (big) Notice(
        "Cut from ${if (p.type == PersonType.Labourer) "his wages" else "their bills"} later",
        "${p.name} now has ${Fmt.rs(p.advanceLeft)} advance. After this it will be ${Fmt.rs(after)}.",
        NoticeKind.Info,
    ) else Text("Advance with them: ${Fmt.rs(p.advanceLeft)} → ${Fmt.rs(after)}", style = WyType.Muted)
}

// ---------- Pay wages ----------

/** Pay a labourer: part from the advance he already has, the rest in cash. */
@Composable
fun PayWagesScreen(personId: String) {
    val repo = useRepo()
    val router = LocalRouter.current
    val labourers = useLive { repo.people() }.data?.filter { it.type == PersonType.Labourer } ?: return SkeletonScreen("Pay wages")
    val start = labourers.firstOrNull { it.id == personId }
    Form(
        defaultValues = mapOf(
            "personId" to personId, "useAdvance" to true,
            // His balance already has the advance taken off, so cash = what we still owe him;
            // "cut from advance" only marks that much of his wages as settled by the advance.
            "fromAdvance" to (start?.let { minOf(it.wagesDue, it.advanceLeft).coerceAtLeast(0).toString() } ?: ""),
            "cash" to (start?.let { it.owedByMe.toString() } ?: ""),
        ),
        schema = schema {
            rule("cash") { v -> "Type how much you are paying.".takeIf { v.number("cash") + (if (v.bool("useAdvance")) v.number("fromAdvance") else 0.0) <= 0 } }
        },
        onSubmit = {
            val fromAdvance = if (data.bool("useAdvance")) data.number("fromAdvance").toLong() else 0
            repo.payWages(WagesDraft(data.string("personId"), fromAdvance, data.number("cash").toLong()))
            router.back()
        },
    ) {
        val p = labourers.firstOrNull { it.id == watch<String>("personId") }
        Screen(top = { TopBar("Pay wages") }, bottom = { MoneySaveBar("Saved in his ledger") }, spacing = 12.dp) {
            FormErrorNotice()
            SelectField(
                register<String>("personId"), "Labourer", "Labourer",
                labourers.asChoices { "You owe ${Fmt.rs(it.owedByMe)} · Advance left ${Fmt.rs(it.advanceLeft)}" },
            )
            if (p != null) {
                Card(padding = PaddingValues(14.dp), spacing = 10.dp) {
                    InfoRow("Wages not settled", Fmt.rs(p.wagesDue))
                    InfoRow("Advance he has", Fmt.rs(p.advanceLeft), valueColor = Wy.Primary700)
                    InfoRow("You owe him", Fmt.rs(p.owedByMe), bold = true)
                }
                val use = register<Boolean>("useAdvance")
                SwitchRow("Cut from advance", use.value, use.onChange, subtitle = "Use his advance to pay the wages")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (use.value) MoneyInput(register("fromAdvance"), "Cut from advance", Modifier.weight(1f))
                    MoneyInput(register("cash"), "Pay in cash", Modifier.weight(1f))
                }
                AfterWages(p)
            }
        }
    }
}

/** What is left after paying, live while typing. On its own, so typing redraws only this card. */
@Composable
private fun FormScope.AfterWages(p: Person) {
    val v = form.read("useAdvance", "fromAdvance", "cash")
    val cut = if (v.bool("useAdvance")) v.number("fromAdvance").toLong() else 0
    val cash = v.number("cash").toLong()
    Card(padding = PaddingValues(14.dp), spacing = 8.dp) {
        InfoRow("You will owe him", Fmt.rs((p.owedByMe - cash).coerceAtLeast(0)), bold = true)
        InfoRow("Advance left after this", Fmt.rs(p.advanceLeft - cut), valueColor = Wy.Primary700, bold = true)
    }
}
