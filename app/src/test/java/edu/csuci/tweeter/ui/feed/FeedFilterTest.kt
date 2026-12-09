package edu.csuci.tweeter.ui.feed

import edu.csuci.tweeter.data.PostCategory
import edu.csuci.tweeter.data.PostRows
import edu.csuci.tweeter.data.PostTable
import edu.csuci.tweeter.data.SAMPLE_POSTS
import edu.csuci.tweeter.location.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

private val USER_LOCATION = GeoPoint(latitude = 34.0, longitude = -119.0)

// About 1,557 m north.
private const val UNDER_A_MILE_NORTH_DEGREES = 0.014

// About 1,668 m north.
private const val OVER_A_MILE_NORTH_DEGREES = 0.015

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
    fun select_postUnderOneMileAway_isKeptByOneMileFilter() {
        val listed = rowsOfPostNorthOfUser(UNDER_A_MILE_NORTH_DEGREES)
        val state = FeedFilterState(distanceFilter = DistanceFilter.ONE_MILE)

        val result = state.select(listed, USER_LOCATION)

        assertEquals(1, result.rows.size)
    }

    @Test
    fun select_postOverOneMileAway_isDroppedByOneMileFilter() {
        val listed = rowsOfPostNorthOfUser(OVER_A_MILE_NORTH_DEGREES)
        val state = FeedFilterState(distanceFilter = DistanceFilter.ONE_MILE)

        val result = state.select(listed, USER_LOCATION)

        assertEquals(0, result.rows.size)
    }

    @Test
    fun matches_mammalPostUnderBirds_returnsFalse() {
        val state = FeedFilterState(categories = setOf(PostCategory.BIRDS))
        assertFalse(state.matches(table, 1, null))
    }

    // The rows of one post [degreesNorth] of the user's location.
    private fun rowsOfPostNorthOfUser(degreesNorth: Double): PostRows {
        val post = SAMPLE_POSTS[0].copy(
            latitude = USER_LOCATION.latitude + degreesNorth,
            longitude = USER_LOCATION.longitude
        )
        return PostRows(PostTable.of(listOf(post)), intArrayOf(0))
    }
}
