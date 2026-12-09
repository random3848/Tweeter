package edu.csuci.tweeter.data

/**
 * What the logged-in user asks their vote on one post's animal to be, as a voting screen makes it
 * from the [PostBallot] it shows.
 *
 * @property postId The post voted on.
 * @property round The post's [Post.voteRound] the screen showed, which the vote is cast in.
 * @property animal The animal to vote for, or null to take the vote back.
 * @property iconicTaxonName The iNaturalist group of [animal], saved with the post's votes for
 *     it; empty when unknown, or when the vote is for an animal that already has votes.
 */
data class VoteRequest(
    val postId: String,
    val round: Int,
    val animal: String?,
    val iconicTaxonName: String = ""
)

/**
 * Returns the change that makes the user's vote name [VoteRequest.animal], from their [savedVote]
 * on the post as it's saved, or null if it already does. The saved vote can be newer than the one
 * the screen showed, which a vote saved a moment ago isn't in yet. A saved vote of an earlier round
 * doesn't count.
 *
 * @param postRound The post's [Post.voteRound] as it's saved.
 * @throws VoteException If the post is no longer in [VoteRequest.round]: the poster reclassified it
 *     after the screen showed it, so the vote was about an animal it no longer names.
 */
fun VoteRequest.changeFrom(savedVote: AnimalVote?, postRound: Int): VoteChange? {
    if (postRound != round) {
        throw VoteException(
            IllegalStateException("Post $postId is in round $postRound, not the voted round $round")
        )
    }

    val previousAnimal = savedVote?.takeIf { vote -> vote.round == round }?.animal
    return if (previousAnimal == animal) {
        null
    } else {
        VoteChange(postId, round, previousAnimal, animal, iconicTaxonName)
    }
}
