@file:OptIn(ExperimentalCoroutinesApi::class)

package edu.csuci.tweeter.ui.comments

import edu.csuci.tweeter.data.Comment
import edu.csuci.tweeter.data.FakeAccountRepository
import edu.csuci.tweeter.data.FakeCommentRepository
import edu.csuci.tweeter.data.FakeProfileRepository
import edu.csuci.tweeter.data.UserProfile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val POST_ID = "post"
private const val USER_UID = "maya"
private const val USERNAME = "maya.k"
private const val COMMENT_TEXT = "Nice hawk!"
private const val NEW_USERNAME = "Maya Kim"
private const val PROFILELESS_UID = "jordan"

class CommentsViewModelTest {
    private val commentRepository = FakeCommentRepository()
    private val profileRepository = FakeProfileRepository(profiles = listOf(usersProfile()))

    @Before
    fun useTestMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun uiState_guest_cantComment() = runTest {
        val viewModel = collectedCommentsViewModel(loggedInUid = null)

        assertFalse(viewModel.uiState.value.canComment)
    }

    @Test
    fun uiState_loggedIn_canComment() = runTest {
        val viewModel = collectedCommentsViewModel(loggedInUid = USER_UID)

        assertTrue(viewModel.uiState.value.canComment)
    }

    @Test
    fun uiState_commentsCantBeRead_failsButLoggedInUserCanStillComment() = runTest {
        commentRepository.failsToRead = true

        val viewModel = collectedCommentsViewModel(loggedInUid = USER_UID)

        assertTrue(viewModel.uiState.value.hasFailed)
        assertTrue(viewModel.uiState.value.canComment)
    }

    @Test
    fun sendComment_addsTrimmedCommentUnderUsersName() = runTest {
        val viewModel = collectedCommentsViewModel(loggedInUid = USER_UID)
        viewModel.changeDraft("  $COMMENT_TEXT  ")

        viewModel.sendComment()

        val uiState = viewModel.uiState.value
        val comment = uiState.comments.single()
        assertEquals(COMMENT_TEXT, comment.text)
        assertEquals(USERNAME, uiState.authorNames[comment.authorUid])
    }

    @Test
    fun uiState_commenterRenames_showsNewNameOnEarlierComments() = runTest {
        val viewModel = collectedCommentsViewModel(loggedInUid = USER_UID)
        commentBy(USER_UID)

        profileRepository.saveProfile(usersProfile().copy(displayName = NEW_USERNAME))

        assertEquals(NEW_USERNAME, viewModel.uiState.value.authorNames[USER_UID])
    }

    @Test
    fun uiState_commenterWithoutProfile_showsDefaultName() = runTest {
        val viewModel = collectedCommentsViewModel(loggedInUid = USER_UID)

        commentBy(PROFILELESS_UID)

        assertEquals(
            UserProfile.DEFAULT_DISPLAY_NAME,
            viewModel.uiState.value.authorNames[PROFILELESS_UID]
        )
    }

    @Test
    fun uiState_matchesNamesOnNamesDispatcher() = runTest {
        val namesScheduler = TestCoroutineScheduler()
        val viewModel = collectedCommentsViewModel(
            loggedInUid = USER_UID,
            namesDispatcher = StandardTestDispatcher(namesScheduler)
        )
        commentBy(USER_UID)
        val stateBeforeNamesDispatcherRuns = viewModel.uiState.value

        namesScheduler.advanceUntilIdle()

        assertTrue(stateBeforeNamesDispatcherRuns.isLoading)
        assertEquals(USERNAME, viewModel.uiState.value.authorNames[USER_UID])
    }

    @Test
    fun sendComment_clearsDraft() = runTest {
        val viewModel = collectedCommentsViewModel(loggedInUid = USER_UID)
        viewModel.changeDraft(COMMENT_TEXT)

        viewModel.sendComment()

        assertEquals("", viewModel.draft)
    }

    @Test
    fun sendComment_blankDraft_addsNothing() = runTest {
        val viewModel = collectedCommentsViewModel(loggedInUid = USER_UID)
        viewModel.changeDraft("   ")

        viewModel.sendComment()

        assertTrue(viewModel.uiState.value.comments.isEmpty())
    }

    @Test
    fun sendComment_rejected_keepsDraft() = runTest {
        val viewModel = collectedCommentsViewModel(loggedInUid = USER_UID)
        commentRepository.failsToAdd = true
        viewModel.changeDraft(COMMENT_TEXT)

        viewModel.sendComment()

        assertEquals(COMMENT_TEXT, viewModel.draft)
        assertFalse(viewModel.isSending)
    }

    @Test
    fun changeDraft_tooLong_cutsToMaxLength() {
        val viewModel = commentsViewModel(loggedInUid = USER_UID)

        viewModel.changeDraft("a".repeat(Comment.MAX_LENGTH + 1))

        assertEquals(Comment.MAX_LENGTH, viewModel.draft.length)
    }

    private fun usersProfile(): UserProfile =
        UserProfile(uid = USER_UID, displayName = USERNAME, bio = "", photoUrl = "")

    // A comment on the post by user [uid].
    private suspend fun commentBy(uid: String) {
        commentRepository.addComment(POST_ID, authorUid = uid, text = COMMENT_TEXT)
    }

    private fun commentsViewModel(
        loggedInUid: String?,
        namesDispatcher: CoroutineDispatcher = UnconfinedTestDispatcher()
    ): CommentsViewModel = CommentsViewModel(
        postId = POST_ID,
        commentRepository = commentRepository,
        profileRepository = profileRepository,
        accountRepository = FakeAccountRepository(initialUid = loggedInUid),
        namesDispatcher = namesDispatcher,
        sharing = SharingStarted.WhileSubscribed()
    )

    // The state follows the repository while the test collects it, as it does while the screen
    // collects it in the app.
    private fun TestScope.collectedCommentsViewModel(
        loggedInUid: String?,
        namesDispatcher: CoroutineDispatcher = UnconfinedTestDispatcher(testScheduler)
    ): CommentsViewModel {
        val viewModel = commentsViewModel(loggedInUid, namesDispatcher)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        return viewModel
    }
}
