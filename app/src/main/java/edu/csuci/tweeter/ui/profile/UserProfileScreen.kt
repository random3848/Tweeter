package edu.csuci.tweeter.ui.profile

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.csuci.tweeter.R
import edu.csuci.tweeter.ui.navigation.BackTopBar
import edu.csuci.tweeter.ui.report.ReportUserButton

/**
 * A profile opened by selecting a user.
 *
 * The owner sees their existing profile screen and account controls.
 * Other viewers see the shared profile layout with following controls and a button that reports
 * the user.
 *
 * @param userUid The user whose profile was opened.
 * @param onBack Returns to the previous screen.
 * @param onLogIn Opens the login form.
 * @param onCreateAccount Opens registration when the owner screen needs it.
 * @param onEditProfile Opens the viewer's own profile editor.
 * @param onOpenSavedPosts Opens the posts the viewer saved, from their own profile.
 * @param modifier Applied to the whole screen.
 * @param userProfileViewModel Supplies the requested profile and ownership status.
 */
@Composable
fun UserProfileScreen(
    userUid: String,
    onBack: () -> Unit,
    onLogIn: () -> Unit,
    onCreateAccount: () -> Unit,
    onEditProfile: () -> Unit,
    onOpenSavedPosts: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    userProfileViewModel: UserProfileViewModel = viewModel(
        factory = UserProfileViewModel.createFactory(userUid)
    )
) {
    val uiState by userProfileViewModel.uiState.collectAsStateWithLifecycle()
    val state = uiState

    if (state is UserProfileUiState.Loaded && state.isOwnProfile) {
        ProfileScreen(
            onBack = onBack,
            onLogIn = onLogIn,
            onCreateAccount = onCreateAccount,
            onEditProfile = onEditProfile,
            onOpenSavedPosts = onOpenSavedPosts,
            onOpenSettings = onOpenSettings,
            modifier = modifier
        )
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        BackTopBar(
            title = stringResource(R.string.navigation_profile),
            onBack = onBack
        )

        when (state) {
            UserProfileUiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            UserProfileUiState.Failed -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.profile_load_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            is UserProfileUiState.Loaded -> {
                val followViewModel: FollowViewModel = viewModel(
                    key = "follow:$userUid",
                    factory = FollowViewModel.createFactory(userUid)
                )
                val followState by followViewModel.uiState.collectAsStateWithLifecycle()

                val postsArePrivate = state.profile.isPrivate &&
                    !state.isOwnProfile &&
                    !followState.isFollowing

                ProfileContent(
                    profile = state.profile,
                    table = state.table,
                    rows = if (postsArePrivate) IntArray(0) else state.rows,
                    postsArePrivate = postsArePrivate
                ) {
                    ProfileFollowControls(
                        userUid = userUid,
                        isLoggedIn = state.isLoggedIn,
                        isPrivate = state.profile.isPrivate,
                        onLogIn = onLogIn,
                        followViewModel = followViewModel
                    )

                    ReportUserButton(
                        userUid = userUid,
                        isLoggedIn = state.isLoggedIn,
                        onLogIn = onLogIn
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileFollowControls(
    userUid: String,
    isLoggedIn: Boolean,
    isPrivate: Boolean,
    onLogIn: () -> Unit,
    followViewModel: FollowViewModel = viewModel(
        key = "follow:$userUid",
        factory = FollowViewModel.createFactory(userUid)
    )
) {
    val uiState by followViewModel.uiState.collectAsStateWithLifecycle()

    if (!isLoggedIn) {
        FollowButton(label = R.string.profile_log_in_to_follow, onClick = onLogIn)
        return
    }

    val followLabel = if (isPrivate) R.string.profile_request_follow else R.string.profile_follow
    when (val state = uiState) {
        FollowUiState.NotAllowed, FollowUiState.Loading -> {
            FollowButton(label = followLabel, onClick = {}, enabled = false)
        }

        FollowUiState.ReadFailed -> {
            FollowButton(label = followLabel, onClick = {}, enabled = false)
            FollowFailedMessage()
            TextButton(onClick = followViewModel::retry) {
                Text(text = stringResource(R.string.profile_follow_retry))
            }
        }

        is FollowUiState.Loaded -> LoadedFollowControls(state, followLabel, followViewModel)
    }
}

// The button cancels a request, unfollows, or follows, which for a private account asks to.
@Composable
private fun LoadedFollowControls(
    state: FollowUiState.Loaded,
    @StringRes followLabel: Int,
    followViewModel: FollowViewModel
) {
    when {
        state.isRequested -> {
            FollowButton(
                label = R.string.profile_requested,
                onClick = followViewModel::cancelRequest,
                enabled = state.canChange
            )
        }

        state.isFollowing -> {
            FollowButton(
                label = R.string.profile_unfollow,
                onClick = followViewModel::unfollow,
                enabled = state.canChange
            )
        }

        else -> {
            FollowButton(
                label = followLabel,
                onClick = followViewModel::follow,
                enabled = state.canChange
            )
        }
    }

    if (state.isRequested) {
        Text(
            text = stringResource(R.string.profile_request_pending),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (state.change == FollowChange.Failed) {
        FollowFailedMessage()
    }
}

@Composable
private fun FollowButton(@StringRes label: Int, onClick: () -> Unit, enabled: Boolean = true) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
    ) {
        Text(text = stringResource(label))
    }
}

@Composable
private fun FollowFailedMessage() {
    Text(
        text = stringResource(R.string.profile_follow_failed),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error
    )
}
