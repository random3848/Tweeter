@file:OptIn(ExperimentalCoroutinesApi::class)

package edu.csuci.tweeter.ui.voting

import edu.csuci.tweeter.data.AnimalSuggestion
import edu.csuci.tweeter.data.AnimalVote
import edu.csuci.tweeter.data.FakeAccountRepository
import edu.csuci.tweeter.data.FakePostRepository
import edu.csuci.tweeter.data.FakeVoteRepository
import edu.csuci.tweeter.data.PostRepository
import edu.csuci.tweeter.data.PostTable
import edu.csuci.tweeter.data.SAMPLE_POSTS
import edu.csuci.tweeter.data.UserProfile
import edu.csuci.tweeter.data.VoteRepository
import edu.csuci.tweeter.data.VoteTally
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val POST_ID = "raccoon post"
private const val UNKNOWN_POST_ID = "unknown animal post"
private const val USER_UID = "maya"
private const val AUTHOR_UID = "jordan"
private const val AUTHOR_NAME = "Jordan Rivera"
private const val AUTHOR_INITIALS = "JR"
private const val PHOTO_URL = "https://example.com/raccoon.jpg"
private const val RACCOON = "Raccoon"
private const val POSSUM = "Possum"
private const val MAMMALS = "Mammalia"
private const val COYOTE = "Coyote"
private const val NO_ANIMAL = ""
private const val ROUND = 2

class VotingViewModelTest {
    private val storedPosts = FakePostRepository(
        initialPosts = listOf(
            SAMPLE_POSTS[0].copy(
                id = POST_ID,
                authorUid = AUTHOR_UID,
                imageUri = PHOTO_URL,
                animalType = RACCOON,
                voteRound = ROUND
            ),
            SAMPLE_POSTS[1].copy(id = UNKNOWN_POST_ID, animalType = NO_ANIMAL)
        ) + SAMPLE_POSTS
    )

    private val authorProfile =
        UserProfile.createDefault(AUTHOR_UID).copy(displayName = AUTHOR_NAME)

    // The posts as the app shows them, with their author's name from the author's profile.
    private val postRepository = object : PostRepository by storedPosts {
        override fun getPostTable(): Flow<PostTable> = storedPosts.getPostTable().map { table ->
            table.withAuthors(listOf(authorProfile))
        }
    }

    @Before
    fun useTestMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun uiState_holdsPostsPhoto() = runTest {
        val viewModel = collectedVotingViewModel()

        assertEquals(PHOTO_URL, viewModel.uiState.value.imageUri)
    }

    @Test
    fun uiState_holdsPostersInitials() = runTest {
        val viewModel = collectedVotingViewModel()

        assertEquals(AUTHOR_INITIALS, viewModel.uiState.value.posterInitials)
    }

    @Test
    fun uiState_listsPostersAnimalFirstThenVotedAnimals() = runTest {
        val votes = votesOnPost(voteCounts = mapOf(POSSUM to 2))

        val viewModel = collectedVotingViewModel(votes)

        assertEquals(listOf(RACCOON, POSSUM), viewModel.uiState.value.shares.map { it.animal })
    }

    @Test
    fun uiState_voteOfPostsRound_isBallotsVote() = runTest {
        val votes = votesOnPost(userVote = AnimalVote(POSSUM, ROUND))

        val viewModel = collectedVotingViewModel(votes)

        assertEquals(POSSUM, viewModel.uiState.value.ballot?.userVote)
    }

    @Test
    fun uiState_voteOfEarlierRound_isNotCounted() = runTest {
        val staleVote = AnimalVote(POSSUM, ROUND - 1)
        val votes = votesOnPost(userVote = staleVote)

        val viewModel = collectedVotingViewModel(votes)

        assertNull(viewModel.uiState.value.ballot?.userVote)
    }

    @Test
    fun uiState_postShown_isNotGone() = runTest {
        val viewModel = collectedVotingViewModel()

        assertFalse(viewModel.uiState.value.isPostGone)
    }

    @Test
    fun uiState_postDeleted_isGone() = runTest {
        val viewModel = collectedVotingViewModel()

        postRepository.deletePost(POST_ID)

        assertTrue(viewModel.uiState.value.isPostGone)
    }

    @Test
    fun uiState_postUnreadable_isGone() = runTest {
        val viewModel = collectedVotingViewModel(votes = FakeVoteRepository())

        assertTrue(viewModel.uiState.value.isPostGone)
    }

    @Test
    fun uiState_reclassifiedBeforeTableShowsIt_showsNewAnimalAndRound() = runTest {
        val reclassified = VoteTally(POSSUM, ROUND + 1, voteCounts = emptyMap())
        val votes = FakeVoteRepository(initialTallies = mapOf(POST_ID to reclassified))

        val uiState = collectedVotingViewModel(votes).uiState.value

        assertEquals(listOf(POSSUM), uiState.shares.map { it.animal })
        assertEquals(ROUND + 1, uiState.ballot?.round)
    }

    @Test
    fun uiState_guest_votesAsGuest() = runTest {
        val viewModel = collectedVotingViewModel(loggedInUid = null)

        assertEquals(Voter.GUEST, viewModel.uiState.value.voter)
    }

    @Test
    fun uiState_poster_votesAsPoster() = runTest {
        val viewModel = collectedVotingViewModel(loggedInUid = AUTHOR_UID)

        assertEquals(Voter.POSTER, viewModel.uiState.value.voter)
    }

    @Test
    fun uiState_otherUser_votesAsUser() = runTest {
        val viewModel = collectedVotingViewModel(loggedInUid = USER_UID)

        assertEquals(Voter.USER, viewModel.uiState.value.voter)
    }

