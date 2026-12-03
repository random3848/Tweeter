package edu.csuci.tweeter.ui.feed

import edu.csuci.tweeter.data.PostCategory

/**
 * State of the feed's category and distance filters.
 *
 * @property categories Selected categories; empty means all categories.
 * @property distanceFilter Maximum distance from the user.
 */
data class FeedFilterState(
    val categories: Set<PostCategory> = emptySet(),
    val distanceFilter: DistanceFilter = DistanceFilter.ANYWHERE
) {
    /** Whether any filter is active. */
    val isActive: Boolean
        get() = categories.isNotEmpty() || distanceFilter != DistanceFilter.ANYWHERE

    /** How many filter criteria are active. */
    val activeCount: Int
        get() = categories.size + (if (distanceFilter != DistanceFilter.ANYWHERE) 1 else 0)
}
