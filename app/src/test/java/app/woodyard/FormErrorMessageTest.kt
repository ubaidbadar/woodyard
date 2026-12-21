package app.woodyard

import app.woodyard.data.UserError
import app.woodyard.ui.form.formErrorMessage
import app.woodyard.ui.form.firestoreFormError
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import org.junit.Assert.assertEquals
import org.junit.Test

class FormErrorMessageTest {
    @Test fun databaseErrorsUseReadableMessages() {
        assertEquals("Some information is missing. Try again.", firestoreFormError(Code.NOT_FOUND))
        assertEquals("You do not have permission to do this.", firestoreFormError(Code.PERMISSION_DENIED))
        assertEquals("Check your internet connection and try again.", firestoreFormError(Code.UNAVAILABLE))
        assertEquals("Something went wrong. Try again.", firestoreFormError(Code.INTERNAL))
    }

    @Test fun formPreservesDomainErrorsAndHidesTechnicalDetails() {
        assertEquals("Choose a warehouse.", formErrorMessage(UserError("Choose a warehouse.")))
        assertEquals("Something went wrong. Try again.",
            formErrorMessage(IllegalStateException("projects/example/documents/users/sample")))
    }
}
