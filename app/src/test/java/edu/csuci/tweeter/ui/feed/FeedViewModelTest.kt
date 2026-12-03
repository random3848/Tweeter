@file:OptIn(ExperimentalCoroutinesApi::class)

package edu.csuci.tweeter.ui.feed

import edu.csuci.tweeter.data.AccountRepository
import edu.csuci.tweeter.data.AnimalSuggestion
import edu.csuci.tweeter.data.AnimalVote
import edu.csuci.tweeter.data.BookmarkRepository
import edu.csuci.tweeter.data.FakeAccountRepository
import edu.csuci.tweeter.data.FakeBookmarkRepository
import edu.csuci.tweeter.data.FakeFollowRepository
import edu.csuci.tweeter.data.FakeLikeRepository
import edu.csuci.tweeter.data.FakePostLookup
import edu.csuci.tweeter.data.FakePostRepository
import edu.csuci.tweeter.data.FakeProfileRepository
import edu.csuci.tweeter.data.FakeVoteRepository
import edu.csuci.tweeter.data.FollowRepository
import edu.csuci.tweeter.data.LikeRepository
import edu.csuci.tweeter.data.ListenerBookmarkRepository
import edu.csuci.tweeter.data.PhotoRepository
import edu.csuci.tweeter.data.Post
import edu.csuci.tweeter.data.PostBallot
import edu.csuci.tweeter.data.PostCategory
import edu.csuci.tweeter.data.PostDeleter
import edu.csuci.tweeter.data.PostLookup
import edu.csuci.tweeter.data.PostLookupException
import edu.csuci.tweeter.data.PostRepository
import edu.csuci.tweeter.data.PostTable
import edu.csuci.tweeter.data.ProfileRepository
import edu.csuci.tweeter.data.SAMPLE_POSTS
import edu.csuci.tweeter.data.UnsavableBookmarkRepository
import edu.csuci.tweeter.data.UnsavableLikeRepository
import edu.csuci.tweeter.data.UserProfile
import edu.csuci.tweeter.data.VoteRepository
import edu.csuci.tweeter.data.assertSamePosts
import edu.csuci.tweeter.location.GeoPoint
import edu.csuci.tweeter.location.RoughLocationSource
import edu.csuci.tweeter.ui.navigation.ShowPostRequest
import edu.csuci.tweeter.ui.voting.PostVoter
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val NEW_POST_ID = "new"
private const val USER_UID = "maya"
private const val NEW_UNLIKED_ID = "new-unliked"
private const val RECENT_LIKED_ID = "recent-liked"
private const val OLD_POPULAR_ID = "old-popular"
private const val FOLLOWED_UID = "jordan"
private const val FOLLOWER_UID = "sam"
private const val FOLLOWED_NEWER_POST_ID = "followed-newer"
private const val FOLLOWED_OLDER_POST_ID = "followed-older"
private const val FOLLOWER_POST_ID = "follower"
private const val DELETED_POST_ID = "deleted"
private const val PHOTO_URL = "https://example.com/jordan.jpg"
private const val POSSUM = "Possum"
private const val MAMMALIA = "Mammalia"
private const val VOTE_ROUND = 0

class FeedViewModelTest {
    private val showInFeedRequest = ShowPostRequest()
    private val showOnMapRequest = ShowPostRequest()
    private val likedPostId = SAMPLE_POSTS[0].id
    private val unlikedPostId = SAMPLE_POSTS[1].id
    private val clock = Clock.fixed(Instant.now(), ZoneOffset.UTC)
    private val possum = AnimalSuggestion(POSSUM, MAMMALIA)
    private val campus = GeoPoint(34.1626, -119.0434)
    private val laCityHall = GeoPoint(34.0537, -118.2428)
    private val nearPost = SAMPLE_POSTS[0].copy(
        id = "near",
        latitude = campus.latitude,
        longitude = campus.longitude
    )
    private val farPost = SAMPLE_POSTS[1].copy(
        id = "far",
        latitude = laCityHall.latitude,
        longitude = laCityHall.longitude
    )

    // Newest first, as the repository gives them: each order puts them differently.
    private val rankedPosts = listOf(
        postShared(NEW_UNLIKED_ID, Duration.ofMinutes(10), likeCount = 0),
        postShared(RECENT_LIKED_ID, Duration.ofHours(1), likeCount = 3),
        postShared(OLD_POPULAR_ID, Duration.ofDays(2), likeCount = 40)
    )

    @Before
    fun useTestMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun uiState_beforeFirstTable_isLoading() = runTest {
        val viewModel = collectedFeedViewModel(TablelessPostRepository())

        assertTrue(viewModel.uiState.value.isLoading)
    }

