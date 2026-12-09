package edu.csuci.tweeter.data

/** The animal groups posts can be filtered by, taken from iNaturalist's iconic taxa. */
enum class PostCategory(private val iconicTaxonName: String?) {
    /** Birds (Aves). */
    BIRDS("Aves"),

    /** Mammals (Mammalia). */
    MAMMALS("Mammalia"),

    /** Reptiles (Reptilia). */
    REPTILES("Reptilia"),

    /** Amphibians (Amphibia). */
    AMPHIBIANS("Amphibia"),

    /** Fish (Actinopterygii). */
    FISH("Actinopterygii"),

    /** Insects (Insecta). */
    INSECTS("Insecta"),

    /** Spiders and their relatives (Arachnida). */
    ARACHNIDS("Arachnida"),

    /** Mollusks (Mollusca). */
    MOLLUSKS("Mollusca"),

    /** Any other animal, or a post saved without a group. */
    OTHER_ANIMALS(null);

    companion object {
        private val byIconicTaxonName: Map<String, PostCategory> =
            entries.mapNotNull { category ->
                category.iconicTaxonName?.let { it to category }
            }.toMap()

        /**
         * Returns the category for an iNaturalist [iconicTaxonName] such as "Aves", or
         * [OTHER_ANIMALS] when it is null or not one of the listed groups.
         */
        fun fromIconicTaxonName(iconicTaxonName: String?): PostCategory =
            byIconicTaxonName[iconicTaxonName] ?: OTHER_ANIMALS
    }
}
