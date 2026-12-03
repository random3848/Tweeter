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

/** The following relationship displayed on another user's profile, as far as it's known. */
sealed interface FollowUiState {
    /** Whether the viewer is known to be an approved follower, who sees private accounts' posts. */
    val isFollowing: Boolean
        get() = false

    /** A viewer who is logged out or on their own profile, and so can't follow. */
    data object NotAllowed : FollowUiState

    /** Reading the relationship, which isn't known yet. */
    data object Loading : FollowUiState

    /** Reading the relationship failed; the screen says so and offers to read it again. */
    data object ReadFailed : FollowUiState

    /**
     * A known relationship, which the viewer may change.
     *
     * @property relationship Where the viewer stands with the displayed user, as last read.
     * @property isPrivate Whether the displayed user's account is private, so that following it
     *     sends a request.
     * @property change Where the viewer's last change of the relationship stands.
     */
    data class Loaded(
        val relationship: FollowRelationship,
        val isPrivate: Boolean = false,
        val change: FollowChange = FollowChange.Idle
    ) : FollowUiState {
        override val isFollowing: Boolean
            get() = relationship == FollowRelationship.FOLLOWING

        /**
         * Whether a request to follow is shown: the one a change sends or cancels, until the
         * relationship read shows it, or else the one read.
         */
        val isRequested: Boolean
            get() = (change.expected ?: relationship) == FollowRelationship.REQUESTED

        /** Whether the viewer may change the relationship now: not while a change runs. */
        val canChange: Boolean
            get() = change !is FollowChange.Running
    }
}

/** Where the viewer stands with the displayed user. */
enum class FollowRelationship {
    /** Neither following nor asking to. */
    NONE,

    /** Asking to follow a private account, which hasn't answered yet. */
    REQUESTED,

    /** An approved follower. */
    FOLLOWING
}

/** Where the viewer's last change of the relationship with the displayed user stands. */
sealed interface FollowChange {
    /**
     * The relationship the change leads to, which the screen shows until the relationship read
     * shows it too, or null to show the one read.
     */
    val expected: FollowRelationship?
        get() = null

    /** There was none, or it succeeded and the relationship read shows it. */
    data object Idle : FollowChange

    /** Waiting for the server; the Follow button is disabled meanwhile. */
    data class Running(override val expected: FollowRelationship? = null) : FollowChange

    /** Saved, but the relationship read doesn't show it yet. */
    data class Saved(override val expected: FollowRelationship) : FollowChange

    /** It failed; the screen says so, and the user can try again with the Follow button. */
    data object Failed : FollowChange
}

/**
 * Following controls for another user's profile.
 *
 * @param userUid The displayed user's ID.
 * @param accountRepository Identifies the viewer.
 * @param followRepository Reads and changes approved following relationships.
 * @param privacyRepository Reads privacy and pending requests, and cancels requests.
 */
