package edu.csuci.tweeter.ui.post

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.csuci.tweeter.TweeterApplication
import edu.csuci.tweeter.data.AnimalLookupException
import edu.csuci.tweeter.data.AnimalRepository
import edu.csuci.tweeter.data.AnimalSuggestion
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// How long typing must pause before the field searches what was typed, so that a search goes out
// once per word rather than per keystroke, as iNaturalist asks of apps.
private const val TYPING_PAUSE_MILLIS = 300L

/**
 * The animal field of a new post: suggests animals as the user types and holds the one they
 * choose.
 *
 * A post names its animal with one of the suggestions or leaves it empty, so the field is
 * [isComplete] only then; text the user typed without choosing a suggestion isn't posted. A post
 * that names no animal asks others what it is, which the user can also say outright with
 * [markUnknown]. The field searches once the user pauses typing.
 *
 * The dialog that votes for another animal on a post's animal
 * ([edu.csuci.tweeter.ui.voting.AnimalVoteDialog]) searches with it too, and only reads
 * [query] and [suggestions].
 *
 * @param animalRepository Where the suggestions come from.
 */
class AnimalPickerViewModel(private val animalRepository: AnimalRepository) : ViewModel() {
    private var searchJob: Job? = null

    /** The text in the field. */
    var query by mutableStateOf("")
        private set

    /** The animal chosen from the suggestions, or null while none is. */
    var chosenAnimal by mutableStateOf<AnimalSuggestion?>(null)
        private set

    /** Animals matching [query], best first; empty once one is chosen or the field is blank. */
    var suggestions by mutableStateOf<List<AnimalSuggestion>>(emptyList())
        private set

    /**
     * Whether the user said they don't know what animal it is ([markUnknown]), until they type or
     * choose one.
     */
    var isUnknown by mutableStateOf(false)
        private set

    /** Whether the last search failed, so the field has no suggestions to show. */
    var searchFailed by mutableStateOf(false)
        private set

    /** Whether the field is empty or holds a chosen animal, so the post can be shared. */
    val isComplete: Boolean
        get() = query.isBlank() || chosenAnimal != null

    /**
     * Sets the field to [text] the user typed, forgetting any chosen animal, failed search and
     * that they didn't know it, and searches it unless the user types more first. Blank text hides
     * the suggestions at once.
     */
    fun updateQuery(text: String) {
        query = text
        chosenAnimal = null
        isUnknown = false
        searchFailed = false
        // Cancelling the previous search keeps its late results from replacing these.
        searchJob?.cancel()
        if (text.isBlank()) {
            suggestions = emptyList()
            return
        }
        searchJob = viewModelScope.launch {
            delay(TYPING_PAUSE_MILLIS)
            showSuggestionsFor(text)
        }
    }

    private suspend fun showSuggestionsFor(text: String) {
        try {
            suggestions = animalRepository.searchAnimals(text)
        } catch (error: AnimalLookupException) {
            Log.w(TAG, "Searching \"$text\" failed", error)
            suggestions = emptyList()
            searchFailed = true
        }
    }

    /** Chooses [suggestion], one of the [suggestions], as the post's animal. */
    fun chooseAnimal(suggestion: AnimalSuggestion) {
        searchJob?.cancel()
        query = suggestion.name
        chosenAnimal = suggestion
        isUnknown = false
        suggestions = emptyList()
    }

    /** Chooses [name] as the post's animal, with no group. */
    fun chooseAnimal(name: String) {
        chooseAnimal(AnimalSuggestion(name, ""))
    }

    /** Empties the field, as for a new post. */
    fun clear() {
        searchJob?.cancel()
        query = ""
        chosenAnimal = null
        isUnknown = false
        suggestions = emptyList()
        searchFailed = false
    }

    /**
     * Says the user doesn't know what animal it is, which empties the field, so that the post
     * names none and asks others.
     */
    fun markUnknown() {
        clear()
        isUnknown = true
    }

    /** Creates ViewModels that search the app's shared [AnimalRepository]. */
    companion object {
        private const val TAG = "AnimalPickerViewModel"

        /** Supplies the animal repository from the application container. */
        val factory = viewModelFactory {
            initializer {
                val application = this[APPLICATION_KEY] as TweeterApplication
                AnimalPickerViewModel(animalRepository = application.container.animalRepository)
            }
        }
    }
}
