package edu.csuci.tweeter.ui.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.csuci.tweeter.TweeterApplication
import edu.csuci.tweeter.data.AccountRepository
import edu.csuci.tweeter.data.AnimalSuggestion
import edu.csuci.tweeter.data.AnimalVote
import edu.csuci.tweeter.data.FollowRepository
import edu.csuci.tweeter.data.PostBallot
import edu.csuci.tweeter.data.PostCategory
import edu.csuci.tweeter.data.PostDeleter
import edu.csuci.tweeter.data.PostLookup
import edu.csuci.tweeter.data.PostLookupException
import edu.csuci.tweeter.data.PostRepository
import edu.csuci.tweeter.data.PostRows
import edu.csuci.tweeter.data.PostTable
import edu.csuci.tweeter.data.ProfileRepository
import edu.csuci.tweeter.data.UserProfile
import edu.csuci.tweeter.location.GeoPoint
import edu.csuci.tweeter.location.RoughLocationSource
import edu.csuci.tweeter.ui.ChoicePerUser
import edu.csuci.tweeter.ui.UserChoice
import edu.csuci.tweeter.ui.following.FollowedUsers
import edu.csuci.tweeter.ui.following.FollowedUsersReader
import edu.csuci.tweeter.ui.navigation.ShowPostRequest
import edu.csuci.tweeter.ui.voting.PostVoter
import java.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

/** What the feed shows: the [choice] in effect, and the [authors] whose posts it shows. */
private data class ShownChoice(val choice: FeedChoice, val authors: FeedAuthors)

/**
 * The posts the feed lists, as [shown] and [filters] pick them, and the post another screen asked
 * it to show.
 *
 * @property listedPosts Rows of the full table: the ones [shown] and [filters] keep.
 * @property userLocation The user's rough location, or null if unknown, which [filters] needs
 *     for distance.
 * @property postToShow The ID of the post asked for, or null while none is.
 */
private class ListedFeed(
    val shown: ShownChoice,
    val filters: FeedFilterState,
    val userLocation: GeoPoint?,
    val listedPosts: PostRows,
    val postToShow: String?
) {
    /** Where in [listedPosts] the post to show is, or null if none is asked for or listed. */
    val positionToShow: Int? = postToShow?.let(::positionOf)

    /** The post to show, if the feed doesn't list it, or null. */
    val unlistedPostToShow: String?
        get() = postToShow.takeIf { positionToShow == null }

    private fun positionOf(postId: String): Int? {
        val row = listedPosts.table.rowOf(postId) ?: return null
        return listedPosts.rows.indexOf(row).takeIf { position -> position >= 0 }
    }
}

/**
 * The UI state of the home feed screen.
 *
 * @property listedPosts The posts the feed shows, in order: ranked when the user picked [choice],
 *     so posts don't move as their likes change.
 * @property choice What the user picked to see, shown checked.
 * @property offeredChoices The choices on the chips: Following only for users who are logged in.
 * @property authors Whose posts the feed shows, as [choice] decides.
 * @property isLoading Whether the first posts are still being loaded from the repository.
 * @property positionToShow Where in [listedPosts] the post another screen asked the feed to show
 *     is, such as Map's popup's, which the feed scrolls to, then calls
 *     [FeedViewModel.clearPostToShow]. Null if none was asked for, or [listedPosts] don't hold it:
 *     while the feed shows the posts it had before that one was shared, or once its author isn't
 *     among the followed users shown, until the feed shows everyone's posts in their place.
 * @property likedPostIds The IDs of the posts the user liked, whose hearts are filled.
 * @property bookmarkedPostIds The IDs of the posts the user saved, whose bookmarks are filled: none
 *     until they're read, since the posts don't wait for them.
 * @property isLoggedIn Whether a user is logged in, not a guest: the feed lets them like and save
 *     posts, and opens Log in for guests who try.
 * @property filterState The current category and distance filter state.
 * @property canFilterByDistance Whether the user's location is known, so the distance chips can
 *     be used: false while it is being read, or when permission was never granted or location is
 *     off.
 * @property authorPhotoUrls The profile photo URL of each user who has one, by user ID, shown on
 *     their posts: none until profiles are read, since the posts don't wait for them, so authors
 *     show their initials meanwhile.
 */
