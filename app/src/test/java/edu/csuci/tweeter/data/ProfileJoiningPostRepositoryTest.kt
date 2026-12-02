package edu.csuci.tweeter.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private const val MAYA = "maya"
private const val JORDAN = "jordan"
private const val MAYAS_NAME = "Maya Kim"
private const val MAYAS_NEW_NAME = "Maya Lee"

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileJoiningPostRepositoryTest {
    private val mayasPost = SAMPLE_POSTS[0].copy(authorUid = MAYA)

    @Test
    fun getPostTable_showsAuthorsCurrentName() = runTest {
        val repository = repositoryOf(listOf(mayasPost), listOf(profileOf(MAYA, MAYAS_NAME)))

        assertEquals(MAYAS_NAME, repository.getPostTable().first().authorName(0))
    }

    @Test
    fun getPostTable_authorRenames_showsNewNameOnEarlierPosts() = runTest {
        val profiles = FakeProfileRepository(listOf(profileOf(MAYA, MAYAS_NAME)))
        val repository = repositoryOf(listOf(mayasPost), profiles)
        val tables = collectedTables(repository)

        profiles.saveProfile(profileOf(MAYA, MAYAS_NEW_NAME))

        assertEquals(MAYAS_NEW_NAME, tables.last().authorName(0))
    }

    @Test
    fun getPostTable_profileOfUserWithoutPostsChanges_emitsNoNewTable() = runTest {
        val profiles = FakeProfileRepository(listOf(profileOf(MAYA, MAYAS_NAME)))
        val repository = repositoryOf(listOf(mayasPost), profiles)
        val tables = collectedTables(repository)

        profiles.saveProfile(UserProfile.createDefault(JORDAN))

        assertEquals(1, tables.size)
    }

    @Test
    fun addPost_postShowsWithItsAuthor() = runTest {
        val repository = repositoryOf(emptyList(), listOf(profileOf(MAYA, MAYAS_NAME)))
        val tables = collectedTables(repository)

        repository.addPost(mayasPost)

        assertEquals(MAYAS_NAME, tables.last().authorName(0))
    }

    @Test
    fun deletePost_removesPost() = runTest {
        val repository = repositoryOf(listOf(mayasPost), emptyList())
        val tables = collectedTables(repository)

        repository.deletePost(mayasPost.id)

        assertEquals(0, tables.last().size)
    }

    private fun TestScope.repositoryOf(
        posts: List<Post>,
        profiles: List<UserProfile>
    ): ProfileJoiningPostRepository = repositoryOf(posts, FakeProfileRepository(profiles))

    private fun TestScope.repositoryOf(
        posts: List<Post>,
        profiles: ProfileRepository
    ): ProfileJoiningPostRepository {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        return ProfileJoiningPostRepository(
            posts = FakePostRepository(posts),
            profiles = profiles,
            // Shares at once, so tables reach collectors without advancing the scheduler.
            scope = backgroundScope + dispatcher,
            dispatcher = dispatcher
        )
    }

    // Every table the repository emits from now on, as it emits them.
    private fun TestScope.collectedTables(repository: PostRepository): List<PostTable> {
        val tables = mutableListOf<PostTable>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.getPostTable().toList(tables)
        }
        return tables
    }

    private fun profileOf(uid: String, name: String): UserProfile =
        UserProfile.createDefault(uid).copy(displayName = name)
}