    @Test
    fun uiState_afterFirstTable_holdsRepositoryTable() = runTest {
        val viewModel = collectedFeedViewModel()

        val uiState = viewModel.uiState.value

        assertFalse(uiState.isLoading)
        assertSamePosts(PostTable.of(SAMPLE_POSTS), uiState.posts)
    }

    @Test
    fun uiState_afterFirstTable_listsEveryRowOnce() = runTest {
        val viewModel = collectedFeedViewModel()

        val rows = viewModel.uiState.value.listedPosts.rows

        assertArrayEquals(SAMPLE_POSTS.indices.toList().toIntArray(), rows.sortedArray())
    }

    @Test
    fun uiState_afterAddPost_hasNewPostFirst() = runTest {
        val repository = FakePostRepository()
        val viewModel = collectedFeedViewModel(repository)
        val post = SAMPLE_POSTS.first().copy(id = NEW_POST_ID, timestamp = Instant.now())

        repository.addPost(post)

        assertEquals(NEW_POST_ID, viewModel.uiState.value.posts.id(0))
    }

    @Test
    fun applyFilters_filtersPostsByCategory() = runTest {
        val birdPost = SAMPLE_POSTS[0].copy(
            id = "bird",
            animalType = "Bald Eagle",
            iconicTaxonName = "Aves"
        )
        val plantPost = SAMPLE_POSTS[1].copy(
            id = "plant",
            animalType = "Coast Live Oak",
            iconicTaxonName = ""
        )
        val repository = FakePostRepository(listOf(birdPost, plantPost))
        val viewModel = collectedFeedViewModel(repository)

        viewModel.applyFilters(setOf(PostCategory.BIRDS), DistanceFilter.ANYWHERE)

        assertEquals(1, viewModel.uiState.value.listedPosts.rows.size)
        assertEquals(
            "bird",
            viewModel.uiState.value.posts.id(viewModel.uiState.value.listedPosts.rows[0])
        )
    }

    @Test
    fun applyFilters_preservesCommentCount() = runTest {
        val birdPost = SAMPLE_POSTS[0].copy(
            id = "bird",
            animalType = "Bald Eagle",
            commentCount = 5,
            iconicTaxonName = "Aves"
        )
        val repository = FakePostRepository(listOf(birdPost))
        val viewModel = collectedFeedViewModel(repository)

        viewModel.applyFilters(setOf(PostCategory.BIRDS), DistanceFilter.ANYWHERE)

        assertEquals(
            5,
            viewModel.uiState.value.posts.commentCount(viewModel.uiState.value.listedPosts.rows[0])
        )
    }

    @Test
    fun distanceFilter_withoutLocation_keepsAllPosts() = runTest {
        val repository = FakePostRepository(listOf(nearPost, farPost))
        val viewModel = collectedFeedViewModel(
            repository = repository,
            roughLocationSource = RoughLocationSource { null }
        )

        viewModel.applyFilters(emptySet(), DistanceFilter.FIVE_MILES)

        assertEquals(2, viewModel.uiState.value.listedPosts.rows.size)
    }

    @Test
    fun distanceFilter_withLocation_keepsOnlyNearbyPosts() = runTest {
        val viewModel = collectedFeedViewModel(
            repository = FakePostRepository(listOf(nearPost, farPost)),
            roughLocationSource = RoughLocationSource { campus }
        )

        viewModel.applyFilters(emptySet(), DistanceFilter.FIVE_MILES)

        assertEquals(listOf(nearPost.id), viewModel.uiState.value.shownPostIds())
    }

    @Test
    fun distanceFilter_locationArrivesAfterApply_keepsOnlyNearbyPosts() = runTest {
        // The first location is read when the view model starts, the second after Apply.
        val locations = ArrayDeque(listOf<GeoPoint?>(null, campus))
        val viewModel = collectedFeedViewModel(
            repository = FakePostRepository(listOf(nearPost, farPost)),
            roughLocationSource = RoughLocationSource { locations.removeFirst() }
        )

        viewModel.applyFilters(emptySet(), DistanceFilter.FIVE_MILES)

        assertEquals(listOf(nearPost.id), viewModel.uiState.value.shownPostIds())
    }

    @Test
    fun showInFeedRequest_postHiddenByFilter_clearsFiltersAndShowsPost() = runTest {
        val birdPost = SAMPLE_POSTS[0].copy(id = "bird", iconicTaxonName = "Aves")
        val mammalPost = SAMPLE_POSTS[1].copy(id = "mammal", iconicTaxonName = "Mammalia")
        val repository = FakePostRepository(listOf(birdPost, mammalPost))
        val viewModel = collectedFeedViewModel(
            repository = repository,
            roughLocationSource = RoughLocationSource { null }
        )

        viewModel.applyFilters(setOf(PostCategory.BIRDS), DistanceFilter.ANYWHERE)
        showInFeedRequest.send("mammal")
        testScheduler.advanceUntilIdle()

        assertEquals(0, viewModel.uiState.value.filterState.activeCount)
        assertEquals("mammal", viewModel.uiState.value.postIdToShow())
    }

