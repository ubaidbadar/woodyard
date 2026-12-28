package app.woodyard.feature.money

import app.woodyard.ui.components.SkeletonFormCards
import app.woodyard.ui.components.SkeletonSummary
import app.woodyard.ui.components.SkeletonTabs
import app.woodyard.ui.components.SkeletonHeading
import app.woodyard.ui.components.SumTotal
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.FormCard
import app.woodyard.ui.form.BarTotal
import app.woodyard.ui.overlay.PickMenu
import app.woodyard.ui.form.FormSaveBar
import app.woodyard.feature.common.PhotosField
import app.woodyard.ui.components.requestAfterSheet
import app.woodyard.ui.components.Rows
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.woodyard.app.Access
import app.woodyard.app.LocalAccess
import app.woodyard.app.can
import app.woodyard.app.tr
import app.woodyard.app.useRepo
import app.woodyard.data.PaymentDraft
import app.woodyard.data.Postings
import app.woodyard.data.asPayment
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.WagesDraft
import app.woodyard.data.model.PayMethod
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.readyNow
import app.woodyard.data.model.owedByMe
import app.woodyard.data.model.weOweMore
import app.woodyard.data.useLive
import app.woodyard.feature.common.asChoices
import app.woodyard.feature.common.balancePermission
import app.woodyard.feature.people.QuickPersonForm
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.BigAmountCard
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.ChoiceSheet
import app.woodyard.ui.components.EndIconButton
import app.woodyard.ui.components.InfoRow
import app.woodyard.ui.components.LinkText
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.SelectField
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.TabsCard
import app.woodyard.ui.components.SkeletonScreen
import app.woodyard.ui.components.SwitchRow
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.TopBarDate
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.schema
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.LocalDate

/** The three tabs. A plain payment never turns into an advance by itself. */
private enum class PayKind(val label: String) { In("Money in"), Out("Money out"), Advance("Advance") }

private val advanceTypes = setOf(PersonType.Workshop, PersonType.Labourer)

/** How many people wait on the page; everyone else is behind "+". */
private const val SUGGESTED = 3

/** Money in, money out or an advance: who, how much ([amount] is typed already when it is known), save. The balance after it shows beside the button. */
@Composable
fun PaymentScreen(personId: String?, moneyIn: Boolean, advance: Boolean = false, amount: Long = 0) = PaymentPage(personId, moneyIn, advance, amount, old = null)

/** The same page for a payment that is already saved, with what was typed then. */
@Composable
fun EditPaymentScreen(entryId: String) {
    val repo = useRepo()
    val router = LocalRouter.current
    val entry = useLive(entryId) { repo.entry(entryId) }.data ?: return PaymentSkeleton("Edit payment")
    // Changed or cancelled: this entry is closed, so the page is too.
    val open = entry.status != EntryStatus.Cancelled
    LaunchedEffect(open) { if (!open) router.back() }
    val old = remember { entry.asPayment() }
    PaymentPage(old.personId, old.moneyIn, old.isAdvance, old.amount, old)
}

