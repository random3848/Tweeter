package edu.csuci.tweeter.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PostCategoryTest {
    @Test
    fun fromIconicTaxonName_aves_returnsBirds() {
        assertEquals(PostCategory.BIRDS, PostCategory.fromIconicTaxonName("Aves"))
    }

    @Test
    fun fromIconicTaxonName_insecta_returnsInsects() {
        assertEquals(PostCategory.INSECTS, PostCategory.fromIconicTaxonName("Insecta"))
    }

    @Test
    fun fromIconicTaxonName_arachnida_returnsArachnids() {
        assertEquals(PostCategory.ARACHNIDS, PostCategory.fromIconicTaxonName("Arachnida"))
    }

    @Test
    fun fromIconicTaxonName_animalia_returnsAnimals() {
        assertEquals(PostCategory.OTHER_ANIMALS, PostCategory.fromIconicTaxonName("Animalia"))
    }

    @Test
    fun fromIconicTaxonName_null_returnsAnimals() {
        assertEquals(PostCategory.OTHER_ANIMALS, PostCategory.fromIconicTaxonName(null))
    }
}
