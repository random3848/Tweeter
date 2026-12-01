package edu.csuci.tweeter.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PostCategoryTest {
    @Test
    fun inferFor_birds() {
        assertEquals(PostCategory.BIRDS, PostCategory.inferFor("Bald Eagle"))
        assertEquals(PostCategory.BIRDS, PostCategory.inferFor("Anna's Hummingbird"))
        assertEquals(PostCategory.BIRDS, PostCategory.inferFor("Brown pelican"))
    }

    @Test
    fun inferFor_insects() {
        assertEquals(PostCategory.INSECTS, PostCategory.inferFor("Orb weaver"))
        assertEquals(PostCategory.INSECTS, PostCategory.inferFor("Monarch Butterfly"))
    }

    @Test
    fun inferFor_fish() {
        assertEquals(PostCategory.FISH, PostCategory.inferFor("Rainbow Trout"))
        assertEquals(PostCategory.FISH, PostCategory.inferFor("Great White Shark"))
    }

    @Test
    fun inferFor_plants() {
        assertEquals(PostCategory.PLANTS, PostCategory.inferFor("Coast Live Oak"))
        assertEquals(PostCategory.PLANTS, PostCategory.inferFor("Pine Tree"))
    }

    @Test
    fun inferFor_fungi() {
        assertEquals(PostCategory.FUNGI, PostCategory.inferFor("Fly Agaric Mushroom"))
    }

    @Test
    fun inferFor_animalsDefault() {
        assertEquals(PostCategory.ANIMALS, PostCategory.inferFor("Island Fox"))
        assertEquals(PostCategory.ANIMALS, PostCategory.inferFor("Coyote"))
        assertEquals(PostCategory.ANIMALS, PostCategory.inferFor("Elephant"))
    }
}
