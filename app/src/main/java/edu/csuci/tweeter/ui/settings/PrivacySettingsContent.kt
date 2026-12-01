package edu.csuci.tweeter.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import edu.csuci.tweeter.R
import edu.csuci.tweeter.ui.profile.ProfileAvatar

/** Privacy controls and incoming follow requests displayed within Settings. */
@Composable
internal fun PrivacySettingsContent(
    state: PrivacySettingsState,
    enabled: Boolean,
    onPrivateChange: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onAccept: (String) -> Unit,
    onDecline: (String) -> Unit
) {
    SettingsSectionTitle(text = stringResource(R.string.settings_privacy))

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_private_account),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )

                Switch(
                    checked = state.isPrivate == true,
                    onCheckedChange = onPrivateChange,
                    enabled = enabled && state.isPrivate != null && !state.isChanging
                )
            }

            Text(
                text = stringResource(
                    when (state.isPrivate) {
                        true -> R.string.settings_private_description
                        false -> R.string.settings_public_description
                        null -> R.string.settings_privacy_description
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (state.isChanging || (state.isPrivate == null && !state.privacyFailed)) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
            }

            if (state.privacyFailed) {
                Text(
                    text = stringResource(R.string.settings_privacy_load_failed),
                    color = MaterialTheme.colorScheme.error
                )

                TextButton(
                    onClick = onRetry,
                    enabled = enabled && !state.isChanging
                ) {
                    Text(text = stringResource(R.string.profile_follow_retry))
                }
            }

            if (state.actionFailed) {
                Text(
                    text = stringResource(R.string.settings_privacy_save_failed),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    SettingsSectionTitle(text = stringResource(R.string.settings_follow_requests))

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when {
                state.requestsFailed -> {
                    Text(
                        text = stringResource(R.string.settings_requests_failed),
                        color = MaterialTheme.colorScheme.error
                    )

                    TextButton(
                        onClick = onRetry,
                        enabled = enabled && !state.isChanging
                    ) {
                        Text(text = stringResource(R.string.profile_follow_retry))
                    }
                }

                state.requestsLoading -> {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }

                state.requests.isEmpty() -> {
                    Text(text = stringResource(R.string.settings_no_requests))
                }

                else -> {
                    state.requests.forEach { profile ->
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

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = { onAccept(profile.uid) },
                                enabled = enabled && !state.isChanging
                            ) {
                                Text(text = stringResource(R.string.settings_accept))
                            }

                            TextButton(
                                onClick = { onDecline(profile.uid) },
                                enabled = enabled && !state.isChanging
                            ) {
                                Text(text = stringResource(R.string.settings_decline))
                            }
                        }

                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(
            start = 20.dp,
            top = 24.dp,
            end = 20.dp,
            bottom = 8.dp
        )
    )
}
