package com.loganscott.tamrielledger.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Firebase Auth (email + password) and the player's cloud data in Firestore:
 *   users/{uid}                    displayName, platforms[]
 *   users/{uid}/characters/{id}    name, platformId, inventory{resourceId: qty}
 * Firestore caches everything on the phone, so it keeps working offline and syncs later.
 */
class AccountRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    private val _user = MutableStateFlow(auth.currentUser)
    val user: StateFlow<FirebaseUser?> = _user.asStateFlow()

    init {
        auth.addAuthStateListener { _user.value = it.currentUser }
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun characters(uid: String) = userDoc(uid).collection("characters")

    // --- Auth -------------------------------------------------------------------------------

    suspend fun signIn(email: String, password: String) {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
    }

    suspend fun createAccount(email: String, password: String) {
        auth.createUserWithEmailAndPassword(email.trim(), password).await()
    }

    suspend fun sendPasswordReset(email: String) {
        auth.sendPasswordResetEmail(email.trim()).await()
    }

    fun signOut() = auth.signOut()

    /** Removes the player's characters, profile and login. */
    suspend fun deleteAccount() {
        val u = auth.currentUser ?: return
        val chars = characters(u.uid).get().await()
        val batch = db.batch()
        chars.documents.forEach { batch.delete(it.reference) }
        batch.delete(userDoc(u.uid))
        batch.commit().await()
        u.delete().await()
    }

    // --- Live data --------------------------------------------------------------------------

    fun profile(uid: String): Flow<ProfileState> = callbackFlow {
        val reg = userDoc(uid).addSnapshotListener { snap, err ->
            when {
                err != null -> trySend(ProfileState.Error("Couldn't load your profile."))
                snap == null || !snap.exists() -> trySend(ProfileState.Missing)
                else -> trySend(ProfileState.Ready(snap.toProfile()))
            }
        }
        awaitClose { reg.remove() }
    }

    fun characters(uid: String, onError: (String) -> Unit): Flow<List<GameCharacter>> = callbackFlow {
        val reg = characters(uid).orderBy("createdAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) onError("Couldn't load your characters.")
                else trySend(snap?.documents.orEmpty().map { it.toCharacter() })
            }
        awaitClose { reg.remove() }
    }

    // --- Writes ------------------------------------------------------------------------------
    // Writes are not awaited: Firestore applies them locally at once and syncs in the background,
    // so the app stays responsive offline. Failures are reported through onError.

    fun saveProfile(uid: String, profile: Profile, isNew: Boolean, onError: (String) -> Unit) {
        val now = System.currentTimeMillis()
        val data = buildMap<String, Any> {
            put("displayName", profile.displayName.trim().take(40))
            put("platforms", profile.platforms.map { it.toMap() })
            put("updatedAt", now)
            if (isNew) put("createdAt", now)
        }
        val task = if (isNew) userDoc(uid).set(data)
        else userDoc(uid).set(data, com.google.firebase.firestore.SetOptions.merge())
        task.addOnFailureListener { onError("Couldn't save your profile.") }
    }

    fun addCharacter(uid: String, name: String, platformId: String, onError: (String) -> Unit) {
        val now = System.currentTimeMillis()
        characters(uid).document().set(
            mapOf(
                "name" to name.trim().take(40),
                "platformId" to platformId,
                "inventory" to emptyMap<String, Long>(),
                "createdAt" to now,
                "updatedAt" to now,
            )
        ).addOnFailureListener { onError("Couldn't create that character.") }
    }

    fun renameCharacter(uid: String, id: String, name: String, onError: (String) -> Unit) {
        characters(uid).document(id)
            .update("name", name.trim().take(40), "updatedAt", System.currentTimeMillis())
            .addOnFailureListener { onError("Couldn't rename that character.") }
    }

    fun deleteCharacter(uid: String, id: String, onError: (String) -> Unit) {
        characters(uid).document(id).delete()
            .addOnFailureListener { onError("Couldn't delete that character.") }
    }

    /** Sets how many of a material a character carries; 0 removes it from the inventory. */
    fun setQuantity(uid: String, characterId: String, resourceId: String, qty: Long, onError: (String) -> Unit) {
        val value: Any = if (qty <= 0) FieldValue.delete() else qty
        characters(uid).document(characterId)
            .update(FieldPath.of("inventory", resourceId), value, FieldPath.of("updatedAt"), System.currentTimeMillis())
            .addOnFailureListener { onError("Couldn't update the inventory.") }
    }
}
