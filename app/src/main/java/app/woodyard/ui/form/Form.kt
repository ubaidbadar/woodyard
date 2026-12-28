package app.woodyard.ui.form

import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CancellationException
import app.woodyard.data.UserError
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch

/** Loading / message / error of the last submit. Mirrors `FormStatus` from the React Form. */
data class FormStatus(val loading: Boolean = false, val message: String? = null, val error: String? = null)

/** [Preparing] while a picture is shrunk and saved on the phone. [Failed] when it could not be read. */
enum class PhotoState { Preparing, Failed }

/** A registered field: what an input needs to show and change one value. Like react-hook-form's `register`. */
@Stable
class Field<T>(private val form: FormState, val name: String) {
    private val problem = derivedStateOf(structuralEqualityPolicy()) { form.errors[name] }
    var value: T
        get() = form.watch<T>(name)
        set(v) = form.setValue(name, v)
    val error: String? get() = problem.value
    /** True when the schema says this field must be filled (its label shows a red *). */
    val required: Boolean get() = name in form.requiredNames
    val onChange: (T) -> Unit = { value = it }
}

/** All state of one form. Values live here so a submit can read every field at once. */
@Stable
class FormState(private val defaults: Map<String, Any?>, internal val requiredNames: Set<String> = emptySet()) {
    // Only adding/removing a name changes the map. Editing a value invalidates its readers alone.
    private val values = defaults.mapValuesTo(mutableStateMapOf()) { mutableStateOf<Any?>(it.value) }
    private val fields = mutableMapOf<String, Field<*>>()
    val errors = mutableStateMapOf<String, String>()
    var status by mutableStateOf(FormStatus())
        internal set
    /** The pictures being added, by field name, see `AddFormPhoto`. */
    val photos = mutableStateMapOf<String, PhotoState>()

    @Suppress("UNCHECKED_CAST")
    fun <T> register(name: String): Field<T> =
        fields.getOrPut(name) { Field<T>(this, name) } as Field<T>

    @Suppress("UNCHECKED_CAST")
    fun <T> watch(name: String): T = values[name]?.value as T

    fun setValue(name: String, value: Any?) {
        val cell = values[name]
        if (cell == null) values[name] = mutableStateOf(value) else cell.value = value
        errors.remove(name)
    }

    fun setError(name: String, message: String) { errors[name] = message }

    fun reset() {
        (values.keys - defaults.keys).forEach { values.remove(it) }
        defaults.forEach { (name, value) -> values.getValue(name).value = value }
        errors.clear()
        status = FormStatus()
    }

    /** Live calculations should observe only their inputs. Submit still takes a full snapshot. */
    fun read(vararg names: String) = FormValues(names.associateWith { watch<Any?>(it) })

    fun snapshot() = FormValues(values.mapValues { it.value.value })
}

/** Read-only values handed to `onSubmit`. */
class FormValues(val map: Map<String, Any?>) {
    fun string(name: String) = (map[name] as? String).orEmpty().trim()
    fun number(name: String) = string(name).replace(",", "").toDoubleOrNull() ?: 0.0
    fun bool(name: String) = map[name] as? Boolean ?: false
    @Suppress("UNCHECKED_CAST")
    fun <T> get(name: String) = map[name] as T
}

/** Tools given to `onSubmit`, same names as the React version. */
class SubmitScope internal constructor(
    val data: FormValues,
    private val form: FormState,
) {
    fun onSuccess(message: String? = null) { form.status = FormStatus(message = message) }
    fun onError(error: Throwable) { form.status = FormStatus(error = formErrorMessage(error)) }
    fun onError(message: String) { form.status = FormStatus(error = message) }
    fun setError(name: String, message: String) { form.status = FormStatus(); form.setError(name, message) }
    fun setValue(name: String, value: Any?) = form.setValue(name, value)
    fun onReset() = form.reset()
}

/** What the form's content can use. Like the object the React Form passes to `component`. */
@Stable
class FormScope internal constructor(val form: FormState, val submit: () -> Unit) {
    val errors get() = form.errors
    val loading get() = form.status.loading
    val message get() = form.status.message
    val error get() = form.status.error
    fun <T> register(name: String) = form.register<T>(name)
    fun <T> watch(name: String) = form.watch<T>(name)
    fun setValue(name: String, value: Any?) = form.setValue(name, value)
}

