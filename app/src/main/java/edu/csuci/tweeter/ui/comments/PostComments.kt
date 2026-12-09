package edu.csuci.tweeter.ui.comments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.csuci.tweeter.R
import edu.csuci.tweeter.data.Comment
import edu.csuci.tweeter.ui.timeAgoText

/**
 * A post's comments, opened under the post, oldest first.
 *
 * Registered users can add comments and delete their own after confirmation.
 *
 * @param postId The post whose comments show.
 * @param onLogIn Opens Log in for guests.
 * @param modifier Applied to the comments.
 * @param commentsViewModel Reads, sends and deletes comments. Keyed by post.
 */
@Composable
fun PostComments(
    postId: String,
    onLogIn: () -> Unit,
    modifier: Modifier = Modifier,
    commentsViewModel: CommentsViewModel = viewModel(
        key = postId,
        factory = CommentsViewModel.createFactory(postId)
    )
) {
    val uiState by commentsViewModel.uiState.collectAsStateWithLifecycle()
    val loggedInUid by commentsViewModel.loggedInUid.collectAsStateWithLifecycle()

    var pendingDeletionId by rememberSaveable(postId, loggedInUid) {
        mutableStateOf<String?>(null)
    }

    val pendingComment = uiState.comments.firstOrNull {
        it.id == pendingDeletionId && loggedInUid != null && it.authorUid == loggedInUid
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CommentList(
            uiState = uiState,
            loggedInUid = loggedInUid,
            deletingCommentIds = commentsViewModel.deletingCommentIds,
            onDelete = { pendingDeletionId = it }
        )

        if (commentsViewModel.deleteFailed) {
            Text(
                text = stringResource(R.string.comments_delete_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
        }

        if (uiState.canComment) {
            CommentBubble(
                draft = commentsViewModel.draft,
                isSending = commentsViewModel.isSending,
                onDraftChange = commentsViewModel::changeDraft,
                onSend = commentsViewModel::sendComment
            )
        } else {
            TextButton(onClick = onLogIn) {
                Text(stringResource(R.string.comments_log_in))
            }
        }
    }

    if (pendingComment != null && !uiState.isLoading && !uiState.hasFailed) {
        AlertDialog(
            onDismissRequest = { pendingDeletionId = null },
            title = {
                Text(stringResource(R.string.comments_delete_title))
            },
            text = {
                Text(stringResource(R.string.comments_delete_message))
            },
            confirmButton = {
                TextButton(
                    enabled = pendingComment.id !in commentsViewModel.deletingCommentIds,
                    onClick = {
                        pendingDeletionId = null
                        commentsViewModel.deleteComment(pendingComment.id)
                    }
                ) {
                    Text(
                        text = stringResource(R.string.comments_delete_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletionId = null }) {
                    Text(stringResource(R.string.comments_delete_cancel))
                }
            }
        )
    }
}

@Composable
private fun CommentList(
    uiState: CommentsUiState,
    loggedInUid: String?,
    deletingCommentIds: Set<String>,
    onDelete: (String) -> Unit
) {
    when {
        uiState.isLoading -> CircularProgressIndicator(modifier = Modifier.size(24.dp))

        uiState.hasFailed -> CommentsNote(text = stringResource(R.string.comments_failed))

        uiState.comments.isEmpty() -> CommentsNote(text = stringResource(R.string.comments_empty))

        else -> {
            for (comment in uiState.comments) {
                key(comment.id) {
                    CommentItem(
                        comment = comment,
                        authorName = uiState.authorNames.getValue(comment.authorUid),
                        canDelete = loggedInUid != null && comment.authorUid == loggedInUid,
                        isDeleting = comment.id in deletingCommentIds,
                        onDelete = { onDelete(comment.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentsNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun CommentItem(
    comment: Comment,
    authorName: String,
    canDelete: Boolean,
    isDeleting: Boolean,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(authorName)
                    }
                    append(' ')
                    append(comment.text)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = timeAgoText(comment.timestamp.toEpochMilli()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (canDelete) {
            IconButton(
                onClick = onDelete,
                enabled = !isDeleting
            ) {
                if (isDeleting) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = stringResource(R.string.comments_delete),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentBubble(
    draft: String,
    isSending: Boolean,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit
) {
    OutlinedTextField(
        value = draft,
        onValueChange = onDraftChange,
        placeholder = { Text(stringResource(R.string.comments_hint)) },
        trailingIcon = {
            TextButton(onClick = onSend, enabled = draft.isNotBlank() && !isSending) {
                Text(stringResource(R.string.comments_send))
            }
        },
        maxLines = 4,
        shape = RoundedCornerShape(24.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            unfocusedBorderColor = Color.Transparent
        ),
        modifier = Modifier.fillMaxWidth()
    )
}
