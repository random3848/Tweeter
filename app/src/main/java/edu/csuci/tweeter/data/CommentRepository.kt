package edu.csuci.tweeter.data

import kotlinx.coroutines.flow.Flow

/** Where comments on posts are stored and read from. */
interface CommentRepository {
    /** The comments on the post with [postId], oldest first. Fails with [CommentException]. */
    fun getComments(postId: String): Flow<List<Comment>>

    /** Stores [text] as user [authorUid]'s comment on the post with [postId]. */
    suspend fun addComment(postId: String, authorUid: String, text: String)

    /**
     * Deletes the logged-in user's comment and decreases the post's comment count.
     *
     * @param postId The post containing the comment.
     * @param commentId The comment to delete.
     */
    suspend fun deleteComment(postId: String, commentId: String)
}