    @Test
    fun clearFilters_resetsPosts() = runTest {
        val birdPost = SAMPLE_POSTS[0].copy(
            id = "bird",
            animalType = "Bald Eagle",
            iconicTaxonName = "Aves"
        )
        val plantPost = SAMPLE_POSTS[1].copy(
            id = "plant",
            animalType = "Coast Live Oak",
            iconicTaxonName = ""
        )
        val repository = FakePostRepository(listOf(birdPost, plantPost))
        val viewModel = collectedFeedViewModel(repository)

        viewModel.applyFilters(setOf(PostCategory.BIRDS), DistanceFilter.ANYWHERE)
        viewModel.clearFilters()

        assertEquals(2, viewModel.uiState.value.listedPosts.rows.size)
    }

    @Test
    fun uiState_postAskedToShow_hasItsPosition() = runTest {
        val viewModel = collectedFeedViewModel()
        val post = SAMPLE_POSTS[1]

        showInFeedRequest.send(post.id)

        assertEquals(SAMPLE_POSTS.indexOf(post), viewModel.uiState.value.positionToShow)
    }

    @Test
    fun uiState_postAskedToShowNotLoadedYet_hasItsPositionOnceItArrives() = runTest {
        val repository = FakePostRepository()
        val newPost = SAMPLE_POSTS.first().copy(id = NEW_POST_ID, timestamp = Instant.now())
        val viewModel =
            collectedFeedViewModel(repository, postLookup = FakePostLookup(listOf(newPost)))
        showInFeedRequest.send(NEW_POST_ID)
        val positionBeforePostArrives = viewModel.uiState.value.positionToShow

        repository.addPost(newPost)

        assertNull(positionBeforePostArrives)
        assertEquals(0, viewModel.uiState.value.positionToShow)
    }

    @Test
    fun uiState_postAskedToShowDeleted_dropsRequest() = runTest {
        collectedFeedViewModel(postLookup = FakePostLookup(SAMPLE_POSTS))

        showInFeedRequest.send(DELETED_POST_ID)

        assertNull(showInFeedRequest.postId.value)
    }

    @Test
    fun uiState_postAskedToShowDeletedBeforeShown_dropsRequest() = runTest {
        val repository = FakePostRepository()
        val postLookup = FakePostLookup(SAMPLE_POSTS)
        collectedFeedViewModel(repository, postLookup = postLookup)
        val post = SAMPLE_POSTS[1]
        showInFeedRequest.send(post.id)

        postLookup.posts = SAMPLE_POSTS - post
        repository.deletePost(post.id)

        assertNull(showInFeedRequest.postId.value)
    }

    @Test
    fun uiState_postAskedToShowNotLoadedWhileServerUnreachable_keepsRequest() = runTest {
        val postLookup = FakePostLookup()
        postLookup.failure = PostLookupException(IllegalStateException("Offline"))
        collectedFeedViewModel(postLookup = postLookup)

        showInFeedRequest.send(NEW_POST_ID)

        assertEquals(NEW_POST_ID, showInFeedRequest.postId.value)
    }

    @Test
    fun uiState_postAskedToShowInTopOrder_hasItsPositionInThatOrder() = runTest {
        val viewModel = collectedFeedViewModel(FakePostRepository(rankedPosts))
        viewModel.choose(FeedChoice.TOP)

        showInFeedRequest.send(NEW_UNLIKED_ID)

        assertEquals(2, viewModel.uiState.value.positionToShow)
    }

    @Test
    fun uiState_byDefault_choosesBest() = runTest {
        val viewModel = collectedFeedViewModel()

        assertEquals(FeedChoice.BEST, viewModel.uiState.value.choice)
    }

    @Test
    fun uiState_best_ranksRecentLikesFirstAndNewPostsAboveOldLikes() = runTest {
        val viewModel = collectedFeedViewModel(FakePostRepository(rankedPosts))

        assertEquals(
            listOf(RECENT_LIKED_ID, NEW_UNLIKED_ID, OLD_POPULAR_ID),
            viewModel.uiState.value.shownPostIds()
        )
    }

    @Test
    fun choose_newest_showsNewestFirst() = runTest {
        val viewModel = collectedFeedViewModel(FakePostRepository(rankedPosts))

        viewModel.choose(FeedChoice.NEWEST)

        assertEquals(
            listOf(NEW_UNLIKED_ID, RECENT_LIKED_ID, OLD_POPULAR_ID),
            viewModel.uiState.value.shownPostIds()
        )
    }