    @Test
    fun toggleVote_noVote_votesForAnimal() = runTest {
        val viewModel = collectedVotingViewModel()

        viewModel.toggleVote(POSSUM)

        assertEquals(listOf(1, 1), viewModel.uiState.value.shares.map { it.voteCount })
        assertEquals(POSSUM, viewModel.uiState.value.ballot?.userVote)
    }

    @Test
    fun toggleVote_animalVotedFor_withdrawsVote() = runTest {
        val votes = votesOnPost(
            voteCounts = mapOf(POSSUM to 1),
            userVote = AnimalVote(POSSUM, ROUND)
        )
        val viewModel = collectedVotingViewModel(votes)

        viewModel.toggleVote(POSSUM)

        assertEquals(listOf(RACCOON), viewModel.uiState.value.shares.map { it.animal })
        assertNull(viewModel.uiState.value.ballot?.userVote)
    }

    @Test
    fun toggleVote_otherAnimalVotedFor_movesVoteToAnimal() = runTest {
        val votes = votesOnPost(
            voteCounts = mapOf(POSSUM to 1),
            userVote = AnimalVote(POSSUM, ROUND)
        )
        val viewModel = collectedVotingViewModel(votes)

        viewModel.toggleVote(RACCOON)

        assertEquals(listOf(2), viewModel.uiState.value.shares.map { it.voteCount })
        assertEquals(RACCOON, viewModel.uiState.value.ballot?.userVote)
    }

    @Test
    fun uiState_namedPost_isNotAnimalUnknown() = runTest {
        val viewModel = collectedVotingViewModel()

        assertFalse(viewModel.uiState.value.isAnimalUnknown)
    }

    @Test
    fun uiState_unknownPostWithoutMajority_isAnimalUnknown() = runTest {
        val tie = mapOf(POSSUM to 1, COYOTE to 1)
        val votes = votesOnUnknownPost(voteCounts = tie)

        val viewModel = collectedVotingViewModel(votes, postId = UNKNOWN_POST_ID)

        assertTrue(viewModel.uiState.value.isAnimalUnknown)
    }

    @Test
    fun uiState_unknownPostWithMajority_isNotAnimalUnknown() = runTest {
        val majority = mapOf(POSSUM to 2, COYOTE to 1)
        val votes = votesOnUnknownPost(voteCounts = majority)

        val viewModel = collectedVotingViewModel(votes, postId = UNKNOWN_POST_ID)

        assertFalse(viewModel.uiState.value.isAnimalUnknown)
    }

    @Test
    fun suggestAnimal_noVote_votesForAnimal() = runTest {
        val viewModel = collectedVotingViewModel(votesOnUnknownPost(), postId = UNKNOWN_POST_ID)

        viewModel.suggestAnimal(POSSUM)

        assertEquals(listOf(POSSUM), viewModel.uiState.value.shares.map { it.animal })
        assertEquals(POSSUM, viewModel.uiState.value.ballot?.userVote)
    }

    @Test
    fun suggestAnimal_animalVotedFor_keepsVote() = runTest {
        val votes = votesOnUnknownPost(
            voteCounts = mapOf(POSSUM to 1),
            userVote = AnimalVote(POSSUM, round = 0)
        )
        val viewModel = collectedVotingViewModel(votes, postId = UNKNOWN_POST_ID)

        viewModel.suggestAnimal(POSSUM)

        assertEquals(POSSUM, viewModel.uiState.value.ballot?.userVote)
    }

    @Test
    fun nameAnimal_namesPostsAnimal() = runTest {
        val votes = votesOnUnknownPost()
        val viewModel = collectedVotingViewModel(
            votes,
            loggedInUid = AUTHOR_UID,
            postId = UNKNOWN_POST_ID
        )

        val possum = AnimalSuggestion(POSSUM, MAMMALS)

        viewModel.nameAnimal(possum)

        assertEquals(
            mapOf(UNKNOWN_POST_ID to possum),
            votes.reclassifiedAnimals.value
        )
    }

    // The state follows the repositories while the test collects it, as it does in the app while
    // the voting page collects it.
    private fun TestScope.collectedVotingViewModel(
        votes: VoteRepository = votesOnPost(),
        loggedInUid: String? = USER_UID,
        postId: String = POST_ID
    ): VotingViewModel {
        val viewModel = VotingViewModel(
            postId = postId,
            postRepository = postRepository,
            postVoter = PostVoter(votes),
            accountRepository = FakeAccountRepository(initialUid = loggedInUid),
            statesDispatcher = UnconfinedTestDispatcher(testScheduler),
            sharing = SharingStarted.WhileSubscribed()
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        return viewModel
    }

    // The votes on the post, which names RACCOON in ROUND, with the user's [userVote].
    private fun votesOnPost(
        voteCounts: Map<String, Int> = emptyMap(),
        userVote: AnimalVote? = null
    ) = FakeVoteRepository(
        initialVotes = userVote?.let { mapOf(POST_ID to it) }.orEmpty(),
        initialTallies = mapOf(POST_ID to VoteTally(RACCOON, ROUND, voteCounts))
    )

    // The votes on the post that names no animal, in its first round, with the user's [userVote].
    private fun votesOnUnknownPost(
        voteCounts: Map<String, Int> = emptyMap(),
        userVote: AnimalVote? = null
    ) = FakeVoteRepository(
        initialVotes = userVote?.let { mapOf(UNKNOWN_POST_ID to it) }.orEmpty(),
        initialTallies = mapOf(UNKNOWN_POST_ID to VoteTally(NO_ANIMAL, round = 0, voteCounts))
    )
}
