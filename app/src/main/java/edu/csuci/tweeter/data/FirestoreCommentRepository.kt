package edu.csuci.tweeter.data

import com.google.firebase.FirebaseException
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

private const val COMMENTS = "comments"
private const val AUTHOR_UID = "authorUid"
private const val USERNAME = "username"
private const val TEXT = "text"
private const val TIMESTAMP = "timestamp"

/**
 * Comments stored in Firestore at posts/{postId}/comments/{commentId}.
 *
 * @param firestore Stores the comments.
 * @param dispatcher Runs comment callbacks and parsing off the main thread.
 */
class FirestoreCommentRepository(
    private val firestore: FirebaseFirestore,
    private val dispatcher: CoroutineDispatcher
) : CommentRepository {
    override fun getComments(postId: String): Flow<List<Comment>> = callbackFlow {
        val registration = commentsOf(postId)
            .orderBy(TIMESTAMP, Query.Direction.ASCENDING)
            .addSnapshotListener(dispatcher.serialExecutor()) { snapshot, error ->
                if (error != null) {
                    close(CommentException(error))
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    trySend(snapshot.documents.mapNotNull(::commentOf))
                }
            }

        awaitClose { registration.remove() }
    }

    override suspend fun addComment(postId: String, author: UserProfile, text: String) {
        val post = firestore.collection(PostDocument.COLLECTION).document(postId)
        val comment = commentsOf(postId).document()

        val fields = mapOf(
            AUTHOR_UID to author.uid,
            USERNAME to author.displayName,
            TEXT to text,
            TIMESTAMP to FieldValue.serverTimestamp()
        )

        try {
            firestore.runBatch { batch ->
                batch.set(comment, fields)
                batch.update(
                    post,
                    mapOf(
                        PostDocument.Field.COMMENT_COUNT.key to FieldValue.increment(1L),
                        "lastCommentId" to comment.id
                    )
                )
            }.await()
        } catch (error: FirebaseException) {
            throw CommentException(error)
        }
    }

    override suspend fun deleteComment(postId: String, commentId: String) {
        val post = firestore.collection(PostDocument.COLLECTION).document(postId)
        val comment = commentsOf(postId).document(commentId)

        try {
            firestore.runTransaction<Unit> { transaction ->
                val commentSnapshot = transaction.get(comment)

                // Already deleted: leave the count unchanged.
                if (!commentSnapshot.exists()) {
                    return@runTransaction
                }

                val postSnapshot = transaction.get(post)
                val count = postSnapshot.getLong(
                    PostDocument.Field.COMMENT_COUNT.key
                ) ?: 0L

                if (!postSnapshot.exists() || count <= 0L) {
                    throw CommentException(
                        IllegalStateException(
                            "The post must have an accurate comment count before deletion"
                        )
                    )
                }

                transaction.delete(comment)
                transaction.update(
                    post,
                    mapOf(
                        PostDocument.Field.COMMENT_COUNT.key to count - 1L,
                        "lastDeletedCommentId" to commentId
                    )
                )
            }.await()
        } catch (error: FirebaseException) {
            throw CommentException(error)
        }
    }

    private fun commentsOf(postId: String): CollectionReference =
        firestore.collection(PostDocument.COLLECTION).document(postId).collection(COMMENTS)

    // A comment this phone just sent has no server time yet; ESTIMATE shows it right away.
    private fun commentOf(document: DocumentSnapshot): Comment? {
        val text = document.getString(TEXT) ?: return null
        val timestamp = document.getTimestamp(TIMESTAMP, ServerTimestampBehavior.ESTIMATE) ?:
            return null
        return Comment(
            id = document.id,
            authorUid = document.getString(AUTHOR_UID) ?: "",
            username = document.getString(USERNAME) ?: "",
            text = text,
            timestamp = timestamp.toInstant()
        )
    }
}
