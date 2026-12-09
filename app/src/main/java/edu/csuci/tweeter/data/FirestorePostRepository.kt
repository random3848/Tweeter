package edu.csuci.tweeter.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.tasks.await

/**
 * Shares the posts the current viewer is permitted to read.
 *
 * Posts are queried by author so Firestore can enforce private-account permissions.
 * Changing accounts or losing access clears the previous table.
 *
 * @param guestSignIn Establishes the browsing session when needed.
 * @param firestore Stores posts and profiles.
 * @param access Supplies permitted authors.
 * @param scope Shares the table between screens.
 * @param dispatcher Sorts and parses posts off the main thread.
 */
class FirestorePostRepository(
    private val guestSignIn: GuestSignIn,
    private val firestore: FirebaseFirestore,
    private val access: FirestorePostAccess,
    scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher
) : PostRepository {
    private val posts = firestore.collection(PostDocument.COLLECTION)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val postTable = access.observeAuthors()
        .catch { error ->
            emit(emptySet())
            throw error
        }
        .retryWithBackoff(TAG, resetsBackoff = { it.isNotEmpty() })
        .flatMapLatest { authors ->
            flow {
                emit(PostTable.EMPTY)
                emitAll(postsOf(authors))
            }
        }
        .flowOn(dispatcher)
        .distinctUntilChanged(PostTable::holdsSamePosts)
        .sharedWhileCollected(scope)

    override fun getPostTable(): SharedFlow<PostTable> = postTable

    private fun postsOf(authors: Set<String>): Flow<PostTable> {
        if (authors.isEmpty()) {
            return flowOf(PostTable.EMPTY)
        }

        val queries = authors.map { uid ->
            postsOfAuthor(uid)
        }

        return combine(queries) { pages: Array<List<DocumentSnapshot>> ->
            pages.flatMap { it }
                .sortedWith(
                    compareByDescending<DocumentSnapshot> {
                        it.getTimestamp(PostDocument.Field.TIMESTAMP.key) ?: Timestamp(0, 0)
                    }.thenBy { it.id }
                )
                .toPostTable()
        }
    }

    private fun postsOfAuthor(uid: String): Flow<List<DocumentSnapshot>> =
        posts.whereEqualTo(PostDocument.Field.AUTHOR_UID.key, uid)
            .serverSnapshots()
            .map<QuerySnapshot, QuerySnapshot?> { it }
            .catch { error ->
                // Remove this author's posts immediately if their read fails.
                emit(null)
                throw error
            }
            .retryWithBackoff(TAG, resetsBackoff = { it != null })
            .map { snapshot -> snapshot?.documents.orEmpty() }
            .onStart { emit(emptyList()) }

    override suspend fun addPost(post: Post) {
        guestSignIn.signInIfSignedOut()

        val profile = firestore.collection(ProfileDocument.COLLECTION)
            .document(post.authorUid)

        firestore.runTransaction { transaction ->
            val snapshot = transaction.get(profile)

            if (!snapshot.exists()) {
                transaction.set(
                    profile,
                    ProfileDocument.fieldsOf(UserProfile.createDefault(post.authorUid))
                )
            }

            transaction.set(
                posts.document(post.id),
                PostDocument.fieldsOf(post)
            )
        }.await()
    }

    override suspend fun deletePost(postId: String) {
        posts.document(postId).delete().await()
    }

    private companion object {
        const val TAG = "FirestorePostRepo"
    }
}