/**
 * The one form used for every submit in the app.
 *
 * ```
 * Form(
 *   defaultValues = mapOf("login" to "", "password" to ""),
 *   schema = schema { required("login", "Type a phone number like 0300 1234567, or an email") },
 *   onSubmit = { auth.login(data.string("login"), data.string("password")); onSuccess() },
 * ) { TextInput(register("login"), "Phone or email"); PrimaryButton("Log in", loading = loading, onClick = submit) }
 * ```
 */
@Composable
fun Form(
    defaultValues: Map<String, Any?> = emptyMap(),
    schema: Schema? = null,
    onValidationError: ((Map<String, String>) -> Unit)? = null,
    modifier: Modifier = Modifier,
    /** false for a small form inside a bigger one (a pick-up on Stock in): the keyboard keeps going through the big one. */
    imeSubmits: Boolean = true,
    onSubmit: suspend SubmitScope.() -> Unit,
    content: @Composable FormScope.() -> Unit,
) {
    val form = remember { FormState(defaultValues, schema?.requiredNames.orEmpty()) }
    val scope = rememberCoroutineScope()
    val currentSchema by rememberUpdatedState(schema)
    val currentValidationError by rememberUpdatedState(onValidationError)
    val currentOnSubmit by rememberUpdatedState(onSubmit)

    val send: () -> Unit = send@{
        val values = form.snapshot()
        val problems = currentSchema?.validate(values).orEmpty()
        form.errors.clear()
        if (problems.isNotEmpty()) {
            form.errors.putAll(problems)
            form.status = FormStatus(error = "Check the red fields.")
            currentValidationError?.invoke(problems)
            return@send
        }
        form.status = FormStatus(loading = true)
        scope.launch {
            val tools = SubmitScope(values, form)
            try {
                currentOnSubmit(tools)
                if (form.status.loading) form.status = FormStatus()
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                val field = (e as? UserError)?.field
                if (field != null) tools.setError(field, e.message.orEmpty()) else tools.onError(e)
            }
        }
    }
    val submit: () -> Unit = {
        val preparing = form.photos.filterValues { it == PhotoState.Preparing }.keys
        when {
            form.status.loading -> {}
            preparing.isEmpty() -> send()
            // Save was tapped before a picture was ready: wait for it, or it would be lost.
            else -> {
                form.status = FormStatus(loading = true)
                scope.launch {
                    snapshotFlow { preparing.none { form.photos[it] == PhotoState.Preparing } }.first { it }
                    form.status = FormStatus()
                    if (preparing.none { form.photos[it] == PhotoState.Failed }) send()
                }
            }
        }
    }
    val formScope = remember(form) { FormScope(form, submit) }
    if (!imeSubmits) return Column(modifier) { formScope.content() }
    // Keep keyboard traversal inside this form; direct taps and explicit focus clearing must
    // still be able to leave it, especially when a portal opens a sheet over the form.
    CompositionLocalProvider(LocalImeDone provides submit) {
        Column(modifier.focusProperties {
            onExit = {
                if (requestedFocusDirection == FocusDirection.Next || requestedFocusDirection == FocusDirection.Previous) {
                    cancelFocusChange()
                }
            }
        }.focusGroup()) { formScope.content() }
    }
}

/**
 * An answer worked out from typed values ("is anything typed?"). The caller is drawn again only when the
 * answer changes, not on every letter.
 */
@Composable
fun <T> FormScope.live(answer: FormState.() -> T): T {
    val current by rememberUpdatedState(answer)
    return remember(form) { derivedStateOf { form.current() } }.value
}

/**
 * What the keyboard's Next does after the last box: the nearest [Form]'s submit, unless a screen
 * swaps it (Stock in checks first; Send truck goes to its next step). See `ImeNext` in Fields.kt.
 */
val LocalImeDone = staticCompositionLocalOf<(() -> Unit)?> { null }
