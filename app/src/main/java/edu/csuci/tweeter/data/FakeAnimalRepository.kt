package edu.csuci.tweeter.data

/**
 * An [AnimalRepository] that searches a fixed list in memory, for tests and for working offline.
 *
 * Names starting with the query rank above names that only contain it; otherwise the list's order
 * is kept.
 *
 * @param animals The animals it searches.
 */
class FakeAnimalRepository(private val animals: List<AnimalSuggestion> = SAMPLE_ANIMALS) :
    AnimalRepository {
    override suspend fun searchAnimals(query: String): List<AnimalSuggestion> {
        val text = query.trim()
        if (text.isEmpty()) {
            return emptyList()
        }

        val matches = animals.filter { it.name.contains(text, ignoreCase = true) }
        return matches.sortedByDescending { it.name.startsWith(text, ignoreCase = true) }
    }

    override suspend fun getAnimal(name: String): Animal? {
        val text = name.trim()
        return animals.find {
            it.name.equals(text, ignoreCase = true)
        }?.let { Animal(name = it.name) }
    }
}

/**
 * Animals [FakeAnimalRepository] searches by default: ones people see around CSU Channel Islands.
 * Add or change them freely; nothing depends on the exact list.
 */
val SAMPLE_ANIMALS: List<AnimalSuggestion> = listOf(
    AnimalSuggestion("Anna's hummingbird", "Aves"),
    AnimalSuggestion("Bobcat", "Mammalia"),
    AnimalSuggestion("Brown pelican", "Aves"),
    AnimalSuggestion("California ground squirrel", "Mammalia"),
    AnimalSuggestion("California scrub-jay", "Aves"),
    AnimalSuggestion("California sea lion", "Mammalia"),
    AnimalSuggestion("Coyote", "Mammalia"),
    AnimalSuggestion("Desert cottontail", "Mammalia"),
    AnimalSuggestion("Gopher snake", "Reptilia"),
    AnimalSuggestion("Great blue heron", "Aves"),
    AnimalSuggestion("Harbor seal", "Mammalia"),
    AnimalSuggestion("Island fox", "Mammalia"),
    AnimalSuggestion("Monarch butterfly", "Insecta"),
    AnimalSuggestion("Mule deer", "Mammalia"),
    AnimalSuggestion("North American river otter", "Mammalia"),
    AnimalSuggestion("Orb weaver", "Arachnida"),
    AnimalSuggestion("Red-tailed hawk", "Aves"),
    AnimalSuggestion("Snowy egret", "Aves"),
    AnimalSuggestion("Western fence lizard", "Reptilia"),
    AnimalSuggestion("Western gull", "Aves")
)