class FollowViewModel(
    private val userUid: String,
    private val accountRepository: AccountRepository,
    private val followRepository: FollowRepository,
    private val privacyRepository: PrivacyRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow<FollowUiState>(FollowUiState.Loading)
    private var changeJob: Job? = null
    private var relationshipJob: Job? = null

    /** The relationship, loading status and errors displayed by the screen. */
    val uiState: StateFlow<FollowUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            accountRepository.loggedInUid.collectLatest { viewerUid ->
                observeRelationship(viewerUid)
            }
        }
    }

    /**
     * Follows the displayed user, or asks to if their account is private, showing the request at
     * once. Ignored while the viewer follows or asks to, and while a change runs.
     */
    fun follow() {
        val state = _uiState.value
        if (state is FollowUiState.Loaded && !state.isFollowing && !state.isRequested) {
            val expected = FollowRelationship.REQUESTED.takeIf { state.isPrivate }
            changeRelationship(state, expected, followRepository::follow)
        }
    }

    /** Unfollows the displayed user, if the viewer follows them and no change is running. */
    fun unfollow() {
        val state = _uiState.value
        if (state is FollowUiState.Loaded && state.isFollowing) {
            changeRelationship(state, expected = null, followRepository::unfollow)
        }
    }

    /**
     * Cancels the viewer's request to follow, showing it cancelled at once, if one is shown and
     * no change is running.
     */
    fun cancelRequest() {
        val state = _uiState.value
        if (state is FollowUiState.Loaded && state.isRequested) {
            changeRelationship(state, FollowRelationship.NONE, privacyRepository::cancelRequest)
        }
    }

    /** Reads the relationship again, if reading it failed. */
    fun retry() {
        if (_uiState.value == FollowUiState.ReadFailed) {
            observeRelationship(accountRepository.loggedInUid.value)
        }
    }

    private fun observeRelationship(viewerUid: String?) {
        relationshipJob?.cancel()
        changeJob?.cancel()

        val followerUid = viewerUid?.takeIf { it != userUid }
        if (followerUid == null) {
            _uiState.value = FollowUiState.NotAllowed
            return
        }

        _uiState.value = FollowUiState.Loading
        relationshipJob = viewModelScope.launch {
            readRelationship(followerUid)
        }
    }

    // The repositories throw Firestore's exceptions as well as their own, so any failure counts.
    private suspend fun readRelationship(followerUid: String) {
        try {
            combine(
                followRepository.observeFollowing(followerUid, userUid),
                privacyRepository.observeRequested(followerUid, userUid),
                privacyRepository.observePrivate(userUid),
                ::loadedRelationship
            ).collect(::showRelationship)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.e("FollowViewModel", "Could not read the following relationship", error)
            _uiState.value = FollowUiState.ReadFailed
        }
    }

    // A request counts only while the account is private: making it public approves requests.
    private fun loadedRelationship(
        isFollowing: Boolean,
        isRequested: Boolean,
        isPrivate: Boolean
    ): FollowUiState.Loaded {
        val relationship = when {
            isFollowing -> FollowRelationship.FOLLOWING
            isRequested && isPrivate -> FollowRelationship.REQUESTED
            else -> FollowRelationship.NONE
        }
        return FollowUiState.Loaded(relationship, isPrivate)
    }

    // Keeps where a change stands: the relationship is read again whenever it changes.
    private fun showRelationship(read: FollowUiState.Loaded) {
        _uiState.update { state ->
            if (state is FollowUiState.Loaded) {
                read.copy(change = settledChange(state.change, read))
            } else {
                read
            }
        }
    }

    // Stops showing what [change] expects once [read] settles it.
    private fun settledChange(change: FollowChange, read: FollowUiState.Loaded): FollowChange {
        if (!settles(read, change.expected)) {
            return change
        }

        return when (change) {
            FollowChange.Idle, FollowChange.Failed -> change
            is FollowChange.Running -> FollowChange.Running()
            is FollowChange.Saved -> FollowChange.Idle
        }
    }

    // Whether [read] shows the [expected] relationship, or one that overrides it: an approval, or
    // a public account, which takes no requests.
    private fun settles(read: FollowUiState.Loaded, expected: FollowRelationship?): Boolean =
        read.relationship == expected || read.isFollowing || !read.isPrivate

    private fun changeRelationship(
        state: FollowUiState.Loaded,
        expected: FollowRelationship?,
        operation: suspend (String) -> Unit
    ) {
        val changing = state.copy(change = FollowChange.Running(expected))
        if (state.canChange && _uiState.compareAndSet(state, changing)) {
            changeJob = viewModelScope.launch {
                performChange(operation)
            }
        }
    }

    // Cancelling a request goes to Firestore directly, so any failure counts, as when reading.
    private suspend fun performChange(operation: suspend (String) -> Unit) {
        try {
            operation(userUid)
            finishChange(::savedChange)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.e("FollowViewModel", "Could not change the following relationship", error)
            finishChange { FollowChange.Failed }
        }
    }

    // What the saved change expects stays shown until the relationship read shows it too.
    private fun savedChange(state: FollowUiState.Loaded): FollowChange {
        val expected = state.change.expected
        return if (expected == null || settles(state, expected)) {
            FollowChange.Idle
        } else {
            FollowChange.Saved(expected)
        }
    }

    // Reading the relationship may have failed while the change ran; that stays shown.
    private fun finishChange(nextChange: (FollowUiState.Loaded) -> FollowChange) {
        _uiState.update { state ->
            if (state is FollowUiState.Loaded) state.copy(change = nextChange(state)) else state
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
