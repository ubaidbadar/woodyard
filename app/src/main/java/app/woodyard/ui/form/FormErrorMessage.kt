package app.woodyard.ui.form

import app.woodyard.data.UserError
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException

private const val RETRY = "Something went wrong. Try again."
private const val CONNECTION = "Check your internet connection and try again."

/** The form shows safe, actionable text without displaying SDK errors or database paths. */
internal fun formErrorMessage(error: Throwable): String = when (error) {
    is UserError -> error.message ?: RETRY
    is FirebaseNetworkException -> CONNECTION
    is FirebaseFirestoreException -> firestoreFormError(error.code.name)
    else -> RETRY
}

internal fun firestoreFormError(code: String): String = when (code) {
    "NOT_FOUND" -> "Some information is missing. Try again."
    "PERMISSION_DENIED" -> "You do not have permission to do this."
    "UNAUTHENTICATED" -> "Your session has expired. Log in again."
    "UNAVAILABLE", "DEADLINE_EXCEEDED" -> CONNECTION
    "ALREADY_EXISTS" -> "This record already exists."
    "RESOURCE_EXHAUSTED" -> "The service is busy. Try again in a moment."
    "ABORTED" -> "The information changed. Try again."
    else -> RETRY
}
