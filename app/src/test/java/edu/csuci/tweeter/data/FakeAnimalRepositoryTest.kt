package edu.csuci.tweeter.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FakeAnimalRepositoryTest {
    private val repository = FakeAnimalRepository(
        animals = listOf("Red-tailed hawk", "Island fox", "Cooper's hawk", "Hawk moth"),
        groups = mapOf(
            "Red-tailed hawk" to "Aves",
            "Island fox" to "Mammalia",
            "Cooper's hawk" to "Aves",
            "Hawk moth" to "Insecta"
        )
    )

    @Test
    fun searchAnimals_blankQuery_findsNothing() = runBlocking {
        assertEquals(emptyList<AnimalSuggestion>(), repository.searchAnimals("  "))
    }

    @Test
    fun searchAnimals_noMatch_findsNothing() = runBlocking {
        assertEquals(emptyList<AnimalSuggestion>(), repository.searchAnimals("whale"))
    }

    @Test
    fun searchAnimals_matchesAnyPartOfTheName() = runBlocking {
        assertEquals(
            listOf(AnimalSuggestion("Island fox", "Mammalia")),
            repository.searchAnimals("fox")
        )
    }

    @Test
    fun searchAnimals_ignoresCaseAndSurroundingSpaces() = runBlocking {
        assertEquals(
            listOf(AnimalSuggestion("Island fox", "Mammalia")),
            repository.searchAnimals(" ISLAND FOX ")
        )
    }

    @Test
    fun searchAnimals_namesStartingWithQueryComeFirst() = runBlocking {
        assertEquals(
            listOf(
                AnimalSuggestion("Hawk moth", "Insecta"),
                AnimalSuggestion("Red-tailed hawk", "Aves"),
                AnimalSuggestion("Cooper's hawk", "Aves")
            ),
            repository.searchAnimals("hawk")
        )
    }

    @Test
    fun getAnimal_listedAnimal_findsItByNameIgnoringCase() = runBlocking {
        assertEquals("Island fox", repository.getAnimal(" island FOX ")?.name)
    }

    @Test
    fun getAnimal_unlistedAnimal_findsNothing() = runBlocking {
        assertNull(repository.getAnimal("Blue whale"))
    }

    @Test
    fun getAnimal_partOfName_findsNothing() = runBlocking {
        assertNull(repository.getAnimal("fox"))
    }
}
