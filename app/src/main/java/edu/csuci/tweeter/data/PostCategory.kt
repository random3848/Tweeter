package edu.csuci.tweeter.data

import androidx.annotation.StringRes
import edu.csuci.tweeter.R

/**
 * The nature categories posts can be filtered by, mapping iNaturalist groups.
 *
 * @property labelRes The string resource for the category's label.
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
        private val BIRD_TERMS = setOf(
            "bird", "hummingbird", "eagle", "owl", "gull", "hawk", "pelican", "heron",
            "duck", "goose", "swan", "falcon", "raven", "crow", "sparrow", "finch",
            "pigeon", "dove", "jay", "woodpecker", "robin", "wren", "vulture", "osprey",
            "condor", "parrot", "penguin", "flamingo", "crane", "egret", "cormorant",
            "albatross", "quail", "pheasant", "turkey", "kingfisher", "bluebird",
            "blackbird", "cardinal", "swallow", "warbler", "thrush", "stork", "loon",
            "grebe", "puffin"
        )

        private val INSECT_TERMS = setOf(
            "insect", "spider", "beetle", "butterfly", "moth", "bee", "ant", "wasp",
            "orb weaver", "dragonfly", "damselfly", "cricket", "grasshopper", "mantis",
            "cicada", "ladybug", "caterpillar", "mosquito", "flea", "tick", "centipede",
            "millipede", "scorpion"
        )

        private val FISH_TERMS = setOf(
            "fish", "shark", "salmon", "trout", "tuna", "bass", "catfish", "goldfish",
            "cod", "halibut", "flounder", "herring", "sardine", "mackerel", "sturgeon",
            "eel", "ray", "skate", "guppy", "carp", "perch", "pike", "snapper", "grouper",
            "anchovy"
        )

        private val PLANT_TERMS = setOf(
            "plant", "tree", "oak", "flower", "fern", "grass", "pine", "maple", "redwood",
            "cedar", "birch", "willow", "cactus", "succulent", "moss", "shrub", "bush",
            "vine", "rose", "lily", "tulip", "daisy", "sunflower", "orchid", "ivy",
            "weed", "palm", "spruce", "fir", "cypress", "eucalyptus", "poppy", "clover",
            "dandelion", "kelp", "seaweed"
        )

        private val FUNGI_TERMS = setOf(
            "fungi",
            "fungus",
            "mushroom",
            "toadstool",
            "lichen",
            "puffball",
            "morel",
            "truffle"
        )

        /** Infers the category of a post based on its [animalType]. */
        fun inferFor(animalType: String): PostCategory {
            val lower = animalType.lowercase()
            val words = lower.split(Regex("[^a-z0-9]+")).toSet()
            return when {
                matchesAny(lower, words, BIRD_TERMS) -> BIRDS
                matchesAny(lower, words, INSECT_TERMS) -> INSECTS
                matchesAny(lower, words, FISH_TERMS) -> FISH
                matchesAny(lower, words, PLANT_TERMS) -> PLANTS
                matchesAny(lower, words, FUNGI_TERMS) -> FUNGI
                else -> ANIMALS
            }
        }

        private fun matchesAny(fullText: String, words: Set<String>, terms: Set<String>): Boolean =
            terms.any { term ->
                if (" " in term) {
                    fullText.contains(term)
                } else {
                    term in words
                }
            }
    }
}
