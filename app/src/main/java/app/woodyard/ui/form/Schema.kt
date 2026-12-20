package app.woodyard.ui.form

/** Tiny validation schema, used like zod in the React Form: each rule returns an error message or null. */
class Schema internal constructor(
    private val rules: List<Pair<String, (FormValues) -> String?>>,
    /** Fields that must be filled; their labels get a red *. */
    val requiredNames: Set<String> = emptySet(),
) {
    fun validate(values: FormValues): Map<String, String> = buildMap {
        rules.forEach { (name, rule) -> if (name !in this) rule(values)?.let { put(name, it) } }
    }
}

class SchemaBuilder {
    internal val rules = mutableListOf<Pair<String, (FormValues) -> String?>>()
    internal val requiredNames = mutableSetOf<String>()

    /**
     * A custom check. Checked fields count as must-fill and show a red *; pass
     * [required] = false for an optional field that is only checked when filled (email on sign up).
     */
    fun rule(name: String, required: Boolean = true, check: (FormValues) -> String?) {
        if (required) requiredNames += name
        rules += name to check
    }

    fun required(name: String, message: String) = rule(name) {
        when (val v = it.map[name]) {
            null -> message
            is String -> message.takeIf { v.isBlank() }
            is Collection<*> -> message.takeIf { v.isEmpty() }
            else -> null
        }
    }

    fun minLength(name: String, min: Int, message: String) =
        rule(name) { v -> message.takeIf { v.string(name).length < min } }

    fun positive(name: String, message: String) =
        rule(name) { v -> message.takeIf { v.number(name) <= 0.0 } }

    fun matches(name: String, other: String, message: String) =
        rule(name) { v -> message.takeIf { v.string(name) != v.string(other) } }
}

fun schema(build: SchemaBuilder.() -> Unit) = SchemaBuilder().apply(build).let { Schema(it.rules, it.requiredNames) }
