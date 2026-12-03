package edu.csuci.tweeter.ui.voting

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.csuci.tweeter.R
import edu.csuci.tweeter.data.AnimalSuggestion
import edu.csuci.tweeter.ui.post.AnimalPickerViewModel

// The key of the dialog's picker among the screen's ViewModels. A screen opens one dialog at a
// time, so every post's dialog shares one picker, emptied whenever a dialog closes.
private const val PICKER_KEY = "animalVoteDialog"

/**
 * The dialog that asks "What animal do you think it is?": the user searches the animals
 * [edu.csuci.tweeter.data.AnimalRepository] knows, and picks one of them.
 *
<<<<<<< HEAD
 * @param isOwnPost Whether the post is the user's own, which picking an animal reclassifies, as a
 *     note in the dialog warns.
 * @param onPick Called with the suggestion the user picked, so the caller can use its name for a vote
 *     or the whole suggestion, with its group, to reclassify; the dialog is then closed by the
 *     caller.
=======
 * @param posterNote The note that warns the poster what picking an animal does to their own post,
 *     or null on someone else's post, where picking one votes for it.
 * @param onPick Called with the animal the user picked; the dialog is then closed by the caller.
>>>>>>> origin/development
 * @param onDismiss Closes the dialog without picking an animal.
 * @param picker Searches the animals as the user types.
 */
@Composable
internal fun AnimalVoteDialog(
    @StringRes posterNote: Int?,
    onPick: (AnimalSuggestion) -> Unit,
    onDismiss: () -> Unit,
    picker: AnimalPickerViewModel = viewModel(
        key = PICKER_KEY,
        factory = AnimalPickerViewModel.factory
    )
) {
    val close = {
        picker.clear()
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = close,
        confirmButton = {
            TextButton(onClick = close) {
                Text(stringResource(R.string.animal_vote_dialog_cancel))
            }
        },
        title = { Text(stringResource(R.string.animal_vote_dialog_title)) },
        text = {
            AnimalSearch(
                posterNote = posterNote,
                picker = picker,
                onPick = { suggestion ->
                    picker.clear()
                    onPick(suggestion)
                }
            )
        }
    )
}

// The search field, with a note under it when the search failed, and the animals that match it,
// with the note for a poster above them.
@Composable
private fun AnimalSearch(
    @StringRes posterNote: Int?,
    picker: AnimalPickerViewModel,
    onPick: (AnimalSuggestion) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (posterNote != null) {
            Text(
                text = stringResource(posterNote),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedTextField(
            value = picker.query,
            onValueChange = picker::updateQuery,
            label = { Text(stringResource(R.string.animal_vote_dialog_search)) },
            // Without a note, a failed search would look like one that matched nothing.
            supportingText = if (picker.searchFailed) {
                { Text(stringResource(R.string.post_animal_search_failed)) }
            } else {
                null
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        // Bounded, since the dialog doesn't scroll its content itself.
        LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
            items(picker.suggestions, key = { suggestion -> suggestion.name }) { suggestion ->
                Text(
                    text = suggestion.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            role = Role.Button,
                            onClick = {
                                picker.chooseAnimal(suggestion)
                                onPick(suggestion)
                            }
                        )
                        .padding(vertical = 12.dp)
                )
            }
        }
    }
}