@Composable
private fun PaymentPage(personId: String?, moneyIn: Boolean, advance: Boolean, amount: Long, old: PaymentDraft?) {
    val repo = useRepo()
    val router = LocalRouter.current
    val access = LocalAccess.current
    val title = if (old == null) "Payment" else "Edit payment"
    val saved = useLive { repo.people() }.data ?: return PaymentSkeleton(title)
    // The balances without the payment that is being changed, so the one after it is right.
    val all = remember(saved, old) { if (old == null) saved else saved.map { if (it.id == old.personId) Postings.without(old, it) else it } }
    // Staff limited to some cities choose from those; a person opened from their page always shows.
    val people = access.visible(all).let { v -> v + all.filter { it.id == personId && it !in v } }
    Form(
        defaultValues = mapOf(
            "kind" to if (advance) PayKind.Advance else if (moneyIn) PayKind.In else PayKind.Out,
            "personId" to (personId ?: ""), "amount" to amount.takeIf { it > 0 }?.toString().orEmpty(), "method" to (old?.method ?: PayMethod.Cash),
            "date" to (old?.date ?: LocalDate.now()), "photos" to emptyList<String>(),
            // The balance beside the button while it saves: the person's own balance already moves then.
            "shown" to null,
        ),
        schema = schema {
            required("personId", "Choose who it is")
            positive("amount", "Type the amount")
        },
        onSubmit = {
            val kind = data.get<PayKind>("kind")
            val amount = data.number("amount").toLong()
            val method = data.get<PayMethod>("method")
            // Read before saving: afterwards the balance already has this payment in it.
            val person = people.firstOrNull { it.id == data.string("personId") }
            val left = person?.takeIf { access.can(it.balancePermission) }?.after(kind, amount)
            setValue("shown", left)
            val entry = try { repo.savePayment(
                PaymentDraft(
                    personId = data.string("personId"), moneyIn = kind == PayKind.In, amount = amount, method = method,
                    isAdvance = kind == PayKind.Advance, linkTo = old?.linkTo, photos = data.get("photos"), date = data.get("date"), changes = old?.changes,
                ),
            ) } catch (e: Throwable) { setValue("shown", null); throw e }
            // A changed payment closes its page by itself, back to where it was opened.
            if (old == null) router.replace(
                Route.Saved(
                    body = "The balance is updated.",
                    rows = listOfNotNull(
                        kind.label to person?.name.orEmpty(),
                        "Amount" to Fmt.rs(amount),
                        "Paid by" to tr(method.label),
                        "Date" to Fmt.date(data.get("date")),
                        left?.let { it.label to if (it.amount == 0L) tr("Nothing due") else Fmt.rs(it.amount) },
                    ),
                    entryId = entry.id,
                    again = "Add another payment" to if (kind == PayKind.Advance) Route.GiveAdvance(null) else Route.Payment(null, kind == PayKind.In),
                ),
            )
        },
    ) {
        val kind = register<PayKind>("kind")
        val amountFocus = remember { FocusRequester() }
        Screen(
            top = { TopBar(title) { TopBarDate(register("date")) } },
            bottom = { FormSaveBar { AfterAndSave(people, Modifier.weight(1f)) } },
        ) {
            Who(people, kind.value, amountFocus) {
                // Another kind of payment is with someone else, unless this page was opened for one person.
                if (it != kind.value && personId == null) setValue("personId", "")
                kind.value = it
            }
            BigAmountCard(register("amount"), amountFocus) {
                Method()
                Spacer(Modifier.weight(1f))
                AllOfIt(people)
            }
            FormCard { PhotosField("Receipt photo", "Add receipt photo") }
            old?.changes?.let { id -> LinkText("Cancel this entry", { router.push(Route.CancelEntry(id)) }, color = Wy.MoneyOut) }
        }
    }
}

// ---------- Who ----------

/** Money in, money out or an advance, and under it three likely people as rows. Once one is chosen only that row stays, and a tap on it changes the person. */
@Composable
private fun FormScope.Who(people: List<Person>, kind: PayKind, amountFocus: FocusRequester, onKind: (PayKind) -> Unit) {
    val field = register<String>("personId")
    var picked by remember { mutableIntStateOf(0) }
    LaunchedEffect(picked) {
        if (picked > 0) amountFocus.requestAfterSheet()
    }
    val pick: (String) -> Unit = { field.value = it; picked++ }
    val chosen = people.firstOrNull { it.id == field.value }
    Column(verticalArrangement = Arrangement.spacedBy(WySize.CardGap)) {
        SectionHeader(when (kind) { PayKind.In -> "Who gave you money?"; PayKind.Out -> "Who are you paying?"; PayKind.Advance -> "Who gets the advance?" }, end = {
            Everyone(people, kind, field.value, pick) { EndIconButton(WyIcons.Plus, "Choose a person", it) }
        })
        TabsCard(PayKind.entries.map { it to it.label }, kind, onKind) {
            when {
                chosen != null -> Everyone(people, kind, field.value, pick) { open ->
                    PersonLine(chosen, kind, last = true, onClick = open) { WyIcon(WyIcons.ChevronDown, 18.dp, Wy.Muted) }
                }
                // Just added: on the way into the list.
                field.value.isNotEmpty() -> SkeletonList(1, Modifier.padding(WySize.RowPadding), inCard = false)
                else -> {
                    val likely = remember(people, kind) { people.likely(kind) }
                    if (likely.isEmpty()) Everyone(people, kind, field.value, pick) { open ->
                        ListRow("Nobody added yet", subtitle = "Tap to add a person", last = true, onClick = open)
                    } else Rows(likely, { it.id }) { p, last -> PersonLine(p, kind, last, onClick = { pick(p.id) }) }
                }
            }
        }
    }
}

