package edu.csuci.tweeter.data

import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * A [CommentRepository] in memory for tests.
 *
 * Each post's comment IDs increase from zero and are not reused after deletion.
 */
class FakeCommentRepository : CommentRepository {
    private val commentsByPost = MutableStateFlow<Map<String, List<Comment>>>(emptyMap())
    private val nextIdByPost = mutableMapOf<String, Long>()

    /** Whether adding a comment fails, as when the server rejects it. */
    var failsToAdd = false

    /** Whether reading comments fails, as when the rules refuse it. Set before reading. */
    var failsToRead = false

    /** Whether deleting a comment fails, as when the server rejects it. */
    var failsToDelete = false

    override fun getComments(postId: String): Flow<List<Comment>> = if (failsToRead) {
        flow { throw CommentException(IllegalStateException("The server refused the read")) }
    } else {
        commentsByPost.map { it[postId].orEmpty() }
    }

    override suspend fun addComment(postId: String, author: UserProfile, text: String) {
        if (failsToAdd) {
            throw CommentException(IllegalStateException("The server rejected the comment"))
        }

        val commentId = synchronized(nextIdByPost) {
            val nextId = nextIdByPost[postId] ?: 0L
            nextIdByPost[postId] = nextId + 1L
            nextId.toString()
        }

        val comment = Comment(
            id = commentId,
            authorUid = author.uid,
            username = author.displayName,
            text = text,
            timestamp = Instant.EPOCH
        )

        commentsByPost.update { byPost ->
            val comments = byPost[postId].orEmpty()
            byPost + (postId to comments + comment)
        }
    }

    override suspend fun deleteComment(postId: String, commentId: String) {
        if (failsToDelete) {
            throw CommentException(
                IllegalStateException("The server rejected the deletion")
            )
        }

        commentsByPost.update { byPost ->
            val comments = byPost[postId] ?: return@update byPost
            byPost + (postId to comments.filterNot { it.id == commentId })
        }
    }
}
