package app.mamenglish.data.account

import android.app.Activity
import android.util.Log
import app.mamenglish.data.dictionary.SearchHistory
import app.mamenglish.data.sync.CloudSync
import app.mamenglish.data.vocab.VocabPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the app shell shows: sign-in, a restore step, or the app itself. */
sealed interface Session {
    data object Starting : Session
    data class NeedsSignIn(val configured: Boolean) : Session
    data object Restoring : Session
    /** The first merge with the cloud needs the network; the learner can retry or continue offline. */
    data class RestoreFailed(val user: AccountUser) : Session
    data class Ready(val user: AccountUser?) : Session
}

/**
 * Owns the account lifecycle on this device. Local data belongs to one account at a time: when a
 * different account signs in, or on sign-out, the device is wiped before anything else happens,
 * so two learners sharing a phone never see each other's progress.
 */
class SessionManager(
    private val auth: AuthRepository,
    private val profile: ProfileRepository,
    private val cloud: CloudSync,
    private val clearDatabase: suspend () -> Unit,
    private val vocabPrefs: VocabPrefs,
    private val history: SearchHistory,
    private val scope: CoroutineScope,
    /** Debug builds without Firebase config may skip sign-in so the app stays testable. */
    private val allowGuest: Boolean,
) {
    private val _session = MutableStateFlow<Session>(Session.Starting)
    val session: StateFlow<Session> = _session.asStateFlow()
    private val lock = Mutex()
    private var guest = false

    init {
        scope.launch {
            auth.state.collect { s ->
                when (s) {
                    AuthState.Loading -> Unit
                    AuthState.NotConfigured -> if (!guest) _session.value = Session.NeedsSignIn(configured = false)
                    AuthState.SignedOut -> {
                        cloud.uid = null
                        _session.value = Session.NeedsSignIn(configured = true)
                    }
                    is AuthState.SignedIn -> prepare(s.user)
                }
            }
        }
    }

    suspend fun signIn(activity: Activity) = auth.signIn(activity)

    /** Debug-only escape hatch when Firebase isn't configured. */
    fun continueAsGuest() {
        if (!allowGuest) return
        guest = true
        _session.value = Session.Ready(null)
    }

    fun retryRestore() {
        (_session.value as? Session.RestoreFailed)?.let { scope.launch { prepare(it.user) } }
    }

    /** Uses whatever is on the device; the merge runs again on the next launch. */
    fun continueOffline() {
        (_session.value as? Session.RestoreFailed)?.let { _session.value = Session.Ready(it.user) }
    }

    private suspend fun prepare(user: AccountUser) = lock.withLock {
        val last = profile.lastUid.first()
        if (last != null && last != user.uid) wipeDevice()
        profile.setLastUid(user.uid)
        cloud.uid = user.uid
        if (profile.restoredUid.first() == user.uid) {
            _session.value = Session.Ready(user)
            // Pick up what other devices learned since the last pull, without blocking the app.
            scope.launch { pull(user, profile.lastPullAt.first()) }
            return@withLock
        }
        _session.value = Session.Restoring
        val ok = pull(user, since = null)
        if (ok) {
            profile.setRestoredUid(user.uid)
            _session.value = Session.Ready(user)
        } else {
            _session.value = Session.RestoreFailed(user)
        }
    }

    private suspend fun pull(user: AccountUser, since: Long?): Boolean {
        val started = System.currentTimeMillis()
        val ok = runCatching { cloud.restore(user, since) }.onFailure { Log.w(TAG, "pull failed", it) }.getOrDefault(false)
        if (ok) profile.setLastPullAt(started)
        return ok
    }

    /** True if everything was uploaded before signing out; false means unsynced work was discarded. */
    suspend fun hasUnsyncedWork(): Boolean = !cloud.flush()

    suspend fun signOut() = lock.withLock {
        cloud.flush()
        cloud.uid = null
        auth.signOut()
        wipeDevice()
        cloud.clearCache()
    }

    private suspend fun wipeDevice() = withContext(Dispatchers.IO) {
        clearDatabase()
        profile.clear()
        vocabPrefs.clear()
        history.clear()
    }

    private companion object {
        const val TAG = "Session"
    }
}
