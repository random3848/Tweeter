package edu.csuci.tweeter.ui.feed

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.csuci.tweeter.R
import edu.csuci.tweeter.ui.CenteredMessage
import edu.csuci.tweeter.ui.navigation.TweeterTopBar
import edu.csuci.tweeter.ui.notification.NotificationSetup
import edu.csuci.tweeter.ui.voting.PostVotes
import edu.csuci.tweeter.ui.voting.VoteActions

/**
 * The home feed, the screen the app opens to, under the app's top bar.
 *
 * Displays posts from [FeedViewModel] in a clean scrolling layout, as the user picks with the chips
 * above them: everyone's by Best, Newest or Top, or, for users who are logged in, those of the
 * users they follow. Picking one shows its first post. A label on each post's photo shows the post
 * on Map, and a heart under it likes the post, or opens Log in for guests, who can't, and a button
 * beside it opens its comments, which guests can read. Its animal name control votes on the animal
 * and opens its page, or its voting page while votes disagree. A bookmark at the right end of that
 * row saves the post for the user to view later, or opens Log in for guests. When another screen
 * asks the feed to show a post, as Map's popup does, the feed scrolls to it, first switching from
 * Following to everyone's posts, newest first, if a followed user didn't write it. The logged-in
 * user's own posts have a delete button, which asks before deleting. The first time a user is
 * logged in here, the app asks them, once, to let it notify them about posts, such as rare animals
 * posted near them and popular posts (see [NotificationSetup]).
 *
 * @param onShowOnMap Opens Map, once the post the user chose is requested there.
 * @param onOpenProfile Opens the selected author's profile.
 * @param onLogIn Opens Log in, for a guest who tries to like or save a post, vote, or comment.
 * @param onOpenAnimal Opens the page of the animal with the given name.
 * @param onOpenVoting Opens the voting page of the post with the given ID.
 * @param modifier Applied to the whole screen.
 * @param topBarActions Buttons on the right of the top bar, such as the profile button.
 * @param feedViewModel Supplies posts and UI state for the feed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    onShowOnMap: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onLogIn: () -> Unit,
    onOpenAnimal: (String) -> Unit,
    onOpenVoting: (String) -> Unit,
    modifier: Modifier = Modifier,
    topBarActions: @Composable RowScope.() -> Unit = {},
    feedViewModel: FeedViewModel = viewModel(factory = FeedViewModel.factory)
) {
    val uiState by feedViewModel.uiState.collectAsStateWithLifecycle()
    val loggedInUid by feedViewModel.loggedInUid.collectAsStateWithLifecycle()
    val userVotes by feedViewModel.userVotes.collectAsStateWithLifecycle()
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState()

    // A new list state for each choice, which starts at its first post. One list state kept across
    // choices would keep the post at the top in view, wherever the new choice puts it.
    val listState = rememberSaveable(uiState.choice, saver = LazyListState.Saver) {
        LazyListState()
    }

    val positionToShow = uiState.positionToShow
    LaunchedEffect(positionToShow) {
        if (positionToShow != null) {
            listState.scrollToItem(positionToShow)
            feedViewModel.clearPostToShow()
        }
    }

    NotificationSetup()

    // Takes the post's ID, so that it stays the same lambda as new tables arrive.
    val showPostOnMap = { postId: String ->
        feedViewModel.showOnMap(postId)
        onShowOnMap()
    }
    val likePost =
        if (uiState.isLoggedIn) feedViewModel::toggleLike else { _: String -> onLogIn() }
    val votes = PostVotes(
        userVotes = userVotes,
        actions = VoteActions(
            onToggleVote = feedViewModel::toggleVote,
            onReclassify = feedViewModel::reclassify,
            onOpenAnimal = onOpenAnimal,
            onOpenVoting = onOpenVoting
        )
    )
    val bookmarkPost =
        if (uiState.isLoggedIn) feedViewModel::toggleBookmark else { _: String -> onLogIn() }
    Column(modifier = modifier.fillMaxSize()) {
        TweeterTopBar(actions = topBarActions)
        FeedChoiceChips(
            choices = uiState.offeredChoices,
            selected = uiState.choice,
            onSelect = feedViewModel::choose,
            filterState = uiState.filterState,
            onOpenFilter = { showFilterSheet = true }
        )
        val bodyModifier = Modifier.weight(1f).fillMaxWidth()

        // The posts, a spinner while they're read, or [emptyMessage] when there are none.
        @Composable
        fun FeedPosts(isLoading: Boolean, @StringRes emptyMessage: Int) {
            val isFilteredEmpty =
                uiState.filterState.isActive && uiState.listedPosts.rows.isEmpty() && !isLoading
            if (isFilteredEmpty) {
                val filteredEmptyMessageRes =
                    if (uiState.filterState.distanceFilter != DistanceFilter.ANYWHERE &&
                        !uiState.canFilterByDistance
                    ) {
                        R.string.feed_filtered_empty_no_location
                    } else {
                        R.string.feed_filtered_empty_message
                    }
                CenteredMessage(
                    text = stringResource(filteredEmptyMessageRes),
                    modifier = bodyModifier
                ) {
                    TextButton(onClick = feedViewModel::clearFilters) {
                        Text(stringResource(R.string.feed_clear_filters))
                    }
                }
            } else {
                PostList(
                    listedPosts = uiState.listedPosts,
                    isLoading = isLoading,
                    emptyMessage = stringResource(emptyMessage),
                    loggedInUid = loggedInUid,
                    onShowOnMap = showPostOnMap,
                    onDelete = feedViewModel::deletePost,
                    onOpenProfile = onOpenProfile,
                    onLogIn = onLogIn,
                    modifier = bodyModifier,
                    listState = listState,
                    likes = PostLikes(likedPostIds = uiState.likedPostIds, onLike = likePost),
                    votes = votes,
                    bookmarks = PostBookmarks(
                        bookmarkedPostIds = uiState.bookmarkedPostIds,
                        onBookmark = bookmarkPost
                    ),
                    authorPhotoUrls = uiState.authorPhotoUrls
                )
            }
        }
        when (uiState.authors) {
            FeedAuthors.Everyone -> {
                FeedPosts(isLoading = uiState.isLoading, emptyMessage = R.string.feed_empty_message)
            }

            is FeedAuthors.Followed -> {
                FeedPosts(
                    isLoading = uiState.isLoading,
                    emptyMessage = R.string.feed_following_empty
                )
            }

            FeedAuthors.LoadingFollowed -> {
                FeedPosts(isLoading = true, emptyMessage = R.string.feed_following_empty)
            }

            FeedAuthors.UnknownFollowed -> {
                CenteredMessage(
                    text = stringResource(R.string.feed_following_unknown),
                    modifier = bodyModifier
                ) {
                    TextButton(onClick = feedViewModel::retryFollowed) {
                        Text(stringResource(R.string.feed_following_retry))
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        FeedFilterBottomSheet(
            currentFilters = uiState.filterState,
            canFilterByDistance = uiState.canFilterByDistance,
            onApply = { categories, distance ->
                feedViewModel.applyFilters(categories, distance)
                showFilterSheet = false
            },
            onDismiss = { showFilterSheet = false },
            sheetState = sheetState
        )
    }
}
