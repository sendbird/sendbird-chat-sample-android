package com.sendbird.chat.compose.data

import android.content.Context
import android.util.Log
import coil3.SingletonImageLoader
import com.sendbird.android.SendbirdChat
import com.sendbird.android.exception.SendbirdError
import com.sendbird.android.exception.SendbirdException
import com.sendbird.android.ktx.InitResult
import com.sendbird.android.ktx.extension.awaitConnect
import com.sendbird.android.ktx.extension.awaitDisconnect
import com.sendbird.android.ktx.extension.awaitUpdateCurrentUserInfo
import com.sendbird.android.ktx.extension.initFlow
import com.sendbird.android.params.InitParams
import com.sendbird.android.params.UserUpdateParams
import com.sendbird.chat.compose.push.PushSupport
import com.sendbird.chat.compose.ui.runCatchingCancellable
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface SessionState {
    /** The saved user is being connected. */
    data object Connecting : SessionState

    /** `connect` returned a user, from the server or, while offline, from the local cache. */
    data object Connected : SessionState

    /**
     * Connecting the saved user failed for a reason that can pass, such as no network while no
     * user is cached yet. The saved user is kept, so the user can retry.
     */
    data class ConnectFailed(val error: Exception) : SessionState

    /** No saved user, the server rejected the saved user, or the user logged out. */
    data object LoggedOut : SessionState
}

/**
 * Screens never call `SendbirdChat.init` or `connect` directly. They go through this class so that
 * the push token registration always follows the same rules after every connect.
 *
 * Screens that use the SDK wait for [SessionState.Connected]. A collection created before
 * `connect` returns belongs to no user, and the SDK disposes it as soon as the user connects.
 */
