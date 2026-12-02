package com.loganscott.tamrielledger

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.loganscott.tamrielledger.data.AccountRepository
import com.loganscott.tamrielledger.data.GameCharacter
import com.loganscott.tamrielledger.data.Profile
import com.loganscott.tamrielledger.data.ProfileState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModel : ViewModel() {
    private val repo = AccountRepository()

    val user = repo.user

    val profile: StateFlow<ProfileState> = user
        .flatMapLatest { u -> if (u == null) flowOf(ProfileState.SignedOut) else repo.profile(u.uid) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ProfileState.Loading)

    val characters: StateFlow<List<GameCharacter>> = user
        .flatMapLatest { u -> if (u == null) flowOf(emptyList()) else repo.characters(u.uid, ::report) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** True while a sign-in / sign-up / reset request is in flight. */
    var busy by mutableStateOf(false)
        private set
    var authError by mutableStateOf<String?>(null)
        private set
    var authInfo by mutableStateOf<String?>(null)
        private set

    /** One-off message for the snackbar. */
    var message by mutableStateOf<String?>(null)

    /** Profile editor shown full-screen from the Profile tab. */
    var editingProfile by mutableStateOf(false)

    /** Character whose inventory is open on the Characters tab. */
    var openCharacterId by mutableStateOf<String?>(null)

    private val uid: String? get() = user.value?.uid

    private fun report(msg: String) { message = msg }

    // --- Auth -------------------------------------------------------------------------------

    fun signIn(email: String, password: String) = authAction { repo.signIn(email, password) }

    fun createAccount(email: String, password: String) = authAction { repo.createAccount(email, password) }

    fun resetPassword(email: String) {
        if (!email.contains('@')) { authError = "Type your email above first."; return }
        authAction {
            repo.sendPasswordReset(email)
            authInfo = "Check your email for a link to reset your password."
        }
    }

    fun clearAuthMessages() { authError = null; authInfo = null }

    fun signOut() {
        openCharacterId = null
        editingProfile = false
        repo.signOut()
    }

    fun deleteAccount(onDone: () -> Unit) {
        viewModelScope.launch {
            try {
                repo.deleteAccount()
                openCharacterId = null
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseAuthRecentLoginRequiredException) {
                message = "For safety, sign out and back in, then delete the account again."
            } catch (e: Exception) {
                message = "Couldn't delete the account. Check your connection and try again."
            }
        }
    }

    private fun authAction(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        authError = null
        authInfo = null
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                authError = friendly(e)
            } finally {
                busy = false
            }
        }
    }

    private fun friendly(e: Exception): String = when (e) {
        is FirebaseAuthWeakPasswordException -> "Pick a stronger password (at least 6 characters)."
        is FirebaseAuthUserCollisionException -> "That email already has an account. Sign in instead."
        is FirebaseAuthInvalidUserException,
        is FirebaseAuthInvalidCredentialsException -> "That email and password don't match an account."
        is FirebaseNetworkException -> "No connection. Check your internet and try again."
        else -> "Something went wrong. Please try again."
    }

    // --- Profile & characters ---------------------------------------------------------------

    fun saveProfile(profile: Profile, isNew: Boolean) {
        val id = uid ?: return
        repo.saveProfile(id, profile, isNew, ::report)
    }

    fun addCharacter(name: String, platformId: String) {
        val id = uid ?: return
        repo.addCharacter(id, name, platformId, ::report)
    }

    fun renameCharacter(characterId: String, name: String) {
        val id = uid ?: return
        repo.renameCharacter(id, characterId, name, ::report)
    }

    fun deleteCharacter(characterId: String) {
        val id = uid ?: return
        if (openCharacterId == characterId) openCharacterId = null
        repo.deleteCharacter(id, characterId, ::report)
    }

    fun setQuantity(characterId: String, resourceId: String, qty: Long) {
        val id = uid ?: return
        repo.setQuantity(id, characterId, resourceId, qty, ::report)
    }

    companion object {
        const val MAX_CHARACTERS_PER_PLATFORM = 20
        const val MAX_PLATFORMS = 6
    }
}
