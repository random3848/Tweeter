package edu.csuci.tweeter.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * A [VoteRepository] for tests, holding the logged-in user's votes in memory, starting with
 * [initialVotes], and the votes on each post, starting with [initialTallies]. A vote is worked out
 * from the saved one and moves between the post's counts as Firestore's would
 * ([VoteRequest.changeFrom], [voteCountsAfter]), refusing an animal past the cap. A post with no
 * tally here counts as unreadable ([getVoteTally] is null); a vote on it is taken to be in the
 * request's round, and changes only the user's votes. Each reclassification is also recorded in
 * [reclassifiedAnimals], since the post repository holds the posts.
 * The group each vote sends is recorded in [votedGroups].
 */
class FakeVoteRepository(
    initialVotes: Map<String, AnimalVote> = emptyMap(),
    initialTallies: Map<String, VoteTally> = emptyMap()
) : VoteRepository {
    private val votes = MutableStateFlow(initialVotes)
    private val tallies = MutableStateFlow(initialTallies)
    private val _reclassifiedAnimals = MutableStateFlow(emptyMap<String, AnimalSuggestion>())

    /** The animal each reclassified post now names, by the post's ID. */
    val reclassifiedAnimals: StateFlow<Map<String, AnimalSuggestion>> =
        _reclassifiedAnimals.asStateFlow()
    private val _votedGroups = MutableStateFlow(emptyMap<String, String>())

    /** The group the latest vote on each post sent, by the post's ID; empty when it sent none. */
    val votedGroups: StateFlow<Map<String, String>> = _votedGroups.asStateFlow()

    override fun getVotes(): Flow<Map<String, AnimalVote>> = votes

    override fun getVoteTally(postId: String): Flow<VoteTally?> =
        tallies.map { postTallies -> postTallies[postId] }

    override suspend fun vote(request: VoteRequest) {
        val tally = tallies.value[request.postId]
        val postRound = tally?.round ?: request.round
        val change = request.changeFrom(votes.value[request.postId], postRound) ?: return
        val countsAfter = voteCountsAfter(change, tally?.voteCounts.orEmpty())
        votes.update { current -> current.withVoteOf(change) }
        _votedGroups.update { it + (request.postId to change.iconicTaxonName) }
        if (tally != null) {
            tallies.update { it + (request.postId to tally.copy(voteCounts = countsAfter)) }
        }
    }

    override suspend fun reclassify(postId: String, animal: AnimalSuggestion) {
        _reclassifiedAnimals.update { it + (postId to animal) }
        val tally = tallies.value[postId] ?: return
        val reclassified = VoteTally(animal.name, tally.round + 1, voteCounts = emptyMap())
        tallies.update { it + (postId to reclassified) }
    }

    private fun Map<String, AnimalVote>.withVoteOf(change: VoteChange): Map<String, AnimalVote> {
        val newAnimal = change.newAnimal ?: return this - change.postId
        return this + (change.postId to AnimalVote(newAnimal, change.round))
    }
}
