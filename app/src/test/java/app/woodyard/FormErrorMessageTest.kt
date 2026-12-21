package app.woodyard

import app.woodyard.data.UserError
import app.woodyard.ui.form.formErrorMessage
import app.woodyard.ui.form.firestoreFormError
import org.junit.Assert.assertEquals
import org.junit.Test

class FormErrorMessageTest {
    @Test fun databaseErrorsUseReadableMessages() {
        assertEquals("Some information is missing. Try again.", firestoreFormError("NOT_FOUND"))
        assertEquals("You do not have permission to do this.", firestoreFormError("PERMISSION_DENIED"))
        assertEquals("Check your internet connection and try again.", firestoreFormError("UNAVAILABLE"))
        assertEquals("Something went wrong. Try again.", firestoreFormError("INTERNAL"))
    }

    @Test fun formPreservesDomainErrorsAndHidesTechnicalDetails() {
        assertEquals("Choose a warehouse.", formErrorMessage(UserError("Choose a warehouse.")))
        assertEquals("Something went wrong. Try again.",
            formErrorMessage(IllegalStateException("projects/example/documents/users/sample")))
    }
}