data class FeedUiState(
    val listedPosts: PostRows = PostRows.EMPTY,
    val choice: FeedChoice = FeedChoice.BEST,
    val offeredChoices: List<FeedChoice> = FeedChoice.offeredTo(isLoggedIn = false),
    val authors: FeedAuthors = FeedAuthors.Everyone,
    val isLoading: Boolean = true,
    val positionToShow: Int? = null,
    val likedPostIds: Set<String> = emptySet(),
    val bookmarkedPostIds: Set<String> = emptySet(),
    val isLoggedIn: Boolean = false,
    val filterState: FeedFilterState = FeedFilterState(),
    val canFilterByDistance: Boolean = false,
    val authorPhotoUrls: Map<String, String> = emptyMap()
) {
    /** Every post, newest first, of which the feed shows [listedPosts]. */
    val posts: PostTable
        get() = listedPosts.table
}

/**
 * Holds posts for [FeedScreen], as the user chooses to see them, the user's likes and bookmarks of
 * them and votes on their animals, and deletes the logged-in user's own posts.
 *
 * @param postRepository Where posts are read from.
 * @param postLiker Which posts the user liked, and saves the likes [toggleLike] makes.
 * @param postVoter The user's votes on what animal posts show, and saves the changes
 *     [toggleVote] and [reclassify] make.
 * @param postBookmarker Which posts the user saved, and saves the bookmarks [toggleBookmark] makes.
 * @param postDeleter Deletes the logged-in user's posts and their photos.
 * @param accountRepository Who is logged in: guests can't like or save posts, and only the user's
 *     own posts show a delete button.
 * @param followRepository Who the user follows, for [FeedChoice.FOLLOWING].
 * @param profileRepository The authors' profiles, whose photos their posts show.
 * @param showInFeedRequest The post another screen asks the feed to show, which it scrolls to,
 *     showing everyone's posts if it shows only followed users and the post's author isn't one of
 *     them.
 * @param postLookup Tells the feed whether a post it was asked to show, but can't find, was
 *     deleted, so that it withdraws the request.
 * @param showOnMapRequest Where [showOnMap] asks Map to show a post.
 * @param roughLocationSource Where the user's rough location comes from, for the distance filter.
 * @param postsDispatcher Where posts are put in order and the post to show is found: off the main
 *     thread, since each is a pass over the posts.
 * @param clock The time posts are aged by for [FeedOrder.BEST].
 * @param sharing When [uiState] follows the posts: while Feed collects it, in the app.
 */
