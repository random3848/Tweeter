package edu.csuci.tweeter.ui.feed

import edu.csuci.tweeter.data.PostCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedFilterStateTest {
    @Test
    fun initialState_inactive() {
        val state = FeedFilterState()
        assertFalse(state.isActive)
    }

    @Test
    fun initialState_zeroActiveCount() {
        val state = FeedFilterState()
        assertEquals(0, state.activeCount)
    }

    @Test
    fun withCategory_active() {
        val state = FeedFilterState(categories = setOf(PostCategory.BIRDS))
        assertTrue(state.isActive)
    }

    @Test
    fun withCategory_activeCount() {
        val state = FeedFilterState(categories = setOf(PostCategory.BIRDS))
        assertEquals(1, state.activeCount)
    }

    @Test
    fun withDistance_active() {
        val state = FeedFilterState(distanceFilter = DistanceFilter.ONE_MILE)
        assertTrue(state.isActive)
    }

    @Test
    fun withDistance_activeCount() {
        val state = FeedFilterState(distanceFilter = DistanceFilter.ONE_MILE)
        assertEquals(1, state.activeCount)
    }

    @Test
    fun withBoth_active() {
        val state = FeedFilterState(
            categories = setOf(PostCategory.BIRDS, PostCategory.MAMMALS),
            distanceFilter = DistanceFilter.FIVE_MILES
        )
        assertTrue(state.isActive)
    }

    @Test
    fun withBoth_activeCount() {
        val state = FeedFilterState(
            categories = setOf(PostCategory.BIRDS, PostCategory.MAMMALS),
            distanceFilter = DistanceFilter.FIVE_MILES
        )
        assertEquals(3, state.activeCount)
    }
}
