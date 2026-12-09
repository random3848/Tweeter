@file:Suppress("ktlint:standard:kdoc")

package edu.csuci.tweeter.ui

import androidx.annotation.VisibleForTesting
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import edu.csuci.tweeter.R
import edu.csuci.tweeter.ui.animal.AnimalRoute
import edu.csuci.tweeter.ui.animal.addAnimalScreen
import edu.csuci.tweeter.ui.auth.CreateAccountRoute
import edu.csuci.tweeter.ui.auth.LogInRoute
import edu.csuci.tweeter.ui.auth.addCreateAccountScreen
import edu.csuci.tweeter.ui.auth.addLogInScreen
import edu.csuci.tweeter.ui.feed.FeedRoute
import edu.csuci.tweeter.ui.feed.addFeedScreen
import edu.csuci.tweeter.ui.map.MapRoute
import edu.csuci.tweeter.ui.map.MapScreen
import edu.csuci.tweeter.ui.map.addMapScreen
import edu.csuci.tweeter.ui.navigation.BottomBarItem
import edu.csuci.tweeter.ui.navigation.LocalMapCover
import edu.csuci.tweeter.ui.navigation.MapCover
import edu.csuci.tweeter.ui.navigation.TweeterBottomBar
import edu.csuci.tweeter.ui.post.PostRoute
import edu.csuci.tweeter.ui.post.addPostScreen
import edu.csuci.tweeter.ui.profile.EditProfileRoute
import edu.csuci.tweeter.ui.profile.ProfileButton
import edu.csuci.tweeter.ui.profile.ProfileRoute
import edu.csuci.tweeter.ui.profile.UserProfileRoute
import edu.csuci.tweeter.ui.profile.addEditProfileScreen
import edu.csuci.tweeter.ui.profile.addProfileScreen
import edu.csuci.tweeter.ui.profile.addUserProfileScreen
import edu.csuci.tweeter.ui.saved.SavedPostsRoute
import edu.csuci.tweeter.ui.saved.addSavedPostsScreen
import edu.csuci.tweeter.ui.search.SearchRoute
import edu.csuci.tweeter.ui.search.addSearchScreen
import edu.csuci.tweeter.ui.settings.FollowRequestsRoute
import edu.csuci.tweeter.ui.settings.SettingsRoute
import edu.csuci.tweeter.ui.settings.addFollowRequestsScreen
import edu.csuci.tweeter.ui.settings.addSettingsScreen
import edu.csuci.tweeter.ui.voting.VotingRoute
import edu.csuci.tweeter.ui.voting.addVotingScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Bottom-bar items in display order.
 * A non-null route connects an item to its registered screen.
 */
@VisibleForTesting
internal val BOTTOM_BAR_ITEMS: List<BottomBarItem> = listOf(
    BottomBarItem(
        selectedIcon = R.drawable.ic_home_filled,
        unselectedIcon = R.drawable.ic_home_unfilled,
        description = R.string.navigation_home,
        route = FeedRoute
    ),
    BottomBarItem(
        selectedIcon = R.drawable.ic_search_filled,
        unselectedIcon = R.drawable.ic_search_unfilled,
        description = R.string.navigation_search,
        route = SearchRoute
    ),
    BottomBarItem(
        selectedIcon = R.drawable.ic_camera_filled,
        unselectedIcon = R.drawable.ic_camera_unfilled,
        description = R.string.navigation_camera,
        route = PostRoute
    ),
    BottomBarItem(
        selectedIcon = R.drawable.ic_map_filled,
        unselectedIcon = R.drawable.ic_map_unfilled,
        description = R.string.navigation_map,
        route = MapRoute
    )
)

