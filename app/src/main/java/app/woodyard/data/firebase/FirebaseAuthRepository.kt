package app.woodyard.data.firebase

import android.content.Context
import app.woodyard.data.AuthRepository
import app.woodyard.data.LoginId
import app.woodyard.data.UserError
import app.woodyard.data.model.Business
import app.woodyard.data.model.Role
import app.woodyard.data.model.Session
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.tasks.await

/**
 * Firebase Auth with phone or email + password, or Google. Nothing is sent by SMS or email:
 * a phone number becomes a private email ([LoginId]); recovery uses [RecoveryVault].
 * The open business is remembered on the phone, so the app reopens straight to Home.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FirebaseAuthRepository(context: Context) : AuthRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val prefs = context.getSharedPreferences("woodyard", Context.MODE_PRIVATE)
    private val auth get() = Fire.auth

    private val user: StateFlow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.stateIn(scope, SharingStarted.Eagerly, auth.currentUser)

    /** users/{uid}, live (one document; read from the phone's cache when offline). */
    private val profile = user.flatMapLatest { u -> u?.let { Paths.user(it.uid).live() }?.map { it.data.orEmpty() } ?: flowOf(null) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    override val session: StateFlow<Session?> = combine(user, profile) { u, p ->
        u ?: return@combine null
        val google = u.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID }
        Session(
            userId = u.uid,
            name = p?.get("name") as? String ?: u.displayName.orEmpty(),
            login = p?.get("login") as? String ?: u.email?.let { LoginId.fromAuthEmail(it).display }.orEmpty(),
            phone = p?.get("phone") as? String ?: "",
            viaGoogle = google,
        )
    }.stateIn(scope, SharingStarted.Eagerly, auth.currentUser?.let { u ->
        // Known at once from Firebase's saved login, so the app can open straight to Home.
        Session(u.uid, u.displayName.orEmpty(), u.email?.let { LoginId.fromAuthEmail(it).display }.orEmpty())
    })

    private val openId = MutableStateFlow(prefs.getString(KEY_BUSINESS, null))
    private val _businesses = profile.map { p -> p.businessList() }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    override val business: StateFlow<Business?> = combine(_businesses, openId) { list, id ->
        list.firstOrNull { it.id == id } ?: savedBusiness()?.takeIf { it.id == id }
    }.stateIn(scope, SharingStarted.Eagerly, savedBusiness())

    /** The last opened business, kept on the phone so Home opens before the profile loads (and offline). */
    private fun savedBusiness(): Business? {
        val id = prefs.getString(KEY_BUSINESS, null) ?: return null
        if (auth.currentUser == null) return null
        return Business(
            id, prefs.getString(KEY_BUSINESS_NAME, null).orEmpty(),
            runCatching { Role.valueOf(prefs.getString(KEY_BUSINESS_ROLE, null) ?: "") }.getOrDefault(Role.Assistant), "",
        )
    }

    override fun businesses(): Flow<List<Business>> = _businesses

    override suspend fun openBusiness(id: String) {
        val b = _businesses.value.firstOrNull { it.id == id }
        prefs.edit().putString(KEY_BUSINESS, id).apply {
            if (b != null) putString(KEY_BUSINESS_NAME, b.name).putString(KEY_BUSINESS_ROLE, b.role.name)
        }.apply()
        openId.value = id
    }

    // ---- Sign in ----------------------------------------------------------------------------

    override suspend fun login(login: String, password: String, stayLoggedIn: Boolean) = authCall {
        val id = parse(login)
        auth.signInWithEmailAndPassword(id.authEmail, password).await()
        prefs.edit().putBoolean(KEY_STAY, stayLoggedIn).apply()
    }

    /** Call when the app is closed; signs out if "Stay logged in" was off. */
    fun onAppClosed() {
        if (!prefs.getBoolean(KEY_STAY, true)) auth.signOut()
    }

    override suspend fun signInWithGoogle(idToken: String) = authCall {
        val result = auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        val u = result.user ?: return@authCall
        if (result.additionalUserInfo?.isNewUser == true) {
            Paths.user(u.uid).set(mapOf(
                "name" to u.displayName.orEmpty(), "login" to u.email.orEmpty(), "phone" to "",
                "businesses" to emptyMap<String, Any>(), "createdAt" to FieldValue.serverTimestamp(),
            )).await()
        }
        Unit
    }

    override suspend fun createAccount(name: String, login: String, password: String): String = authCall {
        val id = parse(login)
        val u = auth.createUserWithEmailAndPassword(id.authEmail, password).await().user ?: error("No user")
        u.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build()).await()
        val code = RecoveryVault.newCode()
        val batch = Fire.db.batch()
        batch.set(Paths.user(u.uid), mapOf(
            "name" to name.trim(), "login" to id.display, "phone" to ((id as? LoginId.Phone)?.display ?: ""),
            "businesses" to emptyMap<String, Any>(), "recoveryCode" to code, "createdAt" to FieldValue.serverTimestamp(),
        ))
        batch.set(Paths.recovery(id.authEmail), mapOf("uid" to u.uid, "vault" to RecoveryVault.lock(password, code)))
        batch.commit().await()
        code
    }

    override suspend fun checkRecoveryCode(login: String, code: String) {
        recoveredPassword(parse(login), code)
    }

    /** Unlocks the old password with the code, logs in, sets the new one and locks it again. */
    override suspend fun resetPassword(login: String, code: String, newPassword: String) = authCall {
        val id = parse(login)
        val old = recoveredPassword(id, code)
        val u = auth.signInWithEmailAndPassword(id.authEmail, old).await().user ?: error("No user")
        u.updatePassword(newPassword).await()
        Paths.recovery(id.authEmail).update("vault", RecoveryVault.lock(newPassword, code)).await()
        Unit
    }

    private suspend fun recoveredPassword(id: LoginId, code: String): String = authCall {
        val vault = Paths.recovery(id.authEmail).get().await().getString("vault")
            ?: throw UserError("No account with this phone or email.", "login")
        RecoveryVault.unlock(vault, code) ?: throw UserError("This code does not match. Check each letter.", "code")
    }

    override suspend fun sendResetLink(email: String) = authCall {
        val id = parse(email) as? LoginId.Email ?: throw UserError("Type your email.", "login")
        auth.sendPasswordResetEmail(id.address).await()
        Unit
    }

    override suspend fun changePassword(newPassword: String) = authCall {
        val u = auth.currentUser ?: throw UserError("Log in again first.")
        u.updatePassword(newPassword).await()
        // Keep the recovery code working with the new password.
        val code = Paths.user(u.uid).get().await().getString("recoveryCode")
        val email = u.email
        if (code != null && email != null) Paths.recovery(email).update("vault", RecoveryVault.lock(newPassword, code)).await()
        Unit
    }

    override suspend fun newRecoveryCode(): String = authCall {
        val u = auth.currentUser ?: throw UserError("Log in again first.")
        val email = u.email ?: throw UserError("Google accounts are recovered by Google.")
        val vault = Paths.recovery(email).get().await().getString("vault")
        val oldCode = Paths.user(u.uid).get().await().getString("recoveryCode")
        val password = if (vault != null && oldCode != null) RecoveryVault.unlock(vault, oldCode) else null
        password ?: throw UserError("Change your password once, then make a new code.")
        val code = RecoveryVault.newCode()
        val batch = Fire.db.batch()
        batch.update(Paths.user(u.uid), "recoveryCode", code)
        batch.update(Paths.recovery(email), "vault", RecoveryVault.lock(password, code))
        batch.commit().await()
        code
    }

    override suspend fun updatePhone(phone: String) = authCall {
        val u = auth.currentUser ?: return@authCall
        if (phone.isNotBlank() && LoginId.parse(phone) !is LoginId.Phone) throw UserError("Type the full number, like 0300 1234567.", "phone")
        // Saved offline too; no need to wait for the server.
        Paths.user(u.uid).update("phone", phone.trim())
        Unit
    }

    override suspend fun deleteAccount(password: String) = authCall {
        val u = auth.currentUser ?: return@authCall
        val email = u.email ?: throw UserError("Log in again first.")
        u.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()
        Paths.recovery(email).delete().await()
        Paths.user(u.uid).delete().await()
        u.delete().await()
        prefs.edit().remove(KEY_BUSINESS).apply()
        Unit
    }

    override suspend fun logout() {
        prefs.edit().remove(KEY_BUSINESS).apply()
        openId.value = null
        auth.signOut()
    }

    // ---- Businesses -------------------------------------------------------------------------

    override suspend fun createBusiness(name: String, warehouse: String, city: String, kgPerMunn: Double) {
        val u = auth.currentUser ?: throw UserError("Log in again first.")
        val ref = Fire.db.collection("businesses").document()
        val me = session.value
        val batch = Fire.db.batch()
        batch.set(ref, mapOf(
            "name" to name.trim(), "ownerUid" to u.uid, "kgPerMunn" to kgPerMunn,
            "cash" to 0L, "entryCount" to 0L, "photoCount" to 0L, "settings" to emptyMap<String, Any>(),
            "createdAt" to FieldValue.serverTimestamp(),
        ))
        batch.set(ref.collection("staff").document(u.uid), mapOf(
            "name" to (me?.name ?: ""), "login" to (me?.login ?: ""), "role" to Role.Owner.name,
            "warehouseIds" to emptyList<String>(), "permissions" to emptyList<String>(),
        ))
        batch.set(ref.collection("warehouses").document(), mapOf(
            "name" to "${city.trim()} warehouse", "city" to city.trim(), "stockKg" to 0.0, "active" to true, "inCharge" to "You",
        ).let { if (warehouse.isNotBlank()) it + ("name" to warehouse.trim()) else it })
        Defaults.expenseTypes.forEachIndexed { i, (key, en, ur) ->
            batch.set(ref.collection("expenseTypes").document(key), mapOf("name" to en, "urdu" to ur, "icon" to key, "shown" to true, "order" to i))
        }
        Defaults.units(kgPerMunn).forEach { (key, unitName, kg) ->
            batch.set(ref.collection("units").document(key), mapOf("name" to unitName, "kg" to kg, "main" to (key == "munn")))
        }
        batch.set(Paths.user(u.uid), mapOf("businesses" to mapOf(ref.id to mapOf(
            "name" to name.trim(), "role" to Role.Owner.name, "detail" to "Owner · 1 warehouse · ${city.trim()}",
        ))), SetOptions.merge())
        // Offline-safe: the batch is kept on the phone and sent when online.
        batch.commit()
        prefs.edit().putString(KEY_BUSINESS_NAME, name.trim()).putString(KEY_BUSINESS_ROLE, Role.Owner.name).apply()
        openBusiness(ref.id)
    }

    /**
     * Makes a login for a staff member without logging the owner out: a second Firebase app
     * signs in as the new user, writes their profile, then is deleted.
     */
    internal suspend fun createStaffLogin(id: LoginId, password: String, name: String, businessId: String, businessName: String, role: Role): String = authCall {
        val main = FirebaseApp.getInstance()
        val second = FirebaseApp.initializeApp(main.applicationContext, main.options, "staff-${System.nanoTime()}")
        try {
            val staffAuth = FirebaseAuth.getInstance(second)
            val u = staffAuth.createUserWithEmailAndPassword(id.authEmail, password).await().user ?: error("No user")
            FirebaseFirestore.getInstance(second).collection("users").document(u.uid).set(mapOf(
                "name" to name, "login" to id.display, "phone" to ((id as? LoginId.Phone)?.display ?: ""),
                "businesses" to mapOf(businessId to mapOf("name" to businessName, "role" to role.name, "detail" to "Staff · ${role.label}")),
                "createdAt" to FieldValue.serverTimestamp(),
            )).await()
            staffAuth.signOut()
            u.uid
        } finally {
            second.delete()
        }
    }

    private fun parse(login: String) = LoginId.parse(login) ?: throw UserError(LoginId.INVALID, "login")

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>?.businessList(): List<Business> =
        (this?.get("businesses") as? Map<String, Map<String, Any?>>).orEmpty().map { (id, b) ->
            Business(
                id, b["name"] as? String ?: "", runCatching { Role.valueOf(b["role"] as String) }.getOrDefault(Role.Assistant),
                b["detail"] as? String ?: "", kgPerMunn = (b["kgPerMunn"] as? Number)?.toDouble() ?: 40.0,
            )
        }.sortedBy { it.name }

    private companion object {
        const val KEY_BUSINESS = "business"
        const val KEY_BUSINESS_NAME = "businessName"
        const val KEY_BUSINESS_ROLE = "businessRole"
        const val KEY_STAY = "stay"
    }
}

