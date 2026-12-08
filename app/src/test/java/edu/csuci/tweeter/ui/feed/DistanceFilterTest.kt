package edu.csuci.tweeter.ui.feed

import edu.csuci.tweeter.data.PostRows
import edu.csuci.tweeter.data.PostTable
import edu.csuci.tweeter.data.SAMPLE_POSTS
import edu.csuci.tweeter.location.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Test

private const val METERS_PER_MILE = 1609.34

class DistanceFilterTest {
    @Test
    fun maxMeters_anywhereIsInfinite() {
        assertEquals(Double.POSITIVE_INFINITY, DistanceFilter.ANYWHERE.maxMeters, 0.0)
    }

    @Test
    fun maxMeters_oneMile() {
        assertEquals(1 * METERS_PER_MILE, DistanceFilter.ONE_MILE.maxMeters, 0.01)
    }

    @Test
    fun maxMeters_fiveMiles() {
        assertEquals(5 * METERS_PER_MILE, DistanceFilter.FIVE_MILES.maxMeters, 0.01)
    }

    @Test
    fun maxMeters_twentyFiveMiles() {
        assertEquals(25 * METERS_PER_MILE, DistanceFilter.TWENTY_FIVE_MILES.maxMeters, 0.01)
    }

    @Test
    fun select_postUnderOneMileAway_isKeptByOneMileFilter() {
        val userLocation = GeoPoint(latitude = 34.0, longitude = -119.0)
        val post = SAMPLE_POSTS[0].copy(
            latitude = userLocation.latitude + 0.014,
            longitude = userLocation.longitude
        )
        val filter = FeedFilterState(distanceFilter = DistanceFilter.ONE_MILE)
        val listed = PostRows.everyRowOf(PostTable.of(listOf(post)))

        val result = filter.select(listed, userLocation)

        assertEquals(1, result.rows.size)
    }

    @Test
    fun select_postOverOneMileAway_isDroppedByOneMileFilter() {
        val userLocation = GeoPoint(latitude = 34.0, longitude = -119.0)
        val post = SAMPLE_POSTS[0].copy(
            latitude = userLocation.latitude + 0.015,
            longitude = userLocation.longitude
        )
        val filter = FeedFilterState(distanceFilter = DistanceFilter.ONE_MILE)
        val listed = PostRows.everyRowOf(PostTable.of(listOf(post)))

        val result = filter.select(listed, userLocation)

        assertEquals(0, result.rows.size)
    }
}