class FeedViewModel(
    postRepository: PostRepository,
    private val postLiker: PostLiker,
    private val postVoter: PostVoter,
    private val postBookmarker: PostBookmarker,
    private val postDeleter: PostDeleter,
    accountRepository: AccountRepository,
    followRepository: FollowRepository,
    profileRepository: ProfileRepository,
    private val showInFeedRequest: ShowPostRequest,
    private val postLookup: PostLookup,
    private val showOnMapRequest: ShowPostRequest,
    private val roughLocationSource: RoughLocationSource,
    postsDispatcher: CoroutineDispatcher,
    private val clock: Clock,
    sharing: SharingStarted
) : ViewModel() {
    private val choice = ChoicePerUser(accountRepository, default = FeedChoice.BEST)

    private val followedUsersReader = FollowedUsersReader(followRepository)

    private val filters = MutableStateFlow(FeedFilterState())

    private val userLocation = MutableStateFlow<GeoPoint?>(null)

    init {
        refreshLocation()
    }

    // What the user or guest chose and whose posts it shows, reading who the user follows
    // for Following. Collected once, in [uiState], so they are read once.
    @OptIn(ExperimentalCoroutinesApi::class)
    private val shown: Flow<ShownChoice> = choice.currentChoice().flatMapLatest { chosen ->
        val shownChoice = shownChoiceOf(chosen)
        authorsFor(chosen.uid, shownChoice).map { authors -> ShownChoice(shownChoice, authors) }
    }

    // The order alone, which doesn't depend on who the user follows, so it's found without
    // reading them.
    private val order: Flow<FeedOrder> = choice.currentChoice()
        .map { chosen -> shownChoiceOf(chosen).order }
        .distinctUntilChanged()

    // Ranked when the user picks an order, and kept for every new table until they pick another,
    // updating only when posts or order change, so posts don't move as their likes change.
    private val rankedPosts: Flow<RankedPosts> =
        combine(postRepository.getPostTable(), order, ::Pair)
            .runningFold(null as RankedPosts?) { previous, (posts, order) ->
                if (previous?.order == order) {
                    previous.withPosts(posts)
                } else {
                    RankedPosts.of(posts, order, clock.millis())
                }
            }
            .filterNotNull()

    // The posts the feed lists, as shown and filters pick them, and the post another screen asked
    // it to show.
    @OptIn(ExperimentalCoroutinesApi::class)
    private val listedFeed: Flow<ListedFeed> =
        combine(
            rankedPosts,
            shown,
            showInFeedRequest.postId,
            filters,
            userLocation
        ) { ranked, shown, postToShow, filter, location ->
            val byAuthor = shown.authors.listedIn(ranked.listedPosts)
            ListedFeed(shown, filter, location, filter.select(byAuthor, location), postToShow)
        }
            .transformLatest { feed ->
                emit(feed)
                showUnlistedPost(feed)
            }

    /** The logged-in user's ID, or null for guests, who can't delete posts. */
    val loggedInUid: StateFlow<String?> = accountRepository.loggedInUid

    /**
     * The current state of the feed, updated whenever posts change, the user picks what to see,
     * who they follow changes, another screen asks the feed to show a post, or the user likes or
     * saves a post, logs in or out, or changes filters.
     */
    val uiState: StateFlow<FeedUiState> =
        combine(
            listedFeed,
            postLiker.likedPostIds(),
            accountRepository.loggedInUid
        ) { feed, likedPostIds, loggedInUid ->
            FeedUiState(
                listedPosts = feed.listedPosts,
                choice = feed.shown.choice,
                offeredChoices = FeedChoice.offeredTo(isLoggedIn = loggedInUid != null),
                authors = feed.shown.authors,
                isLoading = false,
                positionToShow = feed.positionToShow,
                likedPostIds = likedPostIds,
                isLoggedIn = loggedInUid != null,
                filterState = feed.filters,
                canFilterByDistance = feed.userLocation != null
            )
        }
            .combine(postBookmarker.bookmarkedPostIdsStartingEmpty()) { state, bookmarkedPostIds ->
                state.copy(bookmarkedPostIds = bookmarkedPostIds)
            }
            .combine(authorPhotoUrlsStartingEmpty(profileRepository)) { state, authorPhotoUrls ->
                state.copy(authorPhotoUrls = authorPhotoUrls)
            }
            .flowOn(postsDispatcher)
            .stateIn(
                scope = viewModelScope,
                started = sharing,
                initialValue = FeedUiState()
            )

    // The photo URL of every user who has one, by ID, starting with none so the posts don't wait
    // for profiles. The repository reads profiles again when its listener fails.
    private fun authorPhotoUrlsStartingEmpty(
        profileRepository: ProfileRepository
    ): Flow<Map<String, String>> = profileRepository.getProfiles()
        .map(::photoUrlsOf)
        .distinctUntilChanged()
        .onStart { emit(emptyMap()) }

    private fun photoUrlsOf(profiles: List<UserProfile>): Map<String, String> =
        profiles.filter { profile -> profile.photoUrl.isNotBlank() }
            .associate { profile -> profile.uid to profile.photoUrl }

    /** The user's votes on what animal posts show, by post ID; none for guests. */
    val userVotes: StateFlow<Map<String, AnimalVote>> =
        postVoter.userVotes().stateIn(viewModelScope, sharing, emptyMap())

    /** Shows the posts as [choice] picks them from now on, ranked again in its order. */
    fun choose(choice: FeedChoice) {
        this.choice.choose(choice)
    }

    /** Applies new category and distance filters. */
    fun applyFilters(categories: Set<PostCategory>, distanceFilter: DistanceFilter) {
        filters.value = FeedFilterState(categories, distanceFilter)
        if (distanceFilter != DistanceFilter.ANYWHERE) {
            refreshLocation()
        }
    }

    /** Clears all active filters. */
    fun clearFilters() {
        filters.value = FeedFilterState()
    }

    private fun refreshLocation() {
        viewModelScope.launch { userLocation.value = roughLocationSource.roughLocation() }
    }

    /** Reads who the user follows again, if reading it failed. */
    fun retryFollowed() {
        followedUsersReader.retry()
    }

    // What the feed shows for [chosen]: the choice itself, except Best for a guest on
    // Following, since guests follow nobody.
    private fun shownChoiceOf(chosen: UserChoice<FeedChoice>): FeedChoice {
        val isGuestOnFollowing = chosen.uid == null && chosen.value.showsOnlyFollowed
        return if (isGuestOnFollowing) FeedChoice.BEST else chosen.value
    }

    private fun authorsFor(uid: String?, shownChoice: FeedChoice): Flow<FeedAuthors> =
        if (uid != null && shownChoice.showsOnlyFollowed) {
            followedUsersReader.followedBy(uid).map(::feedAuthorsOf)
        } else {
            flowOf(FeedAuthors.Everyone)
        }

    private fun feedAuthorsOf(followed: FollowedUsers): FeedAuthors = when (followed) {
        is FollowedUsers.Known -> FeedAuthors.Followed(followed.uids)
        FollowedUsers.Loading -> FeedAuthors.LoadingFollowed
        FollowedUsers.Unknown -> FeedAuthors.UnknownFollowed
    }

    // Shows the post asked for when the feed doesn't list it: among everyone's posts if the
    // choice leaves its author out, with the filters cleared if they hide it, or not at all if
    // it was deleted, withdrawing the request, so that it can't scroll the feed later, when the
    // user picks another choice.
    private suspend fun showUnlistedPost(feed: ListedFeed) {
        val postId = feed.unlistedPostToShow ?: return
        val table = feed.listedPosts.table
        val row = table.rowOf(postId)
        if (row == null) {
            withdrawIfDeleted(postId)
        } else if (feed.shown.authors.leavesOut(table.authorUid(row))) {
            choice.choose(feed.shown.choice.forEveryone())
        } else if (!feed.filters.matches(table, row, feed.userLocation)) {
            filters.value = FeedFilterState()
        }
    }

    // Withdraws the request for the post with [postId], which the feed's table doesn't hold, if
    // the server doesn't hold it either: it was deleted. The table may come from Firestore's cache,
    // from before the post was shared, so only the server can tell. While the server can't be
    // reached, the request waits for the post.
    private suspend fun withdrawIfDeleted(postId: String) {
        val isKnownDeleted = try {
            !postLookup.holdsPost(postId)
        } catch (error: PostLookupException) {
            false
        }
        if (isKnownDeleted) {
            showInFeedRequest.withdraw(postId)
        }
    }

    /** Forgets the post to show once the feed has scrolled to it, so it doesn't scroll again. */
    fun clearPostToShow() {
        showInFeedRequest.clear()
    }

    /**
     * Likes the post with [postId], or takes the like back if the user liked it, unless a change
     * to its like is still being saved. A change that can't be saved is logged; the heart then
     * shows the like as it was.
     */
    fun toggleLike(postId: String) {
        val likedPostIds = uiState.value.likedPostIds
        viewModelScope.launch { postLiker.toggle(postId, likedPostIds) }
    }

    /**
     * Votes for [animal] instead of the [ballot]'s vote on a post's animal, or takes the vote back
     * if it already names [animal], unless a change to the post's votes is still being saved. A
     * change that can't be saved is logged; the post then shows the vote as it was.
     */
    fun toggleVote(ballot: PostBallot, animal: String) {
        viewModelScope.launch { postVoter.toggleVote(ballot, animal) }
    }

    /**
     * Has the user's post with [postId] name [animal] instead, with its group, which clears its votes,
     * unless a change to its votes is still being saved.
     */
    fun reclassify(postId: String, animal: AnimalSuggestion) {
        viewModelScope.launch { postVoter.reclassify(postId, animal) }
    }

    /**
     * Saves the post with [postId], or unsaves it if the user saved it, unless a change to its
     * bookmark is still being saved. A change that can't be saved is logged; the bookmark then
     * shows the post as it was.
     */
    fun toggleBookmark(postId: String) {
        val bookmarkedPostIds = uiState.value.bookmarkedPostIds
        viewModelScope.launch { postBookmarker.toggle(postId, bookmarkedPostIds) }
    }

    /** Asks Map to show the post with [postId], which opens its popup when Map opens. */
    fun showOnMap(postId: String) {
        showOnMapRequest.send(postId)
    }

    /**
     * Deletes the post with [postId], then its photo, if the logged-in user wrote it. The feed
     * drops the post on its own, since [uiState] follows the repository's posts.
     */
    fun deletePost(postId: String) {
        postDeleter.deleteOwnPost(uiState.value.posts, postId)
    }

    companion object {
        /**
         * Creates a [FeedViewModel] that reads the app's shared posts, likes, votes, bookmarks and
         * requests.
         */
        val factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = this[APPLICATION_KEY] as TweeterApplication
                FeedViewModel(
                    postRepository = application.container.postRepository,
                    postLiker = PostLiker(application.container.likeRepository),
                    postVoter = PostVoter(application.container.voteRepository),
                    postBookmarker = PostBookmarker(application.container.bookmarkRepository),
                    postDeleter = application.container.postDeleter,
                    accountRepository = application.container.accountRepository,
                    followRepository = application.container.followRepository,
                    profileRepository = application.container.profileRepository,
                    showInFeedRequest = application.container.showInFeedRequest,
                    postLookup = application.container.postLookup,
                    showOnMapRequest = application.container.showOnMapRequest,
                    roughLocationSource = application.container.roughLocationSource,
                    postsDispatcher = Dispatchers.Default,
                    clock = Clock.systemUTC(),
                    sharing = application.container.whileScreenCollects
                )
            }
        }
    }
}