    @Test
    fun choose_top_showsMostLikedFirst() = runTest {
        val viewModel = collectedFeedViewModel(FakePostRepository(rankedPosts))

        viewModel.choose(FeedChoice.TOP)

        assertEquals(
            listOf(OLD_POPULAR_ID, RECENT_LIKED_ID, NEW_UNLIKED_ID),
            viewModel.uiState.value.shownPostIds()
        )
    }

    @Test
    fun uiState_postLikedAfterOrdering_staysWhereItWas() = runTest {
        val repository = LikedPostRepository(rankedPosts)
        val viewModel = collectedFeedViewModel(repository)
        viewModel.choose(FeedChoice.TOP)

        repository.setLikeCount(NEW_UNLIKED_ID, likeCount = 100)

        assertEquals(
            listOf(OLD_POPULAR_ID, RECENT_LIKED_ID, NEW_UNLIKED_ID),
            viewModel.uiState.value.shownPostIds()
        )
    }

    @Test
    fun choose_again_reordersByCurrentLikes() = runTest {
        val repository = LikedPostRepository(rankedPosts)
        val viewModel = collectedFeedViewModel(repository)
        viewModel.choose(FeedChoice.TOP)
        repository.setLikeCount(NEW_UNLIKED_ID, likeCount = 100)

        viewModel.choose(FeedChoice.NEWEST)
        viewModel.choose(FeedChoice.TOP)

        assertEquals(NEW_UNLIKED_ID, viewModel.uiState.value.shownPostIds().first())
    }

    @Test
    fun choose_keepsChoice() = runTest {
        val viewModel = collectedFeedViewModel()

        viewModel.choose(FeedChoice.TOP)

        assertEquals(FeedChoice.TOP, viewModel.uiState.value.choice)
    }

    @Test
    fun uiState_loggedIn_offersFollowing() = runTest {
        val viewModel = collectedFeedViewModel()

        assertTrue(FeedChoice.FOLLOWING in viewModel.uiState.value.offeredChoices)
    }

    @Test
    fun uiState_guest_doesNotOfferFollowing() = runTest {
        val viewModel =
            collectedFeedViewModel(account = FakeAccountRepository(initialUid = null))

        assertFalse(FeedChoice.FOLLOWING in viewModel.uiState.value.offeredChoices)
    }

    @Test
    fun choose_following_showsFollowedUsersPostsNewestFirst() = runTest {
        val viewModel = collectedFeedViewModel(
            FakePostRepository(postsByFollowedAndOthers),
            follows = followsOfUser()
        )

        viewModel.choose(FeedChoice.FOLLOWING)

        assertEquals(
            listOf(FOLLOWED_NEWER_POST_ID, FOLLOWED_OLDER_POST_ID),
            viewModel.uiState.value.shownPostIds()
        )
    }

    @Test
    fun choose_followingWhileReadingWhoUserFollows_isLoadingFollowed() = runTest {
        val follows = followsOfUser()
        follows.readsAnswered = CompletableDeferred()
        val viewModel = collectedFeedViewModel(follows = follows)

        viewModel.choose(FeedChoice.FOLLOWING)

        assertEquals(FeedAuthors.LoadingFollowed, viewModel.uiState.value.authors)
    }

    @Test
    fun choose_followingWhenWhoUserFollowsCannotBeRead_isUnknownFollowed() = runTest {
        val follows = followsOfUser()
        follows.failsReads = true
        val viewModel = collectedFeedViewModel(follows = follows)

        viewModel.choose(FeedChoice.FOLLOWING)

        assertEquals(FeedAuthors.UnknownFollowed, viewModel.uiState.value.authors)
    }

    @Test
    fun retryFollowed_afterReadFailed_showsFollowedUsersPosts() = runTest {
        val follows = followsOfUser()
        follows.failsReads = true
        val viewModel =
            collectedFeedViewModel(FakePostRepository(postsByFollowedAndOthers), follows = follows)
        viewModel.choose(FeedChoice.FOLLOWING)

        follows.failsReads = false
        viewModel.retryFollowed()

        assertEquals(
            listOf(FOLLOWED_NEWER_POST_ID, FOLLOWED_OLDER_POST_ID),
            viewModel.uiState.value.shownPostIds()
        )
    }

    @Test
    fun uiState_userFollowsSomeoneOnFollowing_showsTheirPosts() = runTest {
        val follows = followsOfUser()
        val viewModel =
            collectedFeedViewModel(FakePostRepository(postsByFollowedAndOthers), follows = follows)
        viewModel.choose(FeedChoice.FOLLOWING)

        follows.addFollow(USER_UID, FOLLOWER_UID)

        assertEquals(
            listOf(FOLLOWED_NEWER_POST_ID, FOLLOWER_POST_ID, FOLLOWED_OLDER_POST_ID),
            viewModel.uiState.value.shownPostIds()
        )
    }

