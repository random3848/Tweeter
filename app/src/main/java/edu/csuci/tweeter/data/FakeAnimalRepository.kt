package edu.csuci.tweeter.data

/**
 * An [AnimalRepository] that searches a fixed list in memory, for tests and for working offline.
 * It knows only the animals' names and groups.
 *
 * Names starting with the query rank above names that only contain it; otherwise the list's order
 * is kept.
 *
 * @param animals The names it searches.
 * @param groups The iNaturalist groups of the animals.
 */
class FakeAnimalRepository(
    private val animals: List<String> = SAMPLE_ANIMALS,
    private val groups: Map<String, String> = SAMPLE_ANIMAL_GROUPS
) : AnimalRepository {
    override suspend fun searchAnimals(query: String): List<AnimalSuggestion> {
        val text = query.trim()
        if (text.isEmpty()) {
            return emptyList()
        }

        val matches = animals.filter { it.contains(text, ignoreCase = true) }
        return matches.sortedByDescending { it.startsWith(text, ignoreCase = true) }
            .map { name -> AnimalSuggestion(name, groups[name].orEmpty()) }
    }

    override suspend fun getAnimal(name: String): Animal? {
        val text = name.trim()
        return animals.find { it.equals(text, ignoreCase = true) }?.let { Animal(name = it) }
    }
}

/**
 * Animals [FakeAnimalRepository] searches by default: ones people see around CSU Channel Islands.
 * Add or change them freely; nothing depends on the exact list.
 */
val SAMPLE_ANIMALS: List<String> = listOf(
    "Anna's hummingbird",
    "Bobcat",
    "Brown pelican",
    "California ground squirrel",
    "California scrub-jay",
    "California sea lion",
    "Coyote",
    "Desert cottontail",
    "Gopher snake",
    "Great blue heron",
    "Harbor seal",
    "Island fox",
    "Monarch butterfly",
    "Mule deer",
    "North American river otter",
    "Orb weaver",
    "Red-tailed hawk",
    "Snowy egret",
    "Western fence lizard",
    "Western gull"
)

/** The iNaturalist group for each default sample animal. */
val SAMPLE_ANIMAL_GROUPS: Map<String, String> = mapOf(
    "Anna's hummingbird" to "Aves",
    "Bobcat" to "Mammalia",
    "Brown pelican" to "Aves",
    "California ground squirrel" to "Mammalia",
    "California scrub-jay" to "Aves",
    "California sea lion" to "Mammalia",
    "Coyote" to "Mammalia",
    "Desert cottontail" to "Mammalia",
    "Gopher snake" to "Reptilia",
    "Great blue heron" to "Aves",
    "Harbor seal" to "Mammalia",
    "Island fox" to "Mammalia",
    "Monarch butterfly" to "Insecta",
    "Mule deer" to "Mammalia",
    "North American river otter" to "Mammalia",
    "Orb weaver" to "Arachnida",
    "Red-tailed hawk" to "Aves",
    "Snowy egret" to "Aves",
    "Western fence lizard" to "Reptilia",
    "Western gull" to "Aves"
)
