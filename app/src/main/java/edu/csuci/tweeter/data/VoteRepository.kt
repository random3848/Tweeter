package edu.csuci.tweeter.data

import kotlinx.coroutines.flow.Flow

/**
 * The votes on what animal posts show: the logged-in user's own, which also change the posts'
 * [Post.voteCounts], each post's counts, and the poster's reclassifying of their post, which
 * starts its votes over.
 *
 * Guests can only look: they have voted on no posts, and can't vote or reclassify.
 */
interface VoteRepository {
    /**
     * The logged-in user's votes, by the ID of the post each is on, or none while nobody is logged
     * in. A vote counts only in the [AnimalVote.round] it was cast in. Emits again whenever the
     * user changes a vote, or someone else logs in.
     */
    fun getVotes(): Flow<Map<String, AnimalVote>>

    /**
     * The votes on the post with [postId], as they change, or null once it's deleted or can't be
     * read. For a screen that shows one post's votes, since a [PostTable] keeps only what they
     * mean.
     */
    fun getVoteTally(postId: String): Flow<VoteTally?>

    /**
     * Makes the logged-in user's vote what [request] asks, moving it between the post's counts as
     * [voteCountsAfter] does. The vote it replaces is the saved one ([VoteRequest.changeFrom]), not
     * the one a screen showed, which can be older. Does nothing if the vote already is.
     *
     * @throws VoteException If the vote can't be saved, such as when nobody is logged in, the
     *     user shared the post, the post was reclassified since the request was made, or the vote
     *     would add an animal to counts that already hold [MAX_VOTED_ANIMALS] of them.
     */
    suspend fun vote(request: VoteRequest)

    /**
     * Has the logged-in user's post with [postId] name [animal] instead, giving it
     * the iNaturalist group of [animal] (or none if it has none) so its category
     * follows the new animal, which takes away its votes and its confidence
     * ([Post.confidence]) and starts its next [Post.voteRound].
     *
     * @throws VoteException If it can't be saved, such as when the user didn't
     *     share the post or it already names [animal].
     */
    suspend fun reclassify(postId: String, animal: AnimalSuggestion)
}
