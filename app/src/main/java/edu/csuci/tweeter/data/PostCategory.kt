package edu.csuci.tweeter.data

import androidx.annotation.StringRes
import edu.csuci.tweeter.R

/**
 * The nature categories posts can be filtered by, mapping iNaturalist groups:
 * - Birds: Aves
 * - Insects: Insecta
 * - Fish: Actinopterygii
 * - Plants: Plantae
 * - Fungi: Fungi
 * - Animals: Everything else in the animal kingdom (Mammals, Reptiles, Amphibians, etc.)
 */
enum class PostCategory(@param:StringRes val labelRes: Int) {
    /** Birds (Aves). */
    BIRDS(R.string.category_birds),

    /** Insects (Insecta). */
    INSECTS(R.string.category_insects),

    /** Fish (Actinopterygii). */
    FISH(R.string.category_fish),

    /** Plants (Plantae). */
    PLANTS(R.string.category_plants),

    /** Fungi (Fungi). */
    FUNGI(R.string.category_fungi),

    /** Animals (everything else in the animal kingdom). */
    ANIMALS(R.string.category_animals);

    /** Infers the category of a post based on its [animalType]. */
    companion object {
        fun inferFor(animalType: String): PostCategory {
            val lower = animalType.lowercase()
            return when {
                lower.contains("bird") || lower.contains("hummingbird") ||
                    lower.contains("eagle") || lower.contains("owl") ||
                    lower.contains("gull") || lower.contains("hawk") -> {
                    BIRDS
                }

                lower.contains("insect") || lower.contains("spider") ||
                    lower.contains("beetle") || lower.contains("butterfly") ||
                    lower.contains("moth") || lower.contains("bee") ||
                    lower.contains("ant") || lower.contains("wasp") ||
                    lower.contains("orb weaver") -> {
                    INSECTS
                }

                lower.contains("fish") || lower.contains("shark") ||
                    lower.contains("salmon") || lower.contains("trout") -> {
                    FISH
                }

                lower.contains("plant") || lower.contains("tree") ||
                    lower.contains("oak") || lower.contains("flower") ||
                    lower.contains("fern") || lower.contains("grass") -> {
                    PLANTS
                }

                lower.contains("fungi") || lower.contains("mushroom") ||
                    lower.contains("toadstool") -> {
                    FUNGI
                }

                else -> ANIMALS
            }
        }
    }
}