    @Test
    fun choose_guestPicksNewest_showsNewestFirst() = runTest {
        val viewModel = collectedFeedViewModel(
            FakePostRepository(rankedPosts),
            account = FakeAccountRepository(initialUid = null)
        )

        viewModel.choose(FeedChoice.NEWEST)

        assertEquals(
            listOf(NEW_UNLIKED_ID, RECENT_LIKED_ID, OLD_POPULAR_ID),
            viewModel.uiState.value.shownPostIds()
        )
    }

    @Test
    fun choose_following_readsWhoUserFollowsOnce() = runTest {
        val follows = followsOfUser()
        val viewModel = collectedFeedViewModel(follows = follows)

        viewModel.choose(FeedChoice.FOLLOWING)

        assertEquals(1, follows.openReadCount)
    }

    @Test
    fun uiState_otherUserLogsInAfterFollowingWasChosen_startsOnBest() = runTest {
        val account = FakeAccountRepository(USER_UID)
        val viewModel = collectedFeedViewModel(account = account, follows = followsOfUser())
        viewModel.choose(FeedChoice.FOLLOWING)

        account.logInAs(FOLLOWED_UID)

        assertEquals(FeedChoice.BEST, viewModel.uiState.value.choice)
    }

    @Test
    fun uiState_logOutOnFollowing_showsBestOfEveryone() = runTest {
        val account = FakeAccountRepository(USER_UID)
        val viewModel = collectedFeedViewModel(
            FakePostRepository(postsByFollowedAndOthers),
            account = account,
            follows = followsOfUser()
        )
        viewModel.choose(FeedChoice.FOLLOWING)

        account.logOut()

        val uiState = viewModel.uiState.value
        assertEquals(FeedChoice.BEST, uiState.choice)
        assertEquals(postsByFollowedAndOthers.size, uiState.listedPosts.rows.size)
    }

    @Test
    fun uiState_postAskedToShowNotAmongFollowed_showsItAmongEveryonesNewestFirst() = runTest {
        val viewModel = collectedFeedViewModel(
            FakePostRepository(postsByFollowedAndOthers),
            follows = followsOfUser()
        )
        viewModel.choose(FeedChoice.FOLLOWING)

        showInFeedRequest.send(FOLLOWER_POST_ID)

        val uiState = viewModel.uiState.value
        assertEquals(FeedChoice.NEWEST, uiState.choice)
        assertEquals(FOLLOWER_POST_ID, uiState.postIdToShow())
    }

    @Test
    fun choose_bestAfterPostNotAmongFollowedWasShown_doesNotShowItAgain() = runTest {
        val viewModel = collectedFeedViewModel(
            FakePostRepository(postsByFollowedAndOthers),
            follows = followsOfUser()
        )
        viewModel.choose(FeedChoice.FOLLOWING)
        showInFeedRequest.send(FOLLOWER_POST_ID)
        viewModel.scrollToPostToShow()

        viewModel.choose(FeedChoice.BEST)

        assertNull(viewModel.uiState.value.positionToShow)
    }

    @Test
    fun uiState_postAskedToShowWhileFollowedAreRead_waitsForThem() = runTest {
        val follows = followsOfUser()
        follows.readsAnswered = CompletableDeferred()
        val viewModel =
            collectedFeedViewModel(FakePostRepository(postsByFollowedAndOthers), follows = follows)
        viewModel.choose(FeedChoice.FOLLOWING)
        showInFeedRequest.send(FOLLOWED_OLDER_POST_ID)

        follows.readsAnswered?.complete(Unit)

        val uiState = viewModel.uiState.value
        assertEquals(FeedChoice.FOLLOWING, uiState.choice)
        assertEquals(FOLLOWED_OLDER_POST_ID, uiState.postIdToShow())
    }

    @Test
    fun uiState_postAskedToShowWhenFollowedCannotBeRead_showsItAmongEveryones() = runTest {
        val follows = followsOfUser()
        follows.failsReads = true
        val viewModel =
            collectedFeedViewModel(FakePostRepository(postsByFollowedAndOthers), follows = follows)
        viewModel.choose(FeedChoice.FOLLOWING)

        showInFeedRequest.send(FOLLOWED_OLDER_POST_ID)

        assertEquals(FOLLOWED_OLDER_POST_ID, viewModel.uiState.value.postIdToShow())
    }

    @Test
    fun clearPostToShow_leavesNoPositionToShow() = runTest {
        val viewModel = collectedFeedViewModel()
        showInFeedRequest.send(SAMPLE_POSTS[1].id)

        viewModel.clearPostToShow()

        assertNull(viewModel.uiState.value.positionToShow)
    }

