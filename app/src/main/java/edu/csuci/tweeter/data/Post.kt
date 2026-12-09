package edu.csuci.tweeter.data

import java.time.Instant

/**
 * A photo of something in nature that a user shared, with where and when it was taken.
 *
 * Feed shows posts as a list and Map shows them as pins, so this is the one shape every screen
 * agrees on. Screens get posts from a [PostRepository].
 *
 * @property id Unique among all posts.
 * @property authorUid The poster's Firebase Authentication ID ([UserProfile.uid]), so their
 *     profile can list their posts. Every post has one: the rules let only a logged-in user
 *     share a post, as themselves, and posts are read by their author. Screens show the poster's
 *     name and photo from that profile, as it is now ([PostTable.withAuthors]), so a post doesn't
 *     keep a copy of them.
 * @property locationName A human-readable place, such as "Library, oak tree". It is a label for
 *     people; [latitude] and [longitude] are where the pin goes.
 * @property latitude Where the photo was taken, in degrees.
 * @property longitude Where the photo was taken, in degrees.
 * @property imageUri The photo, as a URI string (`content://` from the photo picker, or
 *     `https://` once photos are stored online). Empty when there is no photo yet.
 * @property caption What the poster wrote about the photo; may be empty.
 * @property likeCount How many users liked the post.
 * @property commentCount How many comments the post has.
 * @property isLiked Whether the signed-in user liked the post.
 * @property isBookmarked Whether the signed-in user saved the post.
 * @property timestamp When the post was shared. Screens show it as relative time ("12 minutes
 *     ago").
 * @property animalType The animal identified by the poster; empty when unspecified.
 * @property confidence Identification confidence from [MIN_CONFIDENCE] to [MAX_CONFIDENCE], or
 *     null when unspecified.
 * @property iconicTaxonName The iNaturalist group of [animalType], such as "Aves", which decides
 *     its [PostCategory]; empty when unspecified, as for posts shared before it was saved.
 * @property voteCounts How many users voted for each animal, by its name, on what animal the post
 *     shows, in the current [voteRound]. The poster's own vote, for [animalType], isn't counted.
 * @property voteRound How many times the poster reclassified the post: naming another animal
 *     starts a new round of votes, and votes from earlier rounds no longer count.
 * @property voteGroups The iNaturalist group of each animal in [voteCounts], by its name. An
 *     animal missing here has no known group, as for votes cast before groups were saved.
 * @throws IllegalArgumentException If [confidence] is outside that range, so that no screen, table
 *     or repository gets a post with one.
 */
data class Post(
    val id: String,
    val authorUid: String,
    val locationName: String,
    val latitude: Double,
    val longitude: Double,
    val imageUri: String,
    val caption: String,
    val likeCount: Int,
    val commentCount: Int,
    val isLiked: Boolean,
    val isBookmarked: Boolean,
    val timestamp: Instant,
    val animalType: String = "",
    val confidence: Int? = null,
    val iconicTaxonName: String = "",
    val voteCounts: Map<String, Int> = emptyMap(),
    val voteRound: Int = 0,
    val voteGroups: Map<String, String> = emptyMap()
) {
    init {
        require(confidence == null || confidence in MIN_CONFIDENCE..MAX_CONFIDENCE) {
            "Confidence $confidence isn't from $MIN_CONFIDENCE to $MAX_CONFIDENCE"
        }
    }

    /** The range of [confidence]. */
    companion object {
        /** The lowest [confidence]: a guess. */
        const val MIN_CONFIDENCE = 1

        /** The highest [confidence]: sure. */
        const val MAX_CONFIDENCE = 5
    }
}
