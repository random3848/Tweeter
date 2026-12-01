package edu.csuci.tweeter.ui.profile

import edu.csuci.tweeter.data.AccountRepository
import edu.csuci.tweeter.data.FakePrivacyRepository
import edu.csuci.tweeter.data.FollowException
import edu.csuci.tweeter.data.FollowRepository
import edu.csuci.tweeter.data.PrivacyRepository
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private val NOT_FOLLOWING = FollowUiState.Loaded(FollowRelationship.NONE)
private val FOLLOWING = FollowUiState.Loaded(FollowRelationship.FOLLOWING)
private val PRIVATE_NOT_FOLLOWING = FollowUiState.Loaded(FollowRelationship.NONE, isPrivate = true)
private val PRIVATE_REQUESTED =
    FollowUiState.Loaded(FollowRelationship.REQUESTED, isPrivate = true)

@OptIn(ExperimentalCoroutinesApi::class)
class FollowViewModelTest {
    private val accountRepository = FakeAccountRepository(VIEWER_UID)
    private val followRepository = FakeFollowRepository()
    private val privacyRepository = FakePrivacyRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun follow_otherUser_createsRelationship() {
        val viewModel = createViewModel()

        viewModel.follow()

        assertEquals(OTHER_UID, followRepository.followedUid)
        assertEquals(FOLLOWING, viewModel.uiState.value)
    }

    @Test
    fun unfollow_followedUser_removesRelationship() {
        followRepository.following.value = true
        val viewModel = createViewModel()

        viewModel.unfollow()

        assertEquals(OTHER_UID, followRepository.unfollowedUid)
        assertEquals(NOT_FOLLOWING, viewModel.uiState.value)
    }

    @Test
    fun follow_ownProfile_doesNotCreateRelationship() {
        val viewModel = createViewModel(userUid = VIEWER_UID)

        viewModel.follow()

        assertEquals(FollowUiState.NotAllowed, viewModel.uiState.value)
        assertEquals(null, followRepository.followedUid)
    }

    @Test
    fun follow_loggedOut_doesNotCreateRelationship() {
        accountRepository.loggedInUid.value = null
        val viewModel = createViewModel()

        viewModel.follow()

        assertEquals(FollowUiState.NotAllowed, viewModel.uiState.value)
        assertEquals(null, followRepository.followedUid)
    }

    @Test
    fun observeFollowing_failure_showsErrorAndBlocksChanges() {
        followRepository.readFails.value = true
        val viewModel = createViewModel()

        assertEquals(FollowUiState.ReadFailed, viewModel.uiState.value)

        viewModel.follow()

        assertEquals(null, followRepository.followedUid)
    }

    @Test
    fun observeRequested_failure_showsError() {
        val viewModel = createViewModel(
            privacyRepository = object : PrivacyRepository by privacyRepository {
                override fun observeRequested(requesterUid: String, ownerUid: String) =
                    flow<Boolean> { throw IOException("Could not read the request") }
            }
        )

        assertEquals(FollowUiState.ReadFailed, viewModel.uiState.value)
    }

    @Test
    fun retry_afterReadFailure_loadsRelationshipAndKeepsListening() {
        followRepository.readFails.value = true
        val viewModel = createViewModel()

        assertEquals(FollowUiState.ReadFailed, viewModel.uiState.value)

        followRepository.readFails.value = false
        followRepository.following.value = true
        viewModel.retry()

        assertEquals(2, followRepository.observeCount)
        assertEquals(FOLLOWING, viewModel.uiState.value)

        followRepository.following.value = false

        assertEquals(NOT_FOLLOWING, viewModel.uiState.value)
    }

    @Test
    fun follow_whileChanging_blocksChangesAndIgnoresSecondTap() {
        followRepository.holdChanges()
        val viewModel = createViewModel()
        viewModel.follow()

        viewModel.follow()
        viewModel.unfollow()

        assertEquals(1, followRepository.changeCount)
        assertEquals(
            NOT_FOLLOWING.copy(change = FollowChange.Running()),
            viewModel.uiState.value
        )
    }

