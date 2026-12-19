package app.woodyard.data.firebase

import android.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password recovery with no SMS, no email and no paid server.
 *
 * At sign-up the app makes a recovery code (12 letters, about 60 bits) and locks the password
 * with it (PBKDF2 + AES-GCM). Only the locked text is stored online. With the code, the app can
 * unlock the old password, log in and set a new one. Without the code, the stored text is useless.
 */
internal object RecoveryVault {
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val ITERATIONS = 120_000
    private val random = SecureRandom()

    /** "KQ7M-2XPD-91TF": no 0/O or 1/I, easy to read on paper. */
    fun newCode(): String = List(3) { List(4) { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("") }.joinToString("-")

    fun normalize(code: String) = code.uppercase().filter { it in ALPHABET }

    fun lock(password: String, code: String): String {
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key(code, salt), GCMParameterSpec(128, iv)) }
        return listOf(salt, iv, cipher.doFinal(password.toByteArray())).joinToString(".") { Base64.encodeToString(it, Base64.NO_WRAP) }
    }

    /** Null when the code is wrong (AES-GCM checks it). */
    fun unlock(vault: String, code: String): String? = runCatching {
        val (salt, iv, data) = vault.split(".").map { Base64.decode(it, Base64.NO_WRAP) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(code, salt), GCMParameterSpec(128, iv)) }
        String(cipher.doFinal(data))
    }.getOrNull()

    private fun key(code: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(normalize(code).toCharArray(), salt, ITERATIONS, 256)
        return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
    }
}