@Composable
private fun PersonLine(p: Person, kind: PayKind, last: Boolean, onClick: (() -> Unit)? = null, trailing: (@Composable RowScope.() -> Unit)? = null) {
    val due = p.dueLine(kind, LocalAccess.current)
    ListRow(
        p.name, last = last, onClick = onClick, trailing = trailing,
        leading = { Avatar(Fmt.initials(p.name), p.type.tone) },
        subtitleContent = {
            Text(due?.first ?: "${tr(p.type.label)} · ${p.place}", style = ts(13, 600, due?.second ?: Wy.Muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
    )
}

/** Everyone in one list with a search, and "New person" at its end. */
@Composable
private fun Everyone(people: List<Person>, kind: PayKind, selected: String, onPick: (String) -> Unit, trigger: @Composable (open: () -> Unit) -> Unit) {
    val access = LocalAccess.current
    Overlay(trigger = { trigger(it.show) }) { tools ->
        ChoiceSheet(
            "Choose a person",
            people.likelyFirst(kind).asChoices { p -> listOfNotNull(tr(p.type.label), p.place.ifBlank { null }, p.dueLine(kind, access)?.first).joinToString(" · ") },
            selected.ifEmpty { null }, onPick, tools.hide,
            addLabel = "New person".takeIf { access.can(Permission.EditPeople) },
            addForm = { choose -> NewPerson(kind) { choose(it.id) } },
        )
    }
}

@Composable
private fun NewPerson(kind: PayKind, onAdded: (Person) -> Unit) {
    val types = when (kind) {
        PayKind.In -> listOf(PersonType.Buyer, PersonType.Workshop, PersonType.Other)
        PayKind.Out -> listOf(PersonType.Workshop, PersonType.Labourer, PersonType.Other)
        PayKind.Advance -> listOf(PersonType.Workshop, PersonType.Labourer)
    }
    var type by remember { mutableStateOf(types.first()) }
    Column(verticalArrangement = Arrangement.spacedBy(WySize.FormGap)) {
        SegmentedTabs(types.map { it to it.label }, type, { type = it })
        key(type) { QuickPersonForm(type, onAdded) }
    }
}

private fun Person.owesMe(): Long = when (type) {
    PersonType.Workshop, PersonType.Buyer -> balance.coerceAtLeast(0)
    else -> (-readyNow).coerceAtLeast(0)
}

/** What "All" fills in: everything they owe for money in, everything we owe them for money out. */
private fun Person.due(kind: PayKind): Long = when (kind) {
    PayKind.In -> owesMe()
    PayKind.Out -> owedByMe
    PayKind.Advance -> 0
}

/** People with the most due first; for an advance the workshops and labourers who usually get one. */
private fun List<Person>.likelyFirst(kind: PayKind): List<Person> = when (kind) {
    // A workshop's advance is money it holds, not a bill waiting to be paid.
    PayKind.In -> sortedWith(compareByDescending<Person> { if (it.type == PersonType.Workshop) 0L else it.owesMe() }.thenByDescending { it.type == PersonType.Buyer })
    PayKind.Out -> sortedByDescending { it.owedByMe }
    PayKind.Advance -> sortedWith(compareByDescending<Person> { it.type in advanceTypes }.thenByDescending { it.advanceGiven })
}

private fun List<Person>.likely(kind: PayKind) =
    (if (kind == PayKind.Advance) filter { it.type in advanceTypes } else this).likelyFirst(kind).take(SUGGESTED)

/** "Owes you Rs 303,600" and its colour; null when this login may not see balances. */
private fun Person.dueLine(kind: PayKind, access: Access): Pair<String, Color>? {
    if (!access.can(balancePermission)) return null
    val advance = if (kind == PayKind.Advance || type == PersonType.Workshop) advanceLeft else 0
    return when {
        advance > 0 -> "${tr("Advance left")} ${Fmt.rs(advance)}" to Wy.Primary700
        owedByMe > 0 -> "${tr("You owe")} ${Fmt.rs(owedByMe)}" to Wy.MoneyOut
        owesMe() > 0 && type != PersonType.Workshop -> "${tr("Owes you")} ${Fmt.rs(owesMe())}" to Wy.MoneyIn
        else -> tr(if (kind == PayKind.Advance) "No advance" else "Nothing due") to Wy.Muted
    }
}

/** What is left between us after this payment. [amount] 0 = nothing due. */
private class After(val label: String, val amount: Long)

private fun Person.after(kind: PayKind, amount: Long): After {
    if (kind == PayKind.Advance) {
        val left = advanceLeft + amount
        return if (left < 0) After("You will owe", -left) else After("Advance after this", left)
    }
    val next = copy(balance = balance + if (kind == PayKind.In) weOweMore(amount) else -weOweMore(amount))
    return when {
        next.owedByMe > 0 -> After("You will owe", next.owedByMe)
        type == PersonType.Workshop && next.balance > 0 -> After("Advance after this", next.balance)
        next.owesMe() > 0 -> After(if (owesMe() > 0) "Will still owe you" else "Will owe you", next.owesMe())
        else -> After("After this", 0)
    }
}

// ---------- How much ----------

/** "Cash": nearly always right, so it is a text button under the amount. */
@Composable
private fun FormScope.Method() {
    val method = register<PayMethod>("method")
    // Its words, not its empty edge, line up with the amount above.
    PickMenu("Paid by", PayMethod.entries.map { it to it.label }, method.value, method.onChange, Modifier.offset(x = (-6).dp), start = true)
}

/** "All Rs 303,600" types the whole amount due. */
@Composable
private fun FormScope.AllOfIt(people: List<Person>) {
    val v = form.read("personId", "kind", "amount")
    val p = people.firstOrNull { it.id == v.string("personId") } ?: return
    val due = p.due(v.get("kind"))
    if (due <= 0 || due == v.number("amount").toLong() || !can(p.balancePermission)) return
    LinkText("${tr("All")} ${Fmt.rs(due)}", { setValue("amount", due.toString()) })
}

/** The balance after this payment, live while typing, and the one button, which says what is missing. */
@Composable
private fun FormScope.AfterAndSave(people: List<Person>, button: Modifier) {
    val v = form.read("personId", "kind", "amount")
    val person = people.firstOrNull { it.id == v.string("personId") }
    val amount = v.number("amount").toLong()
    if (person != null && can(person.balancePermission)) {
        val after = watch<After?>("shown") ?: person.after(v.get("kind"), amount)
        BarTotal(after.label, if (after.amount == 0L) "Nothing due" else Fmt.rs(after.amount))
    }
    val label = if (v.string("personId").isEmpty()) "Choose a person" else if (amount <= 0) "Type the amount" else "Save"
    PrimaryButton(label, submit, button, enabled = label == "Save", loading = loading)
}

// ---------- Pay wages ----------

/** Pay a labourer: part from the advance he already has, the rest in cash. */
@Composable
fun PayWagesScreen(personId: String) {
    val repo = useRepo()
    val router = LocalRouter.current
    val labourers = useLive { repo.people() }.data?.filter { it.type == PersonType.Labourer } ?: return SkeletonScreen("Pay wages", save = true) { SkeletonFormCards(1, 2) }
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
            required("personId", "Choose a labourer")
            rule("cash") { v -> "Type the amount".takeIf { v.number("cash") + (if (v.bool("useAdvance")) v.number("fromAdvance") else 0.0) <= 0 } }
        },
        onSubmit = {
            val fromAdvance = if (data.bool("useAdvance")) data.number("fromAdvance").toLong() else 0
            val cash = data.number("cash").toLong()
            val entry = repo.payWages(WagesDraft(data.string("personId"), fromAdvance, cash))
            router.replace(
                Route.Saved(
                    body = "The balance is updated.",
                    rows = listOfNotNull(
                        "Wages paid" to labourers.firstOrNull { it.id == data.string("personId") }?.name.orEmpty(),
                        "Pay in cash" to Fmt.rs(cash),
                        ("Cut from advance" to Fmt.rs(fromAdvance)).takeIf { fromAdvance > 0 },
                    ),
                    entryId = entry.id,
                ),
            )
        },
    ) {
        val p = labourers.firstOrNull { it.id == watch<String>("personId") }
        Screen(top = { TopBar("Pay wages") }, bottom = { FormSaveBar { WagesAndSave(p, Modifier.weight(1f)) } }) {
            FormCard { SelectField(
                register<String>("personId"), "Labourer", "Labourer",
                labourers.asChoices { "You owe ${Fmt.rs(it.owedByMe)} · Advance left ${Fmt.rs(it.advanceLeft)}" },
            ) }
            // Someone else: what he is owed takes the place of the last one's.
            var filled by remember { mutableStateOf(personId) }
            LaunchedEffect(p?.id) {
                if (p == null || p.id == filled) return@LaunchedEffect
                filled = p.id
                setValue("fromAdvance", minOf(p.wagesDue, p.advanceLeft).coerceAtLeast(0).toString())
                setValue("cash", p.owedByMe.toString())
            }
            if (p != null) {
                Card(padding = WySize.PagePadding, spacing = 10.dp) {
                    InfoRow("Wages not settled", Fmt.rs(p.wagesDue))
                    InfoRow("Advance he has", Fmt.rs(p.advanceLeft), valueColor = Wy.Primary700)
                    SumTotal("You owe him", Fmt.rs(p.owedByMe), rule = false)
                }
                val use = register<Boolean>("useAdvance")
                val cuts = use.value && p.advanceLeft > 0
                if (p.advanceLeft > 0) SwitchRow("Cut from advance", use.value, use.onChange, subtitle = "Use his advance to pay the wages")
                FormCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
                        if (cuts) MoneyInput(register("fromAdvance"), "Cut from advance", Modifier.weight(1f))
                        MoneyInput(register("cash"), "Pay in cash", Modifier.weight(1f))
                    }
                }
                AfterWages(p)
            }
        }
    }
}