/**
 * The whole app: the screen the user is on, which draws its own top bar, above the bottom bar.
 *
 * Feed is the screen the app opens to. To add a screen with its own tab:
 * 1. In its own package, `ui/<feature>/`, add the screen, which draws its own top bar, a
 *    `@Serializable` route object, and a `NavGraphBuilder.add<Feature>Screen()` function that
 *    registers the screen under the route with `opaqueComposable`; `ui/feed/FeedRoute.kt` is the
 *    example
 * 2. Call that function in the NavHost below
 * 3. Set the matching item's route in [BOTTOM_BAR_ITEMS]
 *    to the feature's route object.
 *
 * Do all three in the same pull request, so no tab ever opens an empty screen. Screens should
 * not edit this file beyond those two lines; keep everything else in the feature's package
 *
 * Profile is not a tab: Feed's profile button opens it, and Home stays selected while it is open.
 * A screen opened from a tab keeps that tab selected, such as a profile opened from Home or from
 * Search, or Log in opened from Post. Pressing Home always shows the feed itself, closing Profile
 * or any screen opened from it, even from another tab. Pressing the selected Search, Post or Map
 * tab returns to the screen it opens to.
 * Every screen draws its own top bar, [edu.csuci.tweeter.ui.navigation.TweeterTopBar] on the tabs'
 * screens and [edu.csuci.tweeter.ui.navigation.BackTopBar] on screens opened from them, so a bar
 * comes and goes with its screen. Profile and Post open Log in and Create account for guests, and
 * the tab they were opened from stays selected. Profile's "Edit profile" button opens Edit
 * profile, which hides the bottom bar too.
 *
 * A tab left open keeps its state, but only the open screen is composed, with one exception: once
 * Map has been opened, the map stays composed under the NavHost, so that it is drawn and ready the
 * moment the user switches back to it. Until then it isn't composed at all, so the app doesn't
 * create it or load its tiles for users who never open Map. Every other screen hides it with a
 * background of its own (see `opaqueComposable`), and Map's route draws nothing over it. The map
 * counts as shown while the NavHost composes none of those screens, which follows what the
 * NavHost draws rather than the back stack, which changes a few frames earlier.
 *
 * Each time [feedOpenings] emits, as when a notification about a post is tapped, the app opens
 * the feed itself, as pressing Home does.
 *
 * @param modifier Applied to the whole app
 * @param feedOpenings Asks the app to open the feed, which then shows the post it was asked to.
 */
