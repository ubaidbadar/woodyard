package app.woodyard.ui.form

import app.woodyard.data.UserError
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code

private const val RETRY = "Something went wrong. Try again."
private const val CONNECTION = "Check your internet connection and try again."

/** The form shows safe, actionable text without displaying SDK errors or database paths. */
internal fun formErrorMessage(error: Throwable): String = when (error) {
    is UserError -> error.message ?: RETRY
    is FirebaseNetworkException -> CONNECTION
    is FirebaseFirestoreException -> firestoreFormError(error.code)
    else -> RETRY
}

internal fun firestoreFormError(code: Code): String = when (code) {
    Code.NOT_FOUND -> "Some information is missing. Try again."
    Code.PERMISSION_DENIED -> "You do not have permission to do this."
    Code.UNAUTHENTICATED -> "Your session has expired. Log in again."
    Code.UNAVAILABLE, Code.DEADLINE_EXCEEDED -> CONNECTION
    Code.ALREADY_EXISTS -> "This record already exists."
    Code.RESOURCE_EXHAUSTED -> "The service is busy. Try again in a moment."
    Code.ABORTED -> "The information changed. Try again."
    else -> RETRY
}