    @Test
    fun uiState_holdsPostsUserLiked() = runTest {
        val viewModel = collectedFeedViewModel(likes = FakeLikeRepository(setOf(likedPostId)))

        assertEquals(setOf(likedPostId), viewModel.uiState.value.likedPostIds)
    }

    @Test
    fun uiState_userLoggedIn_isLoggedIn() = runTest {
        val viewModel = collectedFeedViewModel(account = FakeAccountRepository(USER_UID))

        assertTrue(viewModel.uiState.value.isLoggedIn)
    }

    @Test
    fun uiState_guest_isNotLoggedIn() = runTest {
        val viewModel = collectedFeedViewModel(account = FakeAccountRepository(initialUid = null))

        assertFalse(viewModel.uiState.value.isLoggedIn)
    }

    @Test
    fun toggleLike_postNotLiked_likesIt() = runTest {
        val viewModel = collectedFeedViewModel(likes = FakeLikeRepository(setOf(likedPostId)))

        viewModel.toggleLike(unlikedPostId)

        assertEquals(setOf(likedPostId, unlikedPostId), viewModel.uiState.value.likedPostIds)
    }

    @Test
    fun toggleLike_likedPost_unlikesIt() = runTest {
        val viewModel = collectedFeedViewModel(likes = FakeLikeRepository(setOf(likedPostId)))

        viewModel.toggleLike(likedPostId)

        assertEquals(emptySet<String>(), viewModel.uiState.value.likedPostIds)
    }

    @Test
    fun toggleLike_likeNotSaved_keepsPostUnliked() = runTest {
        val viewModel = collectedFeedViewModel(likes = UnsavableLikeRepository())

        viewModel.toggleLike(unlikedPostId)

        assertEquals(emptySet<String>(), viewModel.uiState.value.likedPostIds)
    }

    @Test
    fun uiState_holdsPostsUserSaved() = runTest {
        val viewModel =
            collectedFeedViewModel(bookmarks = FakeBookmarkRepository(setOf(likedPostId)))

        assertEquals(setOf(likedPostId), viewModel.uiState.value.bookmarkedPostIds)
    }

    @Test
    fun uiState_bookmarksNeverRead_listsPosts() = runTest {
        val viewModel = collectedFeedViewModel(bookmarks = ListenerBookmarkRepository())

        val uiState = viewModel.uiState.value

        assertFalse(uiState.isLoading)
        assertSamePosts(PostTable.of(SAMPLE_POSTS), uiState.posts)
    }

    @Test
    fun uiState_bookmarksReadAfterPosts_holdsPostsUserSaved() = runTest {
        val bookmarks = ListenerBookmarkRepository()
        val viewModel = collectedFeedViewModel(bookmarks = bookmarks)

        bookmarks.deliver(setOf(likedPostId))

        assertEquals(setOf(likedPostId), viewModel.uiState.value.bookmarkedPostIds)
    }

    @Test
    fun toggleBookmark_postNotSaved_savesIt() = runTest {
        val viewModel = collectedFeedViewModel()

        viewModel.toggleBookmark(unlikedPostId)

        assertEquals(setOf(unlikedPostId), viewModel.uiState.value.bookmarkedPostIds)
    }

    @Test
    fun toggleBookmark_savedPost_unsavesIt() = runTest {
        val viewModel =
            collectedFeedViewModel(bookmarks = FakeBookmarkRepository(setOf(likedPostId)))

        viewModel.toggleBookmark(likedPostId)

        assertEquals(emptySet<String>(), viewModel.uiState.value.bookmarkedPostIds)
    }

    @Test
    fun toggleBookmark_bookmarkNotSaved_keepsPostUnsaved() = runTest {
        val viewModel = collectedFeedViewModel(bookmarks = UnsavableBookmarkRepository())

        viewModel.toggleBookmark(unlikedPostId)

        assertEquals(emptySet<String>(), viewModel.uiState.value.bookmarkedPostIds)
    }

    @Test
    fun showOnMap_asksMapToShowPost() {
        val viewModel = feedViewModel()
        val post = SAMPLE_POSTS[1]

        viewModel.showOnMap(post.id)

        assertEquals(post.id, showOnMapRequest.postId.value)
    }

    @Test
    fun showOnMap_leavesFeedsOwnRequestAlone() {
        val viewModel = feedViewModel()
        showInFeedRequest.send(SAMPLE_POSTS[0].id)

        viewModel.showOnMap(SAMPLE_POSTS[1].id)

        assertEquals(SAMPLE_POSTS[0].id, showInFeedRequest.postId.value)
    }