@Composable
fun TweeterApp(modifier: Modifier = Modifier, feedOpenings: Flow<Unit> = emptyFlow()) {
    val navController = rememberNavController()
    val mapCover = rememberSaveable(saver = MapCover.Saver) {
        MapCover(hidesMapUntilCounted = true)
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val isOnMap = destination?.hasRoute(MapRoute::class) == true
    // Set as Map first opens, and kept, also when Android ends the app in the background.
    var hasOpenedMap by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(isOnMap) {
        if (isOnMap) {
            hasOpenedMap = true
        }
    }
    LaunchedEffect(feedOpenings) {
        feedOpenings.collect { navController.navigateToFeed() }
    }
    val isOnEditProfile = destination?.hasRoute(EditProfileRoute::class) == true
    // Every navigation changes the top of the back stack, so it's found again only then.
    val selectedIndex = remember(backStackEntry) {
        selectedTabIndex(BOTTOM_BAR_ITEMS, navController.screenBackStack().map { it.destination })
    }
    val openLogIn = {
        navController.navigate(LogInRoute) {
            launchSingleTop = true
        }
    }
    val openCreateAccount = {
        navController.navigate(CreateAccountRoute) {
            launchSingleTop = true
        }
    }
    Scaffold(
        modifier = modifier,
        bottomBar = {
            if (!isOnEditProfile) {
                TweeterBottomBar(
                    items = BOTTOM_BAR_ITEMS,
                    selectedIndex = selectedIndex,
                    onSelect = { index ->
                        val route = BOTTOM_BAR_ITEMS[index].route
                        when {
                            route == null -> Unit
                            route == FeedRoute -> navController.navigateToFeed()
                            index == selectedIndex -> navController.returnToTab(route)
                            else -> navController.navigateToTopLevel(route)
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        // innerPadding includes the status bar; consuming it stops each screen's own top bar from
        // padding below the status bar a second time.
        Box(
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            CompositionLocalProvider(LocalMapCover provides mapCover) {
                // Composed before the map, so that the map's Back handler, composed with it, comes
                // after the NavHost's and takes Back first, also when both are composed at once,
                // as when the activity is recreated.
                TweeterNavHost(navController, openLogIn, openCreateAccount)
                if (hasOpenedMap || isOnMap) {
                    MapScreen(
                        isShown = !mapCover.hidesMap,
                        onShowInFeed = { navController.navigateToFeed() },
                        // Drawn under the NavHost's screens, though composed after them.
                        modifier = Modifier.zIndex(-1f)
                    )
                }
                // After the screens the NavHost composed have counted themselves: side effects
                // run after the DisposableEffects they count themselves in.
                SideEffect { mapCover.finishFirstCount() }
            }
        }
    }
}

/**
 * The NavHost of every screen, which opens to Feed.
 *
 * @param openLogIn Opens Log in, for screens that ask guests to log in.
 * @param openCreateAccount Opens Create account, for those screens too.
 */
@Composable
private fun TweeterNavHost(
    navController: NavHostController,
    openLogIn: () -> Unit,
    openCreateAccount: () -> Unit
) {
    NavHost(
        navController = navController,
        startDestination = FeedRoute,
        // Screens switch without fading: a fade keeps the screen being left on view for its whole
        // length.
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None }
    ) {
        val openUserProfile = { userUid: String ->
            navController.navigate(UserProfileRoute(userUid)) {
                launchSingleTop = true
            }
        }
        val openAnimal = { animal: String ->
            navController.navigate(AnimalRoute(animal)) {
                launchSingleTop = true
            }
        }
        val openVoting = { postId: String ->
            navController.navigate(VotingRoute(postId)) {
                launchSingleTop = true
            }
        }
        val openSavedPosts = {
            navController.navigate(SavedPostsRoute) {
                launchSingleTop = true
            }
        }
        val openSettings: () -> Unit = {
            navController.navigate(SettingsRoute) {
                launchSingleTop = true
            }
        }

        addFeedScreen(
            onShowOnMap = { navController.navigateToTopLevel(MapRoute) },
            onLogIn = openLogIn,
            onOpenProfile = openUserProfile,
            onOpenAnimal = openAnimal,
            onOpenVoting = openVoting,
            topBarActions = {
                ProfileButton(
                    onClick = {
                        navController.navigate(ProfileRoute) {
                            launchSingleTop = true
                        }
                    }
                )
            }
        )
        addSearchScreen(
            onOpenProfile = openUserProfile,
            onOpenAnimal = openAnimal
        )
        addAnimalScreen(
            onBack = { navController.navigateUp() },
            onShowOnMap = { navController.navigateToTopLevel(MapRoute) },
            onOpenProfile = openUserProfile,
            onLogIn = openLogIn,
            onOpenAnimal = openAnimal,
            onOpenVoting = openVoting
        )
        addVotingScreen(
            onBack = { navController.navigateUp() },
            onOpenAnimal = openAnimal,
            onLogIn = openLogIn
        )
        addPostScreen(
            onLogIn = openLogIn,
            onCreateAccount = openCreateAccount,
            onClose = { navController.navigateUp() },
            onPosted = { navController.navigateToFeed() }
        )
        addMapScreen()
        addProfileScreen(
            onBack = { navController.navigateUp() },
            onLogIn = openLogIn,
            onCreateAccount = openCreateAccount,
            onEditProfile = {
                navController.navigate(EditProfileRoute) {
                    launchSingleTop = true
                }
            },
            onOpenSavedPosts = openSavedPosts,
            onOpenSettings = openSettings
        )
        addSavedPostsScreen(
            onBack = { navController.navigateUp() },
            onShowOnMap = { navController.navigateToTopLevel(MapRoute) },
            onOpenProfile = openUserProfile,
            onLogIn = openLogIn,
            onOpenAnimal = openAnimal,
            onOpenVoting = openVoting
        )
        addUserProfileScreen(
            onBack = { navController.navigateUp() },
            onLogIn = openLogIn,
            onCreateAccount = openCreateAccount,
            onEditProfile = {
                navController.navigate(EditProfileRoute) {
                    launchSingleTop = true
                }
            },
            onOpenSavedPosts = openSavedPosts,
            onOpenSettings = openSettings
        )
        addEditProfileScreen(onClose = { navController.navigateUp() })
        addSettingsScreen(
            onBack = { navController.navigateUp() },
            onLoggedOut = {
                if (!navController.popBackStack(ProfileRoute, inclusive = false)) {
                    navController.navigateUp()
                }
            },
            onOpenFollowRequests = {
                navController.navigate(FollowRequestsRoute) {
                    launchSingleTop = true
                }
            }
        )

        addFollowRequestsScreen(
            onBack = {
                navController.popBackStack<FollowRequestsRoute>(inclusive = true)
            },
            settingsEntry = {
                navController.getBackStackEntry(SettingsRoute)
            }
        )

        addLogInScreen(
            onBack = { navController.navigateUp() },
            onAuthenticated = { navController.popBackStack() }
        )

        addCreateAccountScreen(
            onBack = { navController.navigateUp() },
            onAuthenticated = { navController.popBackStack() }
        )
    }
}

/**
 * Opens the Home tab on the feed itself, closing any screen opened from it, such as Profile or
 * Log in, which the tab would otherwise restore over the feed. Pressing Home and Map's popup both
 * use it.
 */
private fun NavHostController.navigateToFeed() {
    navigateToTopLevel(FeedRoute)
    returnToTab(FeedRoute)
}

/**
 * Switches to the tab of [route], keeping the screens opened in each tab while another is open,
 * without stacking a second copy of a screen that is already on top.
 */
private fun NavHostController.navigateToTopLevel(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * Shows the screen the tab of [route] opens to, closing the screens opened from it, such as
 * Profile on Home or Log in on Post: what tapping the tab that is already selected does.
 * [navigateToTopLevel] would restore those screens instead.
 */
private fun NavHostController.returnToTab(route: Any) {
    popBackStack(route, inclusive = false)
}
