package app.woodyard.ui.form

/** Tiny validation schema, used like zod in the React Form: each rule returns an error message or null. */
class Schema internal constructor(private val rules: List<Pair<String, (FormValues) -> String?>>) {
    fun validate(values: FormValues): Map<String, String> = buildMap {
        rules.forEach { (name, rule) -> if (name !in this) rule(values)?.let { put(name, it) } }
    }
}

class SchemaBuilder {
    internal val rules = mutableListOf<Pair<String, (FormValues) -> String?>>()

    fun rule(name: String, check: (FormValues) -> String?) { rules += name to check }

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

fun schema(build: SchemaBuilder.() -> Unit) = Schema(SchemaBuilder().apply(build).rules)
