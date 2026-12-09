package edu.csuci.tweeter.ui.post

import edu.csuci.tweeter.data.Animal
import edu.csuci.tweeter.data.AnimalLookupException
import edu.csuci.tweeter.data.AnimalRepository
import edu.csuci.tweeter.data.AnimalSuggestion
import edu.csuci.tweeter.data.FakeAnimalRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AnimalPickerViewModelTest {
    private val animals = listOf(
        AnimalSuggestion("Red-tailed hawk", "Aves"),
        AnimalSuggestion("Island fox", "Mammalia"),
        AnimalSuggestion("Hawk moth", "")
    )

    // Runs the searches' waits for typing to pause in virtual time.
    private val scheduler = TestCoroutineScheduler()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher(scheduler))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun init_emptyFieldIsComplete() {
        val viewModel = createViewModel()

        assertEquals("", viewModel.query)
        assertEquals(emptyList<AnimalSuggestion>(), viewModel.suggestions)
        assertTrue(viewModel.isComplete)
    }

    @Test
    fun updateQuery_suggestsMatchingAnimals() {
        val viewModel = createViewModel()

        viewModel.typeQuery("hawk")

        assertEquals(
            listOf(
                AnimalSuggestion("Hawk moth", ""),
                AnimalSuggestion("Red-tailed hawk", "Aves")
            ),
            viewModel.suggestions
        )
    }

    @Test
    fun updateQuery_textNotChosenFromSuggestions_isNotComplete() {
        val viewModel = createViewModel()

        viewModel.typeQuery("hawk")

        assertFalse(viewModel.isComplete)
    }

    @Test
    fun updateQuery_blank_isCompleteWithoutSuggestions() {
        val viewModel = createViewModel()
        viewModel.typeQuery("hawk")

        viewModel.typeQuery(" ")

        assertEquals(emptyList<AnimalSuggestion>(), viewModel.suggestions)
        assertTrue(viewModel.isComplete)
    }

    @Test
    fun updateQuery_blank_hidesSuggestionsAtOnce() {
        val viewModel = createViewModel()
        viewModel.typeQuery("hawk")

        viewModel.updateQuery("")

        assertEquals(emptyList<AnimalSuggestion>(), viewModel.suggestions)
    }

    @Test
    fun updateQuery_blank_searchesNothing() {
        val repository = CountingAnimalRepository()
        val viewModel = AnimalPickerViewModel(repository)

        viewModel.typeQuery(" ")

        assertEquals(emptyList<String>(), repository.queries)
    }

    @Test
    fun chooseAnimal_fillsFieldAndHidesSuggestions() {
        val viewModel = createViewModel()
        viewModel.typeQuery("fox")
        val suggestion = AnimalSuggestion("Island fox", "Mammalia")

        viewModel.chooseAnimal(suggestion)

        assertEquals("Island fox", viewModel.query)
        assertEquals(suggestion, viewModel.chosenAnimal)
        assertEquals(emptyList<AnimalSuggestion>(), viewModel.suggestions)
        assertTrue(viewModel.isComplete)
    }

    @Test
    fun updateQuery_afterChoosing_forgetsChoice() {
        val viewModel = createViewModel()
        viewModel.chooseAnimal(AnimalSuggestion("Island fox", "Mammalia"))

        viewModel.typeQuery("Island fo")

        assertNull(viewModel.chosenAnimal)
        assertFalse(viewModel.isComplete)
    }

    @Test
    fun clear_emptiesField() {
        val viewModel = createViewModel()
        viewModel.typeQuery("fox")
        viewModel.chooseAnimal(AnimalSuggestion("Island fox", "Mammalia"))

        viewModel.clear()

        assertEquals("", viewModel.query)
        assertNull(viewModel.chosenAnimal)
        assertEquals(emptyList<AnimalSuggestion>(), viewModel.suggestions)
    }

    @Test
    fun init_isNotUnknown() {
        assertFalse(createViewModel().isUnknown)
    }

    @Test
    fun markUnknown_emptiesFieldAndForgetsChoice() {
        val viewModel = createViewModel()
        viewModel.updateQuery("fox")
        viewModel.chooseAnimal(AnimalSuggestion("Island fox", "Mammalia"))

        viewModel.markUnknown()

        assertTrue(viewModel.isUnknown)
        assertEquals("", viewModel.query)
        assertNull(viewModel.chosenAnimal)
        assertTrue(viewModel.isComplete)
    }

    @Test
    fun markUnknown_whileSearching_doesNotShowSuggestionsAfterward() {
        val repository = SlowAnimalRepository()
        val viewModel = AnimalPickerViewModel(repository)
        viewModel.updateQuery("fox")

        viewModel.markUnknown()
        repository.finish("fox", listOf(AnimalSuggestion("Island fox", "")))

        assertEquals(emptyList<AnimalSuggestion>(), viewModel.suggestions)
    }

    @Test
    fun chooseAnimal_afterMarkingUnknown_isNoLongerUnknown() {
        val viewModel = createViewModel()
        viewModel.markUnknown()

        viewModel.chooseAnimal(AnimalSuggestion("Island fox", "Mammalia"))

        assertFalse(viewModel.isUnknown)
    }

    @Test
    fun updateQuery_afterMarkingUnknown_isNoLongerUnknown() {
        val viewModel = createViewModel()
        viewModel.markUnknown()

        viewModel.updateQuery("fo")

        assertFalse(viewModel.isUnknown)
    }

    @Test
    fun clear_afterMarkingUnknown_isNoLongerUnknown() {
        val viewModel = createViewModel()
        viewModel.markUnknown()

        viewModel.clear()

        assertFalse(viewModel.isUnknown)
    }

    @Test
    fun updateQuery_earlierSearchFinishesLast_keepsLatestSuggestions() {
        val repository = SlowAnimalRepository()
        val viewModel = AnimalPickerViewModel(repository)
        viewModel.typeQuery("ha")
        viewModel.typeQuery("hawk")

        repository.finish("hawk", listOf(AnimalSuggestion("Red-tailed hawk", "Aves")))
        repository.finish(
            "ha",
            listOf(AnimalSuggestion("Harbor seal", ""), AnimalSuggestion("Red-tailed hawk", "Aves"))
        )

        assertEquals(listOf(AnimalSuggestion("Red-tailed hawk", "Aves")), viewModel.suggestions)
    }

    @Test
    fun chooseAnimal_whileSearching_doesNotShowSuggestionsAfterward() {
        val repository = SlowAnimalRepository()
        val viewModel = AnimalPickerViewModel(repository)
        viewModel.typeQuery("fox")

        viewModel.chooseAnimal(AnimalSuggestion("Island fox", ""))
        repository.finish("fox", listOf(AnimalSuggestion("Island fox", "")))

        assertEquals(emptyList<AnimalSuggestion>(), viewModel.suggestions)
    }

    @Test
    fun updateQuery_whileTyping_searchesOnceTypingPauses() {
        val repository = CountingAnimalRepository()
        val viewModel = AnimalPickerViewModel(repository)

        viewModel.updateQuery("f")
        viewModel.updateQuery("fo")
        viewModel.updateQuery("fox")
        scheduler.advanceUntilIdle()

        assertEquals(listOf("fox"), repository.queries)
    }

    @Test
    fun updateQuery_searchFails_reportsFailureWithoutSuggestions() {
        val viewModel = AnimalPickerViewModel(UnreachableAnimalRepository())

        viewModel.typeQuery("fox")

        assertTrue(viewModel.searchFailed)
        assertEquals(emptyList<AnimalSuggestion>(), viewModel.suggestions)
    }

    @Test
    fun updateQuery_afterFailedSearch_forgetsFailure() {
        val viewModel = AnimalPickerViewModel(UnreachableAnimalRepository())
        viewModel.typeQuery("fox")

        viewModel.updateQuery("foxe")

        assertFalse(viewModel.searchFailed)
    }

    @Test
    fun clear_afterFailedSearch_forgetsFailure() {
        val viewModel = AnimalPickerViewModel(UnreachableAnimalRepository())
        viewModel.typeQuery("fox")

        viewModel.clear()

        assertFalse(viewModel.searchFailed)
    }

    private fun createViewModel() = AnimalPickerViewModel(FakeAnimalRepository(animals))

    // Types [text] into the field, then waits for the search that starts once typing pauses.
    private fun AnimalPickerViewModel.typeQuery(text: String) {
        updateQuery(text)
        scheduler.advanceUntilIdle()
    }

    /** An [AnimalRepository] that records the queries it was asked to search. */
    private class CountingAnimalRepository : AnimalRepository {
        val queries = mutableListOf<String>()

        override suspend fun searchAnimals(query: String): List<AnimalSuggestion> {
            queries += query
            return emptyList()
        }

        override suspend fun getAnimal(name: String): Animal? = null
    }

    /** An [AnimalRepository] that can't be reached. */
    private class UnreachableAnimalRepository : AnimalRepository {
        override suspend fun searchAnimals(query: String): List<AnimalSuggestion> =
            throw AnimalLookupException("Searching \"$query\" failed")

        override suspend fun getAnimal(name: String): Animal? =
            throw AnimalLookupException("Reading \"$name\" failed")
    }

    /** An [AnimalRepository] whose searches each wait until the test finishes them. */
    private class SlowAnimalRepository : AnimalRepository {
        private val results = mutableMapOf<String, CompletableDeferred<List<AnimalSuggestion>>>()

        override suspend fun searchAnimals(query: String): List<AnimalSuggestion> =
            resultFor(query).await()

        override suspend fun getAnimal(name: String): Animal? = null

        fun finish(query: String, animals: List<AnimalSuggestion>) {
            resultFor(query).complete(animals)
        }

        private fun resultFor(query: String) = results.getOrPut(query) { CompletableDeferred() }
    }
}
