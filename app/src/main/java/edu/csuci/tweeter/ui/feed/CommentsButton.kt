package edu.csuci.tweeter.ui.feed

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.csuci.tweeter.R
import edu.csuci.tweeter.ui.comments.CommentsViewModel

/**
 * Opens or closes a post's comments, with a count when there is at least one.
 *
 * @param postId The post whose comments are counted.
 * @param isOpen Whether the comments are open.
 * @param onClick Opens or closes the comments.
 * @param commentsViewModel Supplies the comments, shared with the open comments section.
 */
@Composable
fun CommentsButton(
    postId: String,
    isOpen: Boolean,
    onClick: () -> Unit,
    commentsViewModel: CommentsViewModel = viewModel(
        key = postId,
        factory = CommentsViewModel.createFactory(postId)
    )
) {
    val state by commentsViewModel.uiState.collectAsStateWithLifecycle()
    val commentCount = state.comments.size

    Row(
        modifier = Modifier.padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconToggleButton(
            checked = isOpen,
            onCheckedChange = { onClick() }
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_comment),
                contentDescription = stringResource(R.string.feed_open_comments),
                tint = if (isOpen) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }

        if (!state.isLoading && !state.hasFailed && commentCount > 0) {
            Text(
                text = commentCount.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 8.dp)
            )
        }
    }
}
