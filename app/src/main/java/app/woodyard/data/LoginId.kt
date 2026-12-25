package app.woodyard.data

import app.woodyard.data.model.Person

/** Their phone number the way WhatsApp wants it, like 923001234567. Null when none is saved or it is not a full number. */
val Person.intlPhone: String? get() = (LoginId.parse(phone) as? LoginId.Phone)?.digits

/** [intlPhone], unless "Same number on WhatsApp" is off for them. */
val Person.whatsappNumber: String? get() = intlPhone.takeIf { whatsapp }

/**
 * What people type to log in: a phone number or an email. No username, no confirmation step.
 *
 * Firebase Auth only knows email + password without SMS, so a phone number becomes a private
 * email that is never written to (`923001234567@phone.woodyard.app`). Nothing is ever sent.
 */
sealed interface LoginId {
    /** The email Firebase Auth sees. */
    val authEmail: String
    /** How we show it back ("0300 1234567" or the email). */
    val display: String

    data class Email(val address: String) : LoginId {
        override val authEmail get() = address
        override val display get() = address
    }

    /** [digits] in international form without "+", like 923001234567. */
    data class Phone(val digits: String) : LoginId {
        override val authEmail get() = "$digits@$PHONE_DOMAIN"
        override val display get() =
            if (digits.startsWith("92") && digits.length == 12) "0${digits.substring(2, 5)} ${digits.substring(5)}" else "+$digits"
    }

    companion object {
        const val PHONE_DOMAIN = "phone.woodyard.app"
        private val emailRegex = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

        /** Reads "0300-1234567", "+92 300 1234567", "923001234567" or an email. Null if it is neither. */
        fun parse(text: String): LoginId? {
            val t = text.trim()
            if ('@' in t) return if (emailRegex.matches(t)) Email(t.lowercase()) else null
            if (t.any { it.isLetter() }) return null
            val d = t.filter(Char::isDigit)
            val intl = when {
                d.startsWith("0092") -> d.drop(2)
                d.startsWith("92") && d.length == 12 -> d
                d.startsWith("0") && d.length == 11 -> "92" + d.drop(1)
                d.startsWith("3") && d.length == 10 -> "92$d"
                t.startsWith("+") && d.length in 8..15 -> d
                else -> return null
            }
            return Phone(intl)
        }

        /** Turns the private email back into what the person typed. */
        fun fromAuthEmail(email: String): LoginId =
            if (email.endsWith("@$PHONE_DOMAIN")) Phone(email.substringBefore('@')) else Email(email)

        fun phone(text: String) = parse(text) as? Phone
        fun email(text: String) = parse(text) as? Email

        const val INVALID = "Type a phone number like 0300 1234567, or an email."
    }
}

internal const val PHONE_TAKEN = "This phone already has an account. Log in instead."
internal const val EMAIL_TAKEN = "This email already has an account. Log in instead."
internal const val EMAIL_WRONG = "Check the email. It looks like name@gmail.com."
