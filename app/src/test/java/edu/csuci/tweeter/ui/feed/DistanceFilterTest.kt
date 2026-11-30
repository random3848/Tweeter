package edu.csuci.tweeter.ui.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DistanceFilterTest {
    @Test
    fun maxMeters_conversions() {
        assertNull(DistanceFilter.ANYWHERE.maxMeters)
        assertEquals(1609.34, DistanceFilter.ONE_MILE.maxMeters!!, 0.01)
        assertEquals(8046.7, DistanceFilter.FIVE_MILES.maxMeters!!, 0.1)
        assertEquals(40233.6, DistanceFilter.TWENTY_FIVE_MILES.maxMeters!!, 0.1)
    }
}
