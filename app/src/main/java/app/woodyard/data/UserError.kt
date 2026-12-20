package app.woodyard.data

/** A problem the user can fix. With [field] the Form shows it under that field, otherwise at the top. */
class UserError(message: String, val field: String? = null) : Exception(message)
