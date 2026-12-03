package edu.csuci.tweeter.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn

/**
 * A [PostRepository] whose post tables show each post's author as their profile has them now
 * ([PostTable.withAuthors]), so a user's new name and photo show on every post they shared.
 *
 * It keeps the posts of [posts] and the profiles of [profiles] apart until they're shown: posts
 * store only their author's ID. Tables wait for the first profiles, so a post never shows a
 * name it's about to lose. The tables are worked out on [dispatcher] once each time the posts or
 * a profile changes, and shared in [scope] by every screen, like [FirestorePostRepository]'s.
 *
 * @param posts Where posts are stored, and read from without their authors.
 * @param profiles Where authors' names and photos are read from.
 * @param scope Shares the tables between screens.
 * @param dispatcher Fills in the authors off the main thread.
 */
class ProfileJoiningPostRepository(
    private val posts: PostRepository,
    profiles: ProfileRepository,
    scope: CoroutineScope,
    dispatcher: CoroutineDispatcher
) : PostRepository {
    private val postTable = combine(
        posts.getPostTable(),
        profiles.getProfiles().distinctUntilChanged()
    ) { table, authorProfiles -> table.withAuthors(authorProfiles) }
        .flowOn(dispatcher)
        .distinctUntilChanged(PostTable::holdsSamePosts)
        .sharedWhileCollected(scope)

    override fun getPostTable(): SharedFlow<PostTable> = postTable

    override suspend fun addPost(post: Post) {
        posts.addPost(post)
    }

    override suspend fun deletePost(postId: String) {
        posts.deletePost(postId)
    }
}
