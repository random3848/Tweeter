package edu.csuci.tweeter.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.csuci.tweeter.R
import edu.csuci.tweeter.data.UserProfile
import edu.csuci.tweeter.ui.navigation.BackTopBar
import edu.csuci.tweeter.ui.profile.ProfileAvatar

/**
 * Incoming follow requests for the private account.
 *
 * @param onBack Returns to Settings.
 * @param privacyViewModel The privacy ViewModel shared with Settings.
 * @param modifier Applied to the whole screen.
 *  @param enabled Whether account actions are available.
 */
@Composable
fun FollowRequestsScreen(
    onBack: () -> Unit,
    privacyViewModel: PrivacySettingsViewModel,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val state by privacyViewModel.uiState.collectAsStateWithLifecycle()
    val currentOnBack by rememberUpdatedState(onBack)

    // Close when the owner logs out or the account becomes public.
    LaunchedEffect(state.isLoggedIn, state.isPrivate) {
        if (state.isLoggedIn == false || state.isPrivate == false) {
            currentOnBack()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        BackTopBar(
            title = stringResource(R.string.settings_follow_requests),
            onBack = onBack
        )

        FollowRequestsContent(
            state = state,
            enabled = enabled,
            onRetry = privacyViewModel::retry,
            onAccept = privacyViewModel::accept,
            onDecline = privacyViewModel::decline,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
    }
}

@Composable
private fun FollowRequestsContent(
    state: PrivacySettingsState,
    enabled: Boolean,
    onRetry: () -> Unit,
    onAccept: (String) -> Unit,
    onDecline: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    when {
        state.privacyFailed -> {
            FollowRequestsError(
                text = stringResource(R.string.settings_privacy_load_failed),
                onRetry = onRetry,
                modifier = modifier
            )
        }

        state.isPrivate != true -> FollowRequestsLoading(modifier)

        state.requestsFailed -> {
            FollowRequestsError(
                text = stringResource(R.string.settings_requests_failed),
                onRetry = onRetry,
                modifier = modifier
            )
        }

        state.requestsLoading -> FollowRequestsLoading(modifier)

        else -> {
            FollowRequestsBody(
                state = state,
                enabled = enabled,
                onAccept = onAccept,
                onDecline = onDecline,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun FollowRequestsLoading(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun FollowRequestsBody(
    state: PrivacySettingsState,
    enabled: Boolean,
    onAccept: (String) -> Unit,
    onDecline: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        if (state.requestActionFailed) {
            Text(
                text = stringResource(R.string.settings_request_action_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(20.dp)
            )
        }

        FollowRequestsList(
            requests = state.requests,
            enabled = enabled && !state.isChanging,
            onAccept = onAccept,
            onDecline = onDecline,
            modifier = Modifier.fillMaxWidth().weight(1f)
        )
    }
}

@Composable
private fun FollowRequestsList(
    requests: List<UserProfile>,
    enabled: Boolean,
    onAccept: (String) -> Unit,
    onDecline: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (requests.isEmpty()) {
        FollowRequestsEmpty(
            text = stringResource(R.string.settings_no_requests),
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(items = requests, key = { it.uid }) { profile ->
            FollowRequestRow(
                profile = profile,
                enabled = enabled,
                onAccept = onAccept,
                onDecline = onDecline
            )
        }
    }
}

@Composable
private fun FollowRequestRow(
    profile: UserProfile,
    enabled: Boolean,
    onAccept: (String) -> Unit,
    onDecline: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FollowRequesterProfile(profile)

        FollowRequestActions(
            requesterUid = profile.uid,
            enabled = enabled,
            onAccept = onAccept,
            onDecline = onDecline
        )

        HorizontalDivider()
    }
}

@Composable
private fun FollowRequesterProfile(profile: UserProfile) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ProfileAvatar(
            profile = profile,
            size = 40.dp,
            initialsStyle = MaterialTheme.typography.titleMedium
        )

        Text(
            text = profile.displayName,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun FollowRequestActions(
    requesterUid: String,
    enabled: Boolean,
    onAccept: (String) -> Unit,
    onDecline: (String) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(
            onClick = { onAccept(requesterUid) },
            enabled = enabled
        ) {
            Text(stringResource(R.string.settings_accept))
        }

        TextButton(
            onClick = { onDecline(requesterUid) },
            enabled = enabled
        ) {
            Text(stringResource(R.string.settings_decline))
        }
    }
}

@Composable
private fun FollowRequestsError(text: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )

            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.profile_follow_retry))
            }
        }
    }
}

@Composable
private fun FollowRequestsEmpty(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
