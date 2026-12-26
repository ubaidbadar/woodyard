package app.woodyard.data.firebase

import app.woodyard.data.EMAIL_WRONG
import app.woodyard.data.EMAIL_TAKEN
import app.woodyard.data.PHONE_TAKEN
import kotlinx.coroutines.NonCancellable
import app.woodyard.data.Landing
import com.google.firebase.firestore.Source
import app.woodyard.data.hasOwnBusiness
import app.woodyard.data.ONE_BUSINESS
import app.woodyard.data.NewBusiness
import androidx.core.content.edit
import android.content.Context
import app.woodyard.data.AuthRepository
import app.woodyard.data.businessSnapshot
import app.woodyard.data.readyBusinesses
import app.woodyard.data.LoginId
import app.woodyard.data.UserError
import app.woodyard.platform.PhotoFiles
import kotlinx.coroutines.withContext
import app.woodyard.data.model.Business
import app.woodyard.data.model.Role
import app.woodyard.data.model.Session
import app.woodyard.util.Fmt
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthActionCodeException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.sync.Mutex

/**
 * Firebase Auth with phone or email + password, or Google. Nothing is sent by SMS or email:
 * a phone number becomes a private email ([LoginId]). Email accounts reset with a free link.
 * The open business is remembered on the phone, so the app reopens straight to Home.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FirebaseAuthRepository(private val context: Context) : AuthRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val prefs = context.getSharedPreferences("woodyard", Context.MODE_PRIVATE)
    private val auth get() = Fire.auth

    private val user: StateFlow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener {
            if (it.currentUser == null) clearSavedBusiness()
            trySend(it.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.stateIn(scope, SharingStarted.Eagerly, auth.currentUser)

    private data class Profile(val uid: String, val data: Map<String, Any?>, val cached: Boolean)
    private val validation = Mutex()

    /** A terminated Firestore listener must never escape a background coroutine and kill the app. */
    private val profile = user.flatMapLatest { u ->
        if (u == null) flowOf(null) else Paths.user(u.uid).live(metadata = true)
            .map { Profile(u.uid, it.data.orEmpty(), it.metadata.isFromCache) }
            .retryWhen { error, _ ->
                if (error is CancellationException) throw error
                validateSession()
                delay(3_000)
                auth.currentUser?.uid == u.uid
            }.catch { error -> if (error is CancellationException) throw error }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    /** Reload detects deleted/disabled accounts. An offline phone must stay signed in. */
    internal suspend fun validateSession() {
        if (!validation.tryLock()) return
        try {
            val current = auth.currentUser ?: return
            try {
                current.reload().await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isRevokedAccount(e) && auth.currentUser?.uid == current.uid) {
                    clearSavedBusiness()
                    auth.signOut()
                }
            }
        } finally {
            validation.unlock()
        }
    }

    /** Bumped after changes Firebase does not announce (connecting Google). */
    private val refresh = MutableStateFlow(0)

    /** True from the password until the businesses are loaded: Firebase already has a user, the app does not yet. */
    private val entering = MutableStateFlow(false)

    override val session: StateFlow<Session?> = combine(user, profile, refresh, entering) { u, p, _, busy ->
        u?.takeUnless { busy }?.let { sessionOf(it, p?.takeIf { profile -> profile.uid == it.uid }?.data) }
    }.stateIn(scope, SharingStarted.Eagerly, auth.currentUser?.let { sessionOf(it, null) })

    /** Known at once from Firebase's saved login (profile may still be loading), so the app opens straight to Home. */
    private fun sessionOf(u: FirebaseUser, p: Map<String, Any?>?): Session {
        val providers = u.providerData.map { it.providerId }
        val authId = u.email?.let(LoginId::fromAuthEmail)
        val email = (authId as? LoginId.Email)?.address.orEmpty()
        return Session(
            userId = u.uid,
            name = p?.get("name") as? String ?: u.displayName.orEmpty(),
            login = p?.get("login") as? String ?: authId?.display.orEmpty(),
            phone = p?.get("phone") as? String ?: (authId as? LoginId.Phone)?.display.orEmpty(),
            email = email,
            pendingEmail = (p?.get("pendingEmail") as? String).orEmpty().takeIf { it != email }.orEmpty(),
            google = GoogleAuthProvider.PROVIDER_ID in providers,
            password = EmailAuthProvider.PROVIDER_ID in providers,
            photoUrl = u.photoUrl?.toString(),
        )
    }

    private val selected = MutableStateFlow(savedBusiness())
    override val business: StateFlow<Business?> = combine(user, profile, selected) { u, p, b ->
        if (u == null || b == null || prefs.getString(KEY_BUSINESS_UID, null) != u.uid) null
        else {
            val own = p?.takeIf { it.uid == u.uid }
            own?.data.businessList().firstOrNull { it.id == b.id }
                ?: b.takeIf { own == null || own.cached }
        }
    }.stateIn(scope, SharingStarted.Eagerly, selected.value)

    /** A remembered workspace belongs to one Firebase account, never the next sign-in. */
    private fun savedBusiness(): Business? {
        val id = prefs.getString(KEY_BUSINESS, null) ?: return null
        val uid = auth.currentUser?.uid ?: return null
        if (prefs.getString(KEY_BUSINESS_UID, null) != uid) return null
        return Business(
            id, prefs.getString(KEY_BUSINESS_NAME, null).orEmpty(),
            runCatching { Role.valueOf(prefs.getString(KEY_BUSINESS_ROLE, null) ?: "") }.getOrDefault(Role.Assistant), "",
            kgPerMunn = prefs.getFloat(KEY_BUSINESS_KG, Fmt.KG_PER_MUNN.toFloat()).toDouble(),
            logoPhotoId = prefs.getString(KEY_BUSINESS_LOGO, null), cityId = prefs.getString(KEY_BUSINESS_CITY, null).orEmpty(),
        )
    }

    private fun clearSavedBusiness() {
        prefs.edit {
            remove(KEY_BUSINESS); remove(KEY_BUSINESS_UID); remove(KEY_BUSINESS_NAME)
            remove(KEY_BUSINESS_ROLE); remove(KEY_BUSINESS_KG); remove(KEY_BUSINESS_LOGO); remove(KEY_BUSINESS_CITY)
        }
    }

    override fun businesses(): Flow<List<Business>> {
        val uid = auth.currentUser?.uid ?: throw UserError("Log in again first.")
        return profile.map { p ->
            businessSnapshot(uid, p?.uid, p?.cached == true, p?.data.businessList())
        }.readyBusinesses()
    }

    private suspend fun selectBusiness(b: Business, uid: String) {
        if (auth.currentUser?.uid != uid) throw UserError("Log in again first.")
        remember(b, uid)
        selected.value = b
        // Wait for the matching profile/business to reach the root. If auth expires,
        // the waiting form is cancelled when the root returns to Login.
        if (withTimeoutOrNull(15_000) { business.first { it?.id == b.id } } == null) {
            clearSavedBusiness()
            selected.value = null
            throw UserError("Could not open the business. Choose it again.")
        }
    }

    /** Kept on the phone so the next start shows the right name and logo at once. */
    internal fun remember(b: Business, uid: String) {
        prefs.edit {
            putString(KEY_BUSINESS_UID, uid).putString(KEY_BUSINESS, b.id)
            putString(KEY_BUSINESS_NAME, b.name).putString(KEY_BUSINESS_ROLE, b.role.name)
            putFloat(KEY_BUSINESS_KG, b.kgPerMunn.toFloat())
            putString(KEY_BUSINESS_LOGO, b.logoPhotoId).putString(KEY_BUSINESS_CITY, b.cityId)
        }
    }

    override suspend fun openBusiness(id: String) {
        val u = auth.currentUser ?: throw UserError("Log in again first.")
        val b = profile.value?.takeIf { it.uid == u.uid }?.data.businessList().firstOrNull { it.id == id } ?: throw UserError("Business is unavailable.")
        selectBusiness(b, u.uid)
    }

    // ---- Sign in ----------------------------------------------------------------------------

    /**
     * A phone that later added an email signs in with that email inside Firebase, so when the
     * private phone email fails we look it up in logins/{phone} (one small read) and try again.
     */
    override suspend fun login(login: String, password: String, stayLoggedIn: Boolean) = enter {
        val id = parse(login)
        try {
            auth.signInWithEmailAndPassword(id.authEmail, password).await()
        } catch (e: FirebaseAuthException) {
            if (id !is LoginId.Phone) throw e
            val mapped = Paths.login(id.authEmail).get().await().getString("authEmail") ?: throw e
            auth.signInWithEmailAndPassword(mapped, password).await()
        }
        prefs.edit { putBoolean(KEY_STAY, stayLoggedIn) }
    }

    /**
     * Every way in: [signIn] with Firebase, load the businesses, open the only one, and only then tell the app
     * that someone is logged in. If any part fails or the person leaves, nobody is logged in.
     */
    private suspend fun enter(signIn: suspend () -> Unit): Landing = authCall {
        val before = auth.currentUser?.uid
        entering.value = true
        try {
            // Firebase finishes a sign-in even when nobody waits for it, so it is always waited for here.
            withContext(NonCancellable) { signIn() }
            val uid = auth.currentUser?.uid ?: throw UserError("Log in again first.")
            val list = businesses().first()
            val only = list.singleOrNull()
            if (only != null) { remember(only, uid); selected.value = only }
            entering.value = false
            withTimeoutOrNull(15_000) {
                val session = session.first { it?.userId == uid }
                if (only != null) business.first { it?.id == only.id }
                Landing.of(list, session)
            } ?: throw UserError("Could not load your account. Try again.")
        } catch (e: Throwable) {
            if (auth.currentUser?.uid != before) withContext(NonCancellable) {
                logout()
                withTimeoutOrNull(5_000) { user.first { it == null } }
            }
            throw e
        } finally {
            entering.value = false
        }
    }

    /** Call when the app is closed; signs out if "Stay logged in" was off. */
    fun onAppClosed() {
        if (!prefs.getBoolean(KEY_STAY, true)) { clearSavedBusiness(); auth.signOut() }
    }

    override suspend fun signInWithGoogle(idToken: String) = enter {
        val result = auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        val u = result.user ?: throw UserError("Log in again first.")
        if (result.additionalUserInfo?.isNewUser == true) {
            Paths.user(u.uid).set(mapOf(
                "name" to u.displayName.orEmpty(), "login" to u.email.orEmpty(),
                "businesses" to emptyMap<String, Any>(), "createdAt" to FieldValue.serverTimestamp(),
            )).await()
        }
    }

    /** Firebase signs it in with the email; logins/{phone} leads the phone there and keeps it to one account. */
    override suspend fun createAccount(name: String, phone: LoginId.Phone, email: LoginId.Email, password: String) = enter {
        if (taken(phone)) throw UserError(PHONE_TAKEN, "phone")
        val u = try {
            auth.createUserWithEmailAndPassword(email.address, password).await().user ?: error("No user")
        } catch (_: FirebaseAuthUserCollisionException) {
            throw UserError(EMAIL_TAKEN, "email")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            throw if (e is FirebaseAuthWeakPasswordException) e else UserError(EMAIL_WRONG, "email")
        }
        try {
            u.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build()).await()
            val batch = Fire.db.batch()
            batch.set(Paths.user(u.uid), mapOf(
                "name" to name.trim(), "login" to phone.display, "phone" to phone.display, "email" to email.address,
                "businesses" to emptyMap<String, Any>(), "createdAt" to FieldValue.serverTimestamp(),
            ))
            batch.set(Paths.login(phone.authEmail), mapOf("uid" to u.uid, "authEmail" to email.address))
            batch.commit().await()
        } catch (e: Exception) {
            // Half an account would keep its email from ever signing up again.
            withContext(NonCancellable) { runCatching { u.delete().await() } }
            throw e
        }
    }

    private suspend fun taken(phone: LoginId.Phone) = Paths.login(phone.authEmail).get().await().exists()

    override suspend fun addPhone(phone: LoginId.Phone) = authCall {
        val u = auth.currentUser ?: throw UserError("Log in again first.")
        if (taken(phone)) throw UserError(PHONE_TAKEN, "phone")
        val batch = Fire.db.batch()
        // Merged, not updated: a login can outlive its record.
        batch.set(Paths.user(u.uid), mapOf("phone" to phone.display), SetOptions.merge())
        batch.set(Paths.login(phone.authEmail), mapOf("uid" to u.uid, "authEmail" to u.email.orEmpty()))
        batch.commit().await()
        Unit
    }

    override suspend fun sendResetLink(email: String) = authCall {
        val id = parse(email) as? LoginId.Email ?: throw UserError("Type the email you signed up with.", "email")
        auth.sendPasswordResetEmail(id.address).await()
        Unit
    }

    override suspend fun checkReset(code: String) = resetCall { auth.verifyPasswordResetCode(code).await() }

    override suspend fun confirmReset(code: String, newPassword: String) =
        resetCall { auth.confirmPasswordReset(code, newPassword).await() }

    private suspend fun resetCall(call: suspend () -> Unit) = authCall {
        try {
            call()
        } catch (_: FirebaseAuthActionCodeException) {
            throw UserError("This link is old or was used already. Ask for a new one.")
        }
    }

    override suspend fun changePassword(newPassword: String) = authCall {
        val u = auth.currentUser ?: throw UserError("Log in again first.")
        try {
            u.updatePassword(newPassword).await()
        } catch (_: FirebaseAuthRecentLoginRequiredException) {
            throw UserError("For safety, log out and log in again, then change the password.")
        }
        Unit
    }

    /**
     * Firebase only changes the sign-in email after its link is opened (free email). Until then
     * the phone still works as before; afterwards logins/{phone} points the phone to the email.
     */
    override suspend fun addEmail(email: String) = authCall {
        val u = auth.currentUser ?: throw UserError("Log in again first.")
        val phone = LoginId.parse(session.value?.login.orEmpty()) as? LoginId.Phone
            ?: throw UserError("You already log in with an email.")
        val id = LoginId.parse(email) as? LoginId.Email ?: throw UserError("Type an email like name@gmail.com.", "email")
        u.verifyBeforeUpdateEmail(id.address).await()
        val batch = Fire.db.batch()
        batch.set(Paths.user(u.uid), mapOf("pendingEmail" to id.address), SetOptions.merge())
        batch.set(Paths.login(phone.authEmail), mapOf("uid" to u.uid, "authEmail" to id.address))
        batch.commit()
        Unit
    }

    override suspend fun connectGoogle(idToken: String) = authCall {
        val u = auth.currentUser ?: throw UserError("Log in again first.")
        try {
            u.linkWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        } catch (_: FirebaseAuthUserCollisionException) {
            throw UserError("This Google account already has its own WoodYard account.")
        }
        refresh.value++
        Unit
    }

    override suspend fun deleteAccount(password: String) = authCall {
        val u = auth.currentUser ?: return@authCall
        val email = u.email
        if (email != null && session.value?.password == true) {
            u.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()
        }
        LoginId.phone(session.value?.phone.orEmpty())?.let { if (taken(it)) Paths.login(it.authEmail).delete().await() }
        Paths.user(u.uid).delete().await()
        try {
            u.delete().await()
        } catch (_: FirebaseAuthRecentLoginRequiredException) {
            throw UserError("For safety, log out and log in again, then delete the account.")
        }
        clearSavedBusiness()
        Unit
    }

    override suspend fun logout() {
        clearSavedBusiness()
        selected.value = null
        auth.signOut()
    }

    // ---- Businesses -------------------------------------------------------------------------

    override suspend fun businessLogo(businessId: String, photoId: String): ByteArray? =
        readBusinessPhoto(Paths.business(businessId), photoId)

    override suspend fun createBusiness(details: NewBusiness) {
        val u = auth.currentUser ?: throw UserError("Log in again first.")
        if (!context.internet().first()) throw UserError("Connect to the internet to create your business.")
        // Asked from the server: an old cache must not allow a second business.
        val profileData = Paths.user(u.uid).get(Source.SERVER).await().data
        if (profileData.businessList().hasOwnBusiness()) throw UserError(ONE_BUSINESS)
        val name = details.name.trim()
        val logoPhotoId = details.logoPhotoId
        val logo = logoPhotoId?.let { id ->
            withContext(Dispatchers.IO) { PhotoFiles.read(id) }
                ?.takeIf { it.isNotEmpty() && it.size <= 700_000 }
                ?: throw UserError("Could not read the logo. Choose it again.")
        }
        val ref = Fire.db.collection("businesses").document()
        val me = session.value
        val batch = Fire.db.batch()
        batch.set(ref, mapOf(
            "name" to name, "ownerUid" to u.uid, "kgPerMunn" to Fmt.KG_PER_MUNN,
            "cityId" to FIRST_CITY, "phone" to details.phone.trim(), "officeAddress" to details.officeAddress.trim(),
            "cash" to 0L, "entryCount" to 0L, "photoCount" to (if (logo == null) 0L else 1L), "settings" to emptyMap<String, Any>(),
            "logoPhotoId" to logoPhotoId, "onboardingSkipped" to false,
            "createdAt" to FieldValue.serverTimestamp(),
        ))
        if (logo != null) batch.putBusinessPhoto(ref, logoPhotoId, logo)
        batch.set(ref.collection("staff").document(u.uid), mapOf(
            "name" to (me?.name ?: ""), "login" to (me?.login ?: ""), "role" to Role.Owner.name,
            "warehouseIds" to emptyList<String>(), "permissions" to emptyList<String>(),
        ))
        // The office city is ready to pick when the first warehouse is added next.
        batch.set(ref.collection("cities").document(FIRST_CITY), details.city.fields() + mapOf("hidden" to false, "createdAt" to FieldValue.serverTimestamp()))
        Defaults.expenseTypes.forEachIndexed { i, (key, en, ur) ->
            batch.set(ref.collection("expenseTypes").document(key), mapOf("name" to en, "urdu" to ur, "icon" to key, "shown" to true, "order" to i))
        }
        Defaults.units(Fmt.KG_PER_MUNN).forEach { (key, unitName, kg) ->
            batch.set(ref.collection("units").document(key), mapOf("name" to unitName, "kg" to kg, "main" to (key == "munn")))
        }
        batch.set(Paths.user(u.uid), mapOf("businesses" to mapOf(ref.id to mapOf(
            "name" to name, "role" to Role.Owner.name, "detail" to "", "cityId" to FIRST_CITY,
            "kgPerMunn" to Fmt.KG_PER_MUNN, "logoPhotoId" to logoPhotoId,
        ))), SetOptions.merge())
        // A new workspace needs server-confirmed membership before its first listeners start.
        // Normal stock/entry writes remain offline-first.
        batch.commit().await()
        selectBusiness(Business(ref.id, name, Role.Owner, "", kgPerMunn = Fmt.KG_PER_MUNN, logoPhotoId = logoPhotoId, cityId = FIRST_CITY), u.uid)
    }

    /**
     * Makes a login for a staff member without logging the owner out: a second Firebase app
     * signs in as the new user, writes their profile, then is deleted.
     */
    internal suspend fun createStaffLogin(id: LoginId, password: String, name: String, businessId: String, businessName: String, role: Role): String = authCall {
        if (id is LoginId.Phone && taken(id)) throw UserError("Someone already uses this phone or email.", "login")
        val main = FirebaseApp.getInstance()
        val second = FirebaseApp.initializeApp(main.applicationContext, main.options, "staff-${System.nanoTime()}")
        try {
            val staffAuth = FirebaseAuth.getInstance(second)
            val u = staffAuth.createUserWithEmailAndPassword(id.authEmail, password).await().user ?: error("No user")
            FirebaseFirestore.getInstance(second).collection("users").document(u.uid).set(mapOf(
                "name" to name, "login" to id.display,
                "businesses" to mapOf(businessId to mapOf("name" to businessName, "role" to role.name, "detail" to "Staff · ${role.label}",
                    "logoPhotoId" to business.value?.takeIf { it.id == businessId }?.logoPhotoId)),
                "createdAt" to FieldValue.serverTimestamp(),
            )).await()
            // Keeps this phone from signing up again as an owner.
            if (id is LoginId.Phone) FirebaseFirestore.getInstance(second).collection("logins").document(id.authEmail)
                .set(mapOf("uid" to u.uid, "authEmail" to id.authEmail)).await()
            staffAuth.signOut()
            u.uid
        } finally {
            second.delete()
        }
    }

    private fun parse(login: String) = LoginId.parse(login) ?: throw UserError(LoginId.INVALID, "login")

    private fun Map<String, Any?>?.businessList(): List<Business> =
        (this?.get("businesses") as? Map<*, *>).orEmpty().mapNotNull { (key, value) ->
            val id = key as? String ?: return@mapNotNull null
            val b = value as? Map<*, *> ?: return@mapNotNull null
            Business(
                id, b["name"] as? String ?: "", runCatching { Role.valueOf(b["role"] as String) }.getOrDefault(Role.Assistant),
                b["detail"] as? String ?: "", kgPerMunn = (b["kgPerMunn"] as? Number)?.toDouble() ?: Fmt.KG_PER_MUNN,
                logoPhotoId = b["logoPhotoId"] as? String, cityId = b["cityId"] as? String ?: "",
            )
        }.sortedBy { it.name }

    private companion object {
        const val KEY_BUSINESS = "business"
        const val KEY_BUSINESS_UID = "businessUid"
        const val KEY_BUSINESS_KG = "businessKg"
        const val KEY_BUSINESS_NAME = "businessName"
        const val KEY_BUSINESS_LOGO = "businessLogo"
        const val KEY_BUSINESS_CITY = "businessCity"
        /** The office city's id in a new business, the same as the web gives it. */
        const val FIRST_CITY = "first"
        const val KEY_BUSINESS_ROLE = "businessRole"
        const val KEY_STAY = "stay"
    }
}

internal fun isRevokedAccount(error: Throwable): Boolean =
    error is FirebaseAuthInvalidUserException || (error is FirebaseAuthException &&
        error.errorCode in setOf("ERROR_USER_NOT_FOUND", "ERROR_USER_DISABLED", "ERROR_INVALID_USER_TOKEN", "ERROR_USER_TOKEN_EXPIRED"))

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