    @Test
    fun deletePost_loggedInUsersPost_dropsItFromFeed() = runTest {
        val mine = SAMPLE_POSTS.first().copy(id = NEW_POST_ID, authorUid = USER_UID)
        val repository = FakePostRepository(initialPosts = listOf(mine) + SAMPLE_POSTS)
        val viewModel =
            collectedFeedViewModel(repository, account = FakeAccountRepository(USER_UID))

        viewModel.deletePost(mine.id)

        assertSamePosts(PostTable.of(SAMPLE_POSTS), viewModel.uiState.value.posts)
    }

    @Test
    fun userVotes_holdsUsersVotes() = runTest {
        val vote = AnimalVote(POSSUM, VOTE_ROUND)
        val votes = FakeVoteRepository(initialVotes = mapOf(likedPostId to vote))

        val viewModel = feedViewModelFollowingVotes(votes)

        assertEquals(mapOf(likedPostId to vote), viewModel.userVotes.value)
    }

    @Test
    fun toggleVote_savesUsersVote() = runTest {
        val viewModel = feedViewModelFollowingVotes(FakeVoteRepository())
        val ballot = PostBallot(likedPostId, VOTE_ROUND, userVote = null)

        viewModel.toggleVote(ballot, POSSUM)

        val expected = mapOf(likedPostId to AnimalVote(POSSUM, VOTE_ROUND))
        assertEquals(expected, viewModel.userVotes.value)
    }

    @Test
    fun reclassify_reclassifiesPost() = runTest {
        val votes = FakeVoteRepository()
        val viewModel = feedViewModelFollowingVotes(votes)

        viewModel.reclassify(likedPostId, possum)

        assertEquals(mapOf(likedPostId to possum), votes.reclassifiedAnimals.value)
    }

    @Test
    fun uiState_authorWithPhoto_hasTheirPhotoUrl() = runTest {
        val author = UserProfile.createDefault(FOLLOWED_UID).copy(photoUrl = PHOTO_URL)
        val viewModel = collectedFeedViewModel(profiles = FakeProfileRepository(listOf(author)))

        assertEquals(mapOf(FOLLOWED_UID to PHOTO_URL), viewModel.uiState.value.authorPhotoUrls)
    }

    @Test
    fun uiState_authorWithoutPhoto_leavesThemOut() = runTest {
        val author = UserProfile.createDefault(FOLLOWED_UID)
        val viewModel = collectedFeedViewModel(profiles = FakeProfileRepository(listOf(author)))

        assertTrue(viewModel.uiState.value.authorPhotoUrls.isEmpty())
    }

    @Test
    fun uiState_authorChangesPhoto_hasNewPhotoUrl() = runTest {
        val author = UserProfile.createDefault(FOLLOWED_UID)
        val profiles = FakeProfileRepository(listOf(author))
        val viewModel = collectedFeedViewModel(profiles = profiles)

        profiles.saveProfile(author.copy(photoUrl = PHOTO_URL))

        assertEquals(PHOTO_URL, viewModel.uiState.value.authorPhotoUrls[FOLLOWED_UID])
    }

    @Test
    fun uiState_profilesNotReadYet_stillHasPosts() = runTest {
        val viewModel = collectedFeedViewModel(profiles = ProfilelessProfileRepository())

        val uiState = viewModel.uiState.value

        assertFalse(uiState.isLoading)
        assertTrue(uiState.authorPhotoUrls.isEmpty())
    }

    private fun feedViewModel(
        repository: PostRepository = FakePostRepository(),
        likes: LikeRepository = FakeLikeRepository(),
        account: AccountRepository = FakeAccountRepository(USER_UID),
        follows: FollowRepository = FakeFollowRepository(),
        postsDispatcher: CoroutineDispatcher = UnconfinedTestDispatcher(),
        votes: VoteRepository = FakeVoteRepository(),
        bookmarks: BookmarkRepository = FakeBookmarkRepository(),
        postLookup: PostLookup = FakePostLookup(SAMPLE_POSTS),
        profiles: ProfileRepository = FakeProfileRepository(),
        roughLocationSource: RoughLocationSource = RoughLocationSource { null }
    ): FeedViewModel = FeedViewModel(
        postRepository = repository,
        postLiker = PostLiker(likes),
        postVoter = PostVoter(votes),
        postBookmarker = PostBookmarker(bookmarks),
        postDeleter = PostDeleter(
            postRepository = repository,
            photoRepository = FakePhotoRepository(),
            accountRepository = account,
            scope = CoroutineScope(postsDispatcher)
        ),
        accountRepository = account,
        followRepository = follows,
        profileRepository = profiles,
        showInFeedRequest = showInFeedRequest,
        postLookup = postLookup,
        showOnMapRequest = showOnMapRequest,
        roughLocationSource = roughLocationSource,
        postsDispatcher = postsDispatcher,
        clock = clock,
        sharing = SharingStarted.WhileSubscribed()
    )

