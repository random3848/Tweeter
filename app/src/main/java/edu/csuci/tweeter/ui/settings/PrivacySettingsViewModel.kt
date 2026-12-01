package edu.csuci.tweeter.ui.settings

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.csuci.tweeter.TweeterApplication
import edu.csuci.tweeter.data.AccountRepository
import edu.csuci.tweeter.data.PrivacyRepository
import edu.csuci.tweeter.data.ProfileRepository
import edu.csuci.tweeter.data.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Account privacy and incoming follow requests displayed in Settings.
 *
 * @property isPrivate The confirmed setting, or null while loading.
 * @property requests The profiles of pending requesters.
 * @property isChanging Whether write is running.
 * @property requestsLoading Whether requests are loading.
 * @property privacyFailed Whether reading the privacy setting failed.
 * @property requestsFailed Whether reading requests failed.
 * @property privacySaveFailed Whether saving account privacy failed.
 * @property requestActionFailed Whether accepting or declining a request failed.
 * @property isLoggedIn Whether an owner is logged in, or null before the account is checked.
 */
data class PrivacySettingsState(
    val isLoggedIn: Boolean? = null,
    val isPrivate: Boolean? = null,
    val requests: List<UserProfile> = emptyList(),
    val isChanging: Boolean = false,
    val requestsLoading: Boolean = true,
    val privacyFailed: Boolean = false,
    val requestsFailed: Boolean = false,
    val privacySaveFailed: Boolean = false,
    val requestActionFailed: Boolean = false
)

/**
 * Reads and changes the current user's privacy settings.
 *
 * @param accountRepository Identifies the current account.
 * @param privacyRepository Reads and changes privacy and requests.
 * @param profileRepository Supplies the requesters' profile information.
 */
class PrivacySettingsViewModel(
    private val accountRepository: AccountRepository,
    private val privacyRepository: PrivacyRepository,
    private val profileRepository: ProfileRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(PrivacySettingsState())
    private val reload = MutableStateFlow(0)
    private var ownerUid: String? = null
    private var changeJob: Job? = null

    private enum class ChangeAction {
        SAVE_PRIVACY,
        RESPOND_TO_REQUEST
    }

    /** The privacy setting, requests and operation status. */
    val uiState = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(accountRepository.loggedInUid, reload) { uid, _ -> uid }
                .collectLatest { uid ->
                    changeJob?.cancel()
                    ownerUid = uid
                    _uiState.value = PrivacySettingsState(
                        isLoggedIn = uid != null
                    )

                    if (uid != null) {
                        observeOwner(uid)
                    }
                }
        }
    }

    /** Retries reading privacy and incoming requests. */
    fun retry() {
        reload.value++
    }

    /** Saves a new privacy setting and waits for server confirmation. */
    fun setPrivate(isPrivate: Boolean) {
        val confirmed = uiState.value.isPrivate ?: return
        val uid = ownerUid ?: return

        if (confirmed != isPrivate) {
            change(ChangeAction.SAVE_PRIVACY) {
                privacyRepository.setPrivate(isPrivate)

                if (ownerUid == uid) {
                    _uiState.update { it.copy(isPrivate = isPrivate) }
                }
            }
        }
    }

    /** Accepts the selected pending requester. */
    fun accept(requesterUid: String) {
        if (uiState.value.requests.any { it.uid == requesterUid }) {
            change(ChangeAction.RESPOND_TO_REQUEST) {
                privacyRepository.acceptRequest(requesterUid)
            }
        }
    }

    /** Declines the selected pending requester. */
    fun decline(requesterUid: String) {
        if (uiState.value.requests.any { it.uid == requesterUid }) {
            change(ChangeAction.RESPOND_TO_REQUEST) {
                privacyRepository.declineRequest(requesterUid)
            }
        }
    }

    private suspend fun observeOwner(uid: String) = coroutineScope {
        launch {
            try {
                privacyRepository.observePrivate(uid).collect { value ->
                    _uiState.update {
                        it.copy(isPrivate = value, privacyFailed = false)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e("PrivacySettings", "Could not read privacy", error)
                _uiState.update {
                    it.copy(isPrivate = null, privacyFailed = true)
                }
            }
        }

        launch {
            try {
                combine(
                    privacyRepository.observeRequests(uid),
                    profileRepository.getProfiles()
                ) { requesters, profiles ->
                    val byUid = profiles.associateBy { it.uid }

                    requesters.map { requesterUid ->
                        byUid[requesterUid] ?: UserProfile.createDefault(requesterUid)
                    }.sortedWith(
                        compareBy<UserProfile> { it.displayName }.thenBy { it.uid }
                    )
                }.collect { requests ->
                    _uiState.update {
                        it.copy(requests = requests, requestsLoading = false)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e("PrivacySettings", "Could not read requests", error)
                _uiState.update {
                    it.copy(
                        requests = emptyList(),
                        requestsLoading = false,
                        requestsFailed = true
                    )
                }
            }
        }
    }

    private fun change(action: ChangeAction, operation: suspend () -> Unit) {
        val uid = ownerUid ?: return

        if (accountRepository.loggedInUid.value != uid || uiState.value.isChanging) {
            return
        }

        _uiState.update { state ->
            when (action) {
                ChangeAction.SAVE_PRIVACY -> {
                    state.copy(
                        isChanging = true,
                        privacySaveFailed = false
                    )
                }

                ChangeAction.RESPOND_TO_REQUEST -> {
                    state.copy(
                        isChanging = true,
                        requestActionFailed = false
                    )
                }
            }
        }

        changeJob = viewModelScope.launch {
            try {
                operation()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e("PrivacySettings", "Could not complete $action", error)

                if (ownerUid == uid) {
                    _uiState.update { state ->
                        when (action) {
                            ChangeAction.SAVE_PRIVACY -> {
                                state.copy(
                                    privacySaveFailed = true
                                )
                            }

                            ChangeAction.RESPOND_TO_REQUEST -> {
                                state.copy(
                                    requestActionFailed = true
                                )
                            }
                        }
                    }
                }
            } finally {
                if (ownerUid == uid) {
                    _uiState.update { it.copy(isChanging = false) }
                }
            }
        }
    }

    companion object {
        /** Creates this ViewModel using the app's shared repositories. */
        val factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as TweeterApplication).container

                PrivacySettingsViewModel(
                    accountRepository = container.accountRepository,
                    privacyRepository = container.privacyRepository,
                    profileRepository = container.profileRepository
                )
            }
        }
    }
}
