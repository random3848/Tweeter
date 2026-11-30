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
        assertEquals(0, state.activeCount)
    }

    @Test
    fun withCategory_active() {
        val state = FeedFilterState(categories = setOf(PostCategory.BIRDS))
        assertTrue(state.isActive)
        assertEquals(1, state.activeCount)
    }

    @Test
    fun withDistance_active() {
        val state = FeedFilterState(distanceFilter = DistanceFilter.ONE_MILE)
        assertTrue(state.isActive)
        assertEquals(1, state.activeCount)
    }

    @Test
    fun withBoth_activeCount() {
        val state = FeedFilterState(
            categories = setOf(PostCategory.BIRDS, PostCategory.PLANTS),
            distanceFilter = DistanceFilter.FIVE_MILES
        )
        assertTrue(state.isActive)
        assertEquals(3, state.activeCount)
    }
}