    @Test
    fun follow_changeFinishes_allowsChangesAgain() {
        followRepository.holdChanges()
        val viewModel = createViewModel()
        viewModel.follow()

        followRepository.finishChanges()

        assertEquals(FOLLOWING, viewModel.uiState.value)
    }

    @Test
    fun follow_failure_showsErrorAndAllowsTryingAgain() {
        followRepository.changeFails = true
        val viewModel = createViewModel()

        viewModel.follow()

        assertEquals(NOT_FOLLOWING.copy(change = FollowChange.Failed), viewModel.uiState.value)
    }

    @Test
    fun unfollow_failure_showsErrorAndKeepsFollowing() {
        followRepository.following.value = true
        followRepository.changeFails = true
        val viewModel = createViewModel()

        viewModel.unfollow()

        assertEquals(FOLLOWING.copy(change = FollowChange.Failed), viewModel.uiState.value)
    }

    @Test
    fun retry_afterChangeFailure_doesNotReadAgain() {
        followRepository.changeFails = true
        val viewModel = createViewModel()
        viewModel.follow()

        viewModel.retry()

        assertEquals(1, followRepository.observeCount)
        assertEquals(NOT_FOLLOWING.copy(change = FollowChange.Failed), viewModel.uiState.value)
    }

    @Test
    fun follow_afterChangeFailure_triesAgainAndClearsError() {
        followRepository.changeFails = true
        val viewModel = createViewModel()
        viewModel.follow()
        followRepository.changeFails = false

        viewModel.follow()

        assertEquals(2, followRepository.changeCount)
        assertEquals(FOLLOWING, viewModel.uiState.value)
    }

    @Test
    fun observeFollowing_failureWhileChanging_showsRetryAndBlocksChanges() {
        followRepository.holdChanges()
        val viewModel = createViewModel()
        viewModel.follow()

        followRepository.readFails.value = true
        viewModel.follow()

        assertEquals(1, followRepository.changeCount)
        assertEquals(FollowUiState.ReadFailed, viewModel.uiState.value)
    }

    @Test
    fun observeFollowing_failureWhileChanging_keepsShowingRetryAfterChangeFinishes() {
        followRepository.holdChanges()
        val viewModel = createViewModel()
        viewModel.follow()
        followRepository.readFails.value = true

        followRepository.finishChanges()

        assertEquals(OTHER_UID, followRepository.followedUid)
        assertEquals(FollowUiState.ReadFailed, viewModel.uiState.value)
    }

    @Test
    fun retry_afterReadFailureWhileChanging_loadsChangedRelationship() {
        followRepository.holdChanges()
        val viewModel = createViewModel()
        viewModel.follow()
        followRepository.readFails.value = true
        followRepository.finishChanges()
        followRepository.readFails.value = false

        viewModel.retry()

        assertEquals(2, followRepository.observeCount)
        assertEquals(FOLLOWING, viewModel.uiState.value)
    }

    @Test
    fun pendingRequest_canBeCancelledWithoutFollowing() {
        privacyRepository.privateAccount.value = true
        privacyRepository.requested.value = true
        val viewModel = createViewModel()
        viewModel.follow()

        viewModel.cancelRequest()

        assertEquals(null, followRepository.followedUid)
        assertEquals(PRIVATE_NOT_FOLLOWING, viewModel.uiState.value)
    }

    @Test
    fun follow_privateAccount_showsRequestWhileSending() {
        privacyRepository.privateAccount.value = true
        followRepository.holdChanges()
        val viewModel = createViewModel()

        viewModel.follow()

        assertTrue(requestShownBy(viewModel))
    }

    @Test
    fun follow_privateAccountRequestSent_showsRequestBeforeReadShowsIt() {
        privacyRepository.privateAccount.value = true
        followRepository.followsAtOnce = false
        val viewModel = createViewModel()

        viewModel.follow()

        assertTrue(requestShownBy(viewModel))
    }

    @Test
    fun follow_privateAccountRequestSent_settlesOnceReadShowsIt() {
        privacyRepository.privateAccount.value = true
        followRepository.followsAtOnce = false
        val viewModel = createViewModel()
        viewModel.follow()

        privacyRepository.requested.value = true

        assertEquals(PRIVATE_REQUESTED, viewModel.uiState.value)
    }

