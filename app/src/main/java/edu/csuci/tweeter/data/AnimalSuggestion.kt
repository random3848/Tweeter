package edu.csuci.tweeter.data

/**
 * An animal the search offers.
 *
 * @property name The name posts are tagged with ([Post.animalType]).
 * @property iconicTaxonName The iNaturalist group it belongs to, such as "Aves", which becomes
 *     [Post.iconicTaxonName]; empty when iNaturalist gives none.
 */
data class AnimalSuggestion(val name: String, val iconicTaxonName: String)
