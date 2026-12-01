package edu.csuci.tweeter.data

/**
 * What a user shows about themselves on their profile.
 *
 * Screens get profiles from a [ProfileRepository].
 *
 * @property uid The user's Firebase Authentication ID, which also identifies their posts
 *     ([Post.authorUid]).
 * @property displayName The name shown on the profile and on the user's new posts.
 * @property bio What the user wrote about themselves; may be empty.
 * @property photoUrl The profile photo's `https://` URL, or empty when the user has no photo.
 * @property isPrivate Whether new followers need approval to see posts. Defaults to public.
 */
data class UserProfile(
    val uid: String,
    val displayName: String,
    val bio: String,
    val photoUrl: String,
    val isPrivate: Boolean = false
) {
    /** The profile picture: the initials of [displayName]. */
    val avatar: Avatar
        get() = Avatar(initials = initialsOf(displayName))

    companion object {
        /** The name of a user who hasn't set one. */
        const val DEFAULT_DISPLAY_NAME = "Guest"

        /** The most characters a [displayName] can have. The Firestore rules check it too. */
        const val MAX_DISPLAY_NAME_LENGTH = 30

        /** The most characters a [bio] can have. The Firestore rules check it too. */
        const val MAX_BIO_LENGTH = 150

        /** Returns the profile of user [uid] before they have set anything up. */
        fun createDefault(uid: String): UserProfile = UserProfile(
            uid = uid,
            displayName = DEFAULT_DISPLAY_NAME,
            bio = "",
            photoUrl = ""
        )
    }
}