    @Test
    fun follow_privateAccountFails_showsNoRequest() {
        privacyRepository.privateAccount.value = true
        followRepository.changeFails = true
        val viewModel = createViewModel()

        viewModel.follow()

        assertEquals(
            PRIVATE_NOT_FOLLOWING.copy(change = FollowChange.Failed),
            viewModel.uiState.value
        )
    }

    @Test
    fun follow_requestApprovedBeforeReadShowsIt_showsFollowing() {
        privacyRepository.privateAccount.value = true
        followRepository.followsAtOnce = false
        val viewModel = createViewModel()
        viewModel.follow()

        followRepository.following.value = true

        assertEquals(
            FollowUiState.Loaded(FollowRelationship.FOLLOWING, isPrivate = true),
            viewModel.uiState.value
        )
    }

    @Test
    fun cancelRequest_failure_showsRequestAgainAndError() {
        privacyRepository.privateAccount.value = true
        privacyRepository.requested.value = true
        val viewModel = createViewModel(
            privacyRepository = object : PrivacyRepository by privacyRepository {
                override suspend fun cancelRequest(ownerUid: String) =
                    throw IOException("Could not cancel the request")
            }
        )

        viewModel.cancelRequest()

        assertEquals(PRIVATE_REQUESTED.copy(change = FollowChange.Failed), viewModel.uiState.value)
    }

    private fun requestShownBy(viewModel: FollowViewModel): Boolean =
        (viewModel.uiState.value as? FollowUiState.Loaded)?.isRequested == true

    private fun createViewModel(
        userUid: String = OTHER_UID,
        privacyRepository: PrivacyRepository = this.privacyRepository
    ): FollowViewModel = FollowViewModel(
        userUid = userUid,
        accountRepository = accountRepository,
        followRepository = followRepository,
        privacyRepository = privacyRepository
    )

    private class FakeFollowRepository : FollowRepository {
        val following = MutableStateFlow(false)
        val readFails = MutableStateFlow(false)
        var changeFails: Boolean = false

        // Whether following makes the viewer a follower at once, as for a public account, rather
        // than sending a request the test answers.
        var followsAtOnce: Boolean = true
        var followedUid: String? = null
        var unfollowedUid: String? = null
        var observeCount: Int = 0
        var changeCount: Int = 0
        private var changesAnswered = CompletableDeferred(Unit)

        // Follows and unfollows wait until finishChanges(), like requests the server hasn't
        // answered yet.
        fun holdChanges() {
            changesAnswered = CompletableDeferred()
        }

        fun finishChanges() {
            changesAnswered.complete(Unit)
        }

        override fun observeFollowing(followerUid: String, followedUid: String): Flow<Boolean> =
            flow {
                observeCount++
                emitAll(
                    combine(following, readFails) { isFollowing, fails ->
                        if (fails) {
                            throw FollowException(IllegalStateException("Could not read following"))
                        }
                        isFollowing
                    }
                )
            }

        override fun observeFollowerCount(userUid: String): Flow<Int> =
            kotlinx.coroutines.flow.flowOf(0)

        override fun observeFollowingCount(userUid: String): Flow<Int> =
            kotlinx.coroutines.flow.flowOf(0)

        override fun observeFollowedUids(followerUid: String): Flow<Set<String>> =
            error("Not used by FollowViewModel")

        override suspend fun follow(userUid: String) {
            answerChange()
            followedUid = userUid
            if (followsAtOnce) {
                following.value = true
            }
        }

        override suspend fun unfollow(userUid: String) {
            answerChange()
            unfollowedUid = userUid
            following.value = false
        }

        private suspend fun answerChange() {
            changeCount++
            changesAnswered.await()
            if (changeFails) {
                throw FollowException(IllegalStateException("Could not change following"))
            }
        }
    }

    private class FakeAccountRepository(uid: String?) : AccountRepository {
        override val loggedInUid = MutableStateFlow(uid)

        override suspend fun logIn(email: String, password: String) = Unit

        override suspend fun createAccount(email: String, password: String) = Unit

        override suspend fun logOut() = Unit

        override suspend fun resetPassword(email: String) = Unit
    }

    private companion object {
        const val VIEWER_UID = "viewer"
        const val OTHER_UID = "other-user"
    }
}