/** Turns Firebase errors into short words the person understands, on the right field. */
internal suspend fun <T> authCall(block: suspend () -> T): T = try {
    block()
} catch (e: UserError) {
    throw e
} catch (e: FirebaseAuthUserCollisionException) {
    throw UserError("An account with this phone or email already exists. Log in instead.", "login")
} catch (e: FirebaseAuthWeakPasswordException) {
    throw UserError("At least 6 letters or numbers.", "password")
} catch (e: FirebaseAuthInvalidUserException) {
    throw UserError("No account with this phone or email.", "login")
} catch (e: FirebaseAuthInvalidCredentialsException) {
    throw UserError("Wrong phone, email or password. Try again or tap Forgot password.", "password")
} catch (e: FirebaseNetworkException) {
    throw UserError("No internet. Logging in needs internet once; after that the app works offline.")
}

/** What a new business starts with. */
internal object Defaults {
    val expenseTypes = listOf(
        Triple("truck", "Truck rent", "ٹرک کرایہ"), Triple("cash", "Diesel", "ڈیزل"),
        Triple("warehouse", "Warehouse rent", "گودام کرایہ"), Triple("receipt", "Sacks", "بوری"),
        Triple("tea", "Tea and food", "چائے پانی"), Triple("edit", "Repair", "مرمت"), Triple("trend", "Electricity", "بجلی"),
    )

    fun units(kgPerMunn: Double) = listOf(
        Triple("munn", "Munn", kgPerMunn), Triple("kg", "Kg", 1.0), Triple("sack", "Sack", 20.0), Triple("ton", "Ton", 1000.0),
    )
}