class ChatSession(
    private val context: Context,
    private val preferences: AppPreferences,
    private val push: PushSupport,
    private val appScope: CoroutineScope,
    private val onSignedOut: () -> Unit,
) {
    /** Completes with the error when the SDK could not start. Touched only on the main thread. */
    private lateinit var init: Deferred<SendbirdException?>
    private var restoreStarted = false
    private var logoutJob: Job? = null
    private var nicknameJob: Job? = null

    private val _state = MutableStateFlow<SessionState>(SessionState.Connecting)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    /**
     * The channel of a tapped notification, until the app has opened it. Kept here rather than in
     * the activity so that it survives a configuration change while the saved user still connects,
     * and so that logout can drop it.
     */
    private val _pendingChannelUrl = MutableStateFlow<String?>(null)
    val pendingChannelUrl: StateFlow<String?> = _pendingChannelUrl.asStateFlow()

    fun openChannelWhenReady(channelUrl: String) {
        _pendingChannelUrl.value = channelUrl
    }

    fun onPendingChannelOpened() {
        _pendingChannelUrl.value = null
    }

    /** True while the SDK upgrades its local database during init, which can take a while. */
    private val _isMigrating = MutableStateFlow(false)
    val isMigrating: StateFlow<Boolean> = _isMigrating.asStateFlow()

    fun initialize() {
        init = startInit()
    }

    // Main.immediate: SendbirdChat.init() runs synchronously inside onCreate, before any
    // Activity, Service or push callback can touch the SDK.
    private fun startInit(): Deferred<SendbirdException?> = appScope.async(Dispatchers.Main.immediate) {
        var retryDelayMillis = INIT_RETRY_DELAY_MILLIS
        repeat(MAX_INIT_ATTEMPTS - 1) {
            val error = initOnce() ?: return@async null
            Log.w(TAG, "SendbirdChat.init() could not start the SDK. Retrying", error)
            delay(retryDelayMillis)
            retryDelayMillis *= 2
        }
        initOnce()
    }

    /**
     * Returns the error when the SDK could not start. It then asks to call init() again, and until
     * then connect() throws. Other failures don't stop the app: when the local database cannot be
     * opened, the SDK deletes it and keeps working without local caching.
     */
    private suspend fun initOnce(): SendbirdException? {
        val params = InitParams(appId = APP_ID, context = context, useCaching = true)
        var notStarted: SendbirdException? = null
        SendbirdChat.initFlow(params)
            .catch { e ->
                if (e is SendbirdException && e.code == SendbirdError.ERR_INITIALIZATION_CANCELED) {
                    notStarted = e
                } else {
                    Log.e(TAG, "SendbirdChat.init() failed", e)
                }
            }
            .collect { result -> if (result == InitResult.Migrating) _isMigrating.value = true }
        _isMigrating.value = false
        // After ERR_INITIALIZATION_CANCELED, the SDK can report success for the next init() with the
        // same params without having started, and connect() then throws. isInitialized tells.
        if (notStarted == null && !SendbirdChat.isInitialized) {
            notStarted = SendbirdException(
                "SendbirdChat.init() finished, but the SDK did not start.",
                SendbirdError.ERR_INITIALIZATION_CANCELED,
            )
        }
        return notStarted
    }

    /** When the SDK could not start, init runs again for the next connect, such as a retry. */
    private suspend fun awaitInitialized() {
        val current = init
        val error = current.await() ?: return
        if (current === init) init = startInit()
        throw error
    }

    /**
     * Connects the saved user once per process. It does not belong to the splash screen: after a
     * process death the system restores the back stack, so any screen can come first.
     * It is called by the activity rather than at process start, because a push can start the
     * process without any screen to show.
     */
    fun restore() {
        if (restoreStarted) return
        restoreStarted = true
        appScope.launch { connectSavedUser() }
    }

    fun retryConnect() {
        if (_state.value !is SessionState.ConnectFailed) return
        _state.value = SessionState.Connecting
        appScope.launch { connectSavedUser() }
    }

    private suspend fun connectSavedUser() {
        val settings = preferences.current()
        if (!settings.isLoggedIn) {
            _state.value = SessionState.LoggedOut
            return
        }
        try {
            connect(settings.userId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Connecting the saved user failed", e)
            if (e is SendbirdException && e.code in REJECTED_USER_ERRORS) {
                // Unregistering the push token needs the connection the server just refused.
                signOut()
            } else {
                _state.value = SessionState.ConnectFailed(e)
            }
        }
    }

    /**
     * With local caching enabled, `awaitConnect` also succeeds without a socket when a cached user
     * exists (offline start). The app shows cached channels then, and the SDK keeps connecting by
     * itself. The nickname update needs the server, so it waits for that connection.
     */
    suspend fun connect(userId: String, nickname: String? = null) {
        awaitInitialized()
        val authUser = SendbirdChat.awaitConnect(userId)
        var savedNickname = authUser.user.nickname
        if (!nickname.isNullOrBlank() && nickname != savedNickname) {
            if (authUser.socketConnected) {
                SendbirdChat.awaitUpdateCurrentUserInfo(UserUpdateParams().apply { this.nickname = nickname })
                savedNickname = nickname
            } else {
                updateNicknameWhenConnected(nickname)
            }
        }
        preferences.saveUser(userId, savedNickname)
        // Logout unregisters the push handler, so every connect must register it again.
        push.register()
        _state.value = SessionState.Connected
    }

    /** After an offline start, the SDK reports its first connection as a reconnection. */
    private fun updateNicknameWhenConnected(nickname: String) {
        nicknameJob?.cancel()
        nicknameJob = appScope.launch {
            connections().first()
            runCatchingCancellable {
                SendbirdChat.awaitUpdateCurrentUserInfo(UserUpdateParams().apply { this.nickname = nickname })
            }
                .onSuccess { preferences.setNickname(nickname) }
                .onFailure { Log.w(TAG, "Updating the nickname failed", it) }
        }
    }

    /**
     * Starts logging out, or returns the logout already running. Call it on the main thread.
     * It runs in [appScope] because the SDK disconnects and clears its user and cache even if the
     * caller's screen closes midway, so the app must still clear its saved user and move to
     * [SessionState.LoggedOut].
     *
     * Unregistering is best effort, so logout also finishes offline. When it fails, the server keeps
     * this device's token for the user and the device can still receive that user's pushes.
     * The push handler of the push notification samples drops them while logged out.
     */
    fun logout(): Job = logoutJob?.takeIf { it.isActive } ?: appScope.launch {
        try {
            push.unregister()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Unregistering the push token failed", e)
        }
        signOut()
    }.also { logoutJob = it }

    private suspend fun signOut() {
        nicknameJob?.cancel()
        SendbirdChat.awaitDisconnect()
        preferences.clearUser()
        // Logout cleared the SDK cache, so no pending or failed message needs a copy any more.
        context.clearUploads()
        // The image cache holds the files and profile images of the user's channels.
        val imageLoader = SingletonImageLoader.get(context)
        imageLoader.memoryCache?.clear()
        withContext(Dispatchers.IO) { imageLoader.diskCache?.clear() }
        push.onSignedOut(context)
        onSignedOut()
        _pendingChannelUrl.value = null
        _state.value = SessionState.LoggedOut
    }

    companion object {
        /** The application of these samples. Replace it with the app ID of your own application. */
        const val APP_ID = "9636C4B7-4F4E-4024-A076-B531C21EF4AF"
        private const val TAG = "ChatSession"
        private const val MAX_INIT_ATTEMPTS = 3
        private const val INIT_RETRY_DELAY_MILLIS = 1000L

        /**
         * The connect errors for which the SDK also refuses to start offline from its cached user
         * (`isClearUserDataErrorCode` in sendbird-auth). Retrying cannot help, so the user must
         * log in again.
         */
        private val REJECTED_USER_ERRORS = setOf(
            SendbirdError.ERR_USER_DEACTIVATED,
            SendbirdError.ERR_USER_NOT_EXIST,
            SendbirdError.ERR_INVALID_TOKEN,
            SendbirdError.ERR_SESSION_TOKEN_REVOKED,
        )
    }
}