/** What he gets now, and the one button, which says what is missing. */
@Composable
private fun FormScope.WagesAndSave(p: Person?, button: Modifier) {
    val v = form.read("useAdvance", "fromAdvance", "cash")
    val paying = (v.number("cash") + if (v.bool("useAdvance")) v.number("fromAdvance") else 0.0).toLong()
    if (p != null) BarTotal("Paying", Fmt.rs(paying))
    val label = if (p == null) "Choose a labourer" else if (paying <= 0) "Type the amount" else "Save"
    PrimaryButton(label, submit, button, enabled = label == "Save", loading = loading)
}

/** The tabs with who it is, the amount, and the button. */
@Composable
private fun PaymentSkeleton(title: String) = SkeletonScreen(title, save = true) {
    SkeletonHeading()
    SkeletonTabs(3)
    SkeletonSummary(figures = 0)
}

/** What is left after paying, live while typing. On its own, so typing redraws only this card. */
@Composable
private fun FormScope.AfterWages(p: Person) {
    val v = form.read("useAdvance", "fromAdvance", "cash")
    val cut = if (v.bool("useAdvance")) v.number("fromAdvance").toLong() else 0
    val cash = v.number("cash").toLong()
    Card(padding = WySize.PagePadding, spacing = 8.dp) {
        SumTotal("You will owe him", Fmt.rs((p.owedByMe - cash).coerceAtLeast(0)), rule = false)
        SumTotal("Advance left after this", Fmt.rs(p.advanceLeft - cut), Wy.Primary700, rule = false)
    }
}
