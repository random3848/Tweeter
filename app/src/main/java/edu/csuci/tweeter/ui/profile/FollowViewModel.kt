package edu.csuci.tweeter.ui.profile

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.csuci.tweeter.TweeterApplication
import edu.csuci.tweeter.data.AccountRepository
import edu.csuci.tweeter.data.FollowRepository
import edu.csuci.tweeter.data.PrivacyRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The following relationship displayed on another user's profile.
 *
 * @property isFollowing Whether the viewer is an approved follower.
 * @property isRequested Whether a private account has a pending request from the viewer.
 * @property canFollow Whether the viewer may change this relationship.
 * @property isLoading Whether the relationship is loading.
 * @property isChanging Whether a relationship change is running.
 * @property hasFailed Whether reading or changing the relationship failed.
 */
data class FollowUiState(
    val isFollowing: Boolean = false,
    val isRequested: Boolean = false,
    val canFollow: Boolean = false,
    val isLoading: Boolean = false,
    val isChanging: Boolean = false,
    val hasFailed: Boolean = false
)

/**
 * Following controls for another user's profile.
 *
 * @param userUid The displayed user's ID.
 * @param accountRepository Identifies the viewer.
 * @param followRepository Reads and changes approved following relationships.
 * @param privacyRepository Reads privacy and pending requests.
 */
class FollowViewModel(
    private val userUid: String,
    private val accountRepository: AccountRepository,
    private val followRepository: FollowRepository,
    private val privacyRepository: PrivacyRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(FollowUiState())
    private var relationshipJob: Job? = null
    private var changeJob: Job? = null

    /** The relationship, loading status and errors displayed by the screen. */
    val uiState: StateFlow<FollowUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            accountRepository.loggedInUid.collectLatest { viewerUid ->
                observeRelationship(viewerUid)
            }
        }
    }

    /** Follows a public account or requests to follow a private account. */
    fun follow() {
        if (uiState.value.isFollowing || uiState.value.isRequested) {
            return
        }

        changeRelationship(followRepository::follow)
    }

    /** Removes an approved following relationship. */
    fun unfollow() {
        if (!uiState.value.isFollowing) {
            return
        }

        changeRelationship(followRepository::unfollow)
    }

    /** Cancels the viewer's pending follow request. */
    fun cancelRequest() {
        if (uiState.value.isRequested) {
            changeRelationship(privacyRepository::cancelRequest)
        }
    }

    /** Retries reading the relationship after a failure. */
    fun retry() {
        val state = uiState.value
        val viewerUid = accountRepository.loggedInUid.value

        if (!state.hasFailed || state.canFollow ||
            viewerUid == null || viewerUid == userUid
        ) {
            return
        }

        observeRelationship(viewerUid)
    }

    private fun observeRelationship(viewerUid: String?) {
        relationshipJob?.cancel()
        changeJob?.cancel()

        val canFollow = viewerUid != null && viewerUid != userUid

        _uiState.value = FollowUiState(
            canFollow = canFollow,
            isLoading = canFollow
        )

        if (viewerUid != null && canFollow) {
            relationshipJob = viewModelScope.launch {
                readRelationship(viewerUid)
            }
        }
    }

    private suspend fun readRelationship(viewerUid: String) {
        try {
            combine(
                followRepository.observeFollowing(viewerUid, userUid),
                privacyRepository.observeRequested(viewerUid, userUid),
                privacyRepository.observePrivate(userUid)
            ) { following, requested, isPrivate ->
                following to (requested && isPrivate)
            }.collect { (following, requested) ->
                if (accountRepository.loggedInUid.value == viewerUid) {
                    _uiState.update {
                        it.copy(
                            isFollowing = following,
                            isRequested = !following && requested,
                            isLoading = false
                        )
                    }
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.e("FollowViewModel", "Could not read following status", error)

            if (accountRepository.loggedInUid.value == viewerUid) {
                _uiState.update {
                    it.copy(
                        canFollow = false,
                        isLoading = false,
                        hasFailed = true
                    )
                }
            }
        }
    }

    private fun changeRelationship(operation: suspend (String) -> Unit) {
        val state = uiState.value
        val viewerUid = accountRepository.loggedInUid.value

        if (!state.canFollow || state.isLoading || state.isChanging ||
            viewerUid == null || viewerUid == userUid
        ) {
            return
        }

        _uiState.update {
            it.copy(isChanging = true, hasFailed = false)
        }

        changeJob = viewModelScope.launch {
            performChange(operation, viewerUid)
        }
    }

    private suspend fun performChange(operation: suspend (String) -> Unit, viewerUid: String) {
        try {
            operation(userUid)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.e("FollowViewModel", "Could not change following status", error)

            if (accountRepository.loggedInUid.value == viewerUid) {
                _uiState.update { it.copy(hasFailed = true) }
            }
        } finally {
            if (accountRepository.loggedInUid.value == viewerUid) {
                _uiState.update { it.copy(isChanging = false) }
            }
        }
    }

    companion object {
        /**
         * Creates following controls using the shared repositories.
         *
         * @param userUid The displayed user's ID.
         */
        fun createFactory(userUid: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as TweeterApplication).container

                FollowViewModel(
                    userUid = userUid,
                    accountRepository = container.accountRepository,
                    followRepository = container.followRepository,
                    privacyRepository = container.privacyRepository
                )
            }
        }
    }
}
