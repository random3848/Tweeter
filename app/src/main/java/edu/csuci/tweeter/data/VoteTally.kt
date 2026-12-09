package edu.csuci.tweeter.data

/**
 * The votes on what animal one post shows, as the post holds them, read together so that they
 * always belong to the same voting round.
 *
 * @property posterAnimal The animal the poster named ([Post.animalType]).
 * @property round The post's [Post.voteRound], which a new vote is cast in.
 * @property voteCounts The post's [Post.voteCounts].
 */
data class VoteTally(val posterAnimal: String, val round: Int, val voteCounts: Map<String, Int>)
