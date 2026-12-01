package edu.csuci.tweeter.ui.feed

import edu.csuci.tweeter.data.PostCategory
import edu.csuci.tweeter.data.PostRows
import edu.csuci.tweeter.data.PostTable
import edu.csuci.tweeter.data.SAMPLE_POSTS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FeedFilterTest {
    private val birdPost = SAMPLE_POSTS[0].copy(id = "bird", iconicTaxonName = "Aves")
    private val mammalPost = SAMPLE_POSTS[0].copy(id = "mammal", iconicTaxonName = "Mammalia")
    private val table = PostTable.of(listOf(birdPost, mammalPost))
    private val rows = PostRows(table, intArrayOf(0, 1))

    @Test
    fun select_noFilter_returnsSameRows() {
        val state = FeedFilterState()
        val result = state.select(rows, null)
        assertEquals(rows, result)
    }

    @Test
    fun select_birds_keepsOnlyBirdRows() {
        val state = FeedFilterState(categories = setOf(PostCategory.BIRDS))
        val result = state.select(rows, null)
        assertEquals(1, result.rows.size)
        assertEquals("bird", table.id(result.rows[0]))
    }

    @Test
    fun select_distanceWithoutLocation_keepsAllRows() {
        val state = FeedFilterState(distanceFilter = DistanceFilter.ONE_MILE)
        val result = state.select(rows, null)
        assertEquals(2, result.rows.size)
    }

    @Test
    fun matches_mammalPostUnderBirds_returnsFalse() {
        val state = FeedFilterState(categories = setOf(PostCategory.BIRDS))
        assertFalse(state.matches(table, 1, null))
    }
}