    // The feed's state follows the repository while the test collects it, as it does in the app
    // while Feed collects it.
    private fun TestScope.collectedFeedViewModel(
        repository: PostRepository = FakePostRepository(),
        likes: LikeRepository = FakeLikeRepository(),
        account: AccountRepository = FakeAccountRepository(USER_UID),
        follows: FollowRepository = FakeFollowRepository(),
        bookmarks: BookmarkRepository = FakeBookmarkRepository(),
        postLookup: PostLookup = FakePostLookup(SAMPLE_POSTS),
        profiles: ProfileRepository = FakeProfileRepository(),
        roughLocationSource: RoughLocationSource = RoughLocationSource { null }
    ): FeedViewModel {
        val viewModel = feedViewModel(
            repository,
            likes,
            account,
            follows,
            postsDispatcher = UnconfinedTestDispatcher(testScheduler),
            bookmarks = bookmarks,
            postLookup = postLookup,
            profiles = profiles,
            roughLocationSource = roughLocationSource
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        return viewModel
    }

    // The user's votes follow [votes] while the test collects them, as they do in the app while
    // Feed collects them.
    private fun TestScope.feedViewModelFollowingVotes(votes: VoteRepository): FeedViewModel {
        val viewModel = feedViewModel(
            postsDispatcher = UnconfinedTestDispatcher(testScheduler),
            votes = votes
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.userVotes.collect()
        }
        return viewModel
    }

    // Newest first: the two posts of the user the user follows, with a post by a follower they
    // don't follow back, and the user's own, between them.
    private val postsByFollowedAndOthers = listOf(
        postBy(FOLLOWED_UID, FOLLOWED_NEWER_POST_ID, Duration.ofMinutes(5)),
        postBy(FOLLOWER_UID, FOLLOWER_POST_ID, Duration.ofMinutes(30)),
        postBy(USER_UID, NEW_POST_ID, Duration.ofHours(1)),
        postBy(FOLLOWED_UID, FOLLOWED_OLDER_POST_ID, Duration.ofHours(3))
    )

    // The user follows FOLLOWED_UID, and FOLLOWER_UID follows the user, who doesn't follow back.
    private fun followsOfUser() = FakeFollowRepository().apply {
        addFollow(USER_UID, FOLLOWED_UID)
        addFollow(FOLLOWER_UID, USER_UID)
    }

    private fun postBy(authorUid: String, id: String, ago: Duration) =
        postShared(id, ago, likeCount = 0).copy(authorUid = authorUid)

    private fun postShared(id: String, ago: Duration, likeCount: Int) = SAMPLE_POSTS[0].copy(
        id = id,
        timestamp = clock.instant().minus(ago),
        likeCount = likeCount
    )

    private fun FeedUiState.shownPostIds(): List<String> = listedPosts.rows.map(posts::id)

    // The ID of the post at [FeedUiState.positionToShow], or null if there's none.
    private fun FeedUiState.postIdToShow(): String? =
        positionToShow?.let { position -> posts.id(listedPosts.rows[position]) }

    // Scrolls to the post to show, if the feed lists it, then clears the request, as FeedScreen
    // does.
    private fun FeedViewModel.scrollToPostToShow() {
        if (uiState.value.positionToShow != null) {
            clearPostToShow()
        }
    }

    // Posts whose like counts a test changes, as other users' likes do.
    private class LikedPostRepository(initialPosts: List<Post>) :
        PostRepository by FakePostRepository() {
        private val posts = MutableStateFlow(initialPosts)

        override fun getPostTable(): Flow<PostTable> = posts.map(PostTable::of)

        fun setLikeCount(postId: String, likeCount: Int) {
            posts.update { current ->
                current.map { post ->
                    if (post.id == postId) post.copy(likeCount = likeCount) else post
                }
            }
        }
    }

    // A repository whose first table never arrives, as while Firestore is still answering.
    private class TablelessPostRepository : PostRepository by FakePostRepository() {
        override fun getPostTable(): Flow<PostTable> = flow { awaitCancellation() }
    }

    private class FakePhotoRepository : PhotoRepository {
        override suspend fun uploadPhoto(photoUri: String): String = ""

        override suspend fun uploadProfilePhoto(photoUri: String): String = ""

        override suspend fun deletePhoto(photoUrl: String) = Unit
    }

    // A repository whose profiles never arrive, like a listener the server hasn't answered yet.
    private class ProfilelessProfileRepository : ProfileRepository by FakeProfileRepository() {
        override fun getProfiles(): Flow<List<UserProfile>> = flow { awaitCancellation() }
    }
}
