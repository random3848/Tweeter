package edu.csuci.tweeter.data

import java.util.Arrays

/**
 * How a [PostTable] shows each post's author, as their profile has it now: three columns indexed
 * by the post's row, like the table's own.
 *
 * Posts store only their author's ID, so a user who renames themselves or changes their photo
 * shows the new name and photo on every post they shared before.
 */
internal class PostAuthors private constructor(
    private val names: Array<String>,
    private val initials: Array<String>,
    private val photoUrls: Array<String>
) {
    /** The [UserProfile.displayName] of the author of the post in [row]. */
    fun name(row: Int): String = names[row]

    /** The initials of the [UserProfile.avatar] of the author of the post in [row]. */
    fun initials(row: Int): String = initials[row]

    /** The [UserProfile.photoUrl] of the author of the post in [row]. */
    fun photoUrl(row: Int): String = photoUrls[row]

    /** Whether [other] shows the same authors in rows 0 until [size]. */
    fun holdSameAuthors(other: PostAuthors, size: Int): Boolean =
        haveSameRows(names, other.names, size) &&
            haveSameRows(initials, other.initials, size) &&
            haveSameRows(photoUrls, other.photoUrls, size)

    private fun haveSameRows(column: Array<String>, otherColumn: Array<String>, size: Int) =
        Arrays.equals(column, 0, size, otherColumn, 0, size)

    /** Ways to fill in the columns. */
    companion object {
        /** Blank columns with room for [capacity] rows, for a table nobody has profiles for yet. */
        fun blank(capacity: Int): PostAuthors =
            PostAuthors(Array(capacity) { "" }, Array(capacity) { "" }, Array(capacity) { "" })

        /**
         * The authors of the posts by [authorUids], one per row, from [profiles]. An author with
         * no profile there shows as [UserProfile.createDefault] does. It reads each profile once,
         * however many posts its user shared.
         */
        fun of(authorUids: Array<String>, size: Int, profiles: List<UserProfile>): PostAuthors {
            val shownAuthors = profiles.associateTo(HashMap(profiles.size)) { profile ->
                profile.uid to ShownAuthor.of(profile)
            }
            val authors = blank(size)
            for (row in 0 until size) {
                val uid = authorUids[row]
                val author = shownAuthors.getOrPut(uid) {
                    ShownAuthor.of(UserProfile.createDefault(uid))
                }
                author.putInto(authors, row)
            }
            return authors
        }
    }

    // What one author's posts show, worked out once per author rather than once per post.
    private class ShownAuthor(
        private val name: String,
        private val initials: String,
        private val photoUrl: String
    ) {
        fun putInto(authors: PostAuthors, row: Int) {
            authors.names[row] = name
            authors.initials[row] = initials
            authors.photoUrls[row] = photoUrl
        }

        companion object {
            fun of(profile: UserProfile): ShownAuthor =
                ShownAuthor(profile.displayName, profile.avatar.initials, profile.photoUrl)
        }
    }
}
