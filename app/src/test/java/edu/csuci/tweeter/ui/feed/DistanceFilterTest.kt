package edu.csuci.tweeter.ui.feed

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
}
