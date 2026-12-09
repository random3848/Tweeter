package edu.csuci.tweeter.ui.feed

import edu.csuci.tweeter.data.PostRows
import edu.csuci.tweeter.data.PostTable
import edu.csuci.tweeter.location.GeoPoint
import edu.csuci.tweeter.location.distanceMeters

/**
 * The rows of [listed] this filter keeps, as [PostRows] of the same table, in the same order.
 * Returns [listed] itself, without a pass over its rows, when the filter keeps everything.
 *
 * The distance filter applies only when [userLocation] is known.
 */
internal fun FeedFilterState.select(listed: PostRows, userLocation: GeoPoint?): PostRows {
    if (categories.isEmpty() && !filtersByDistance(userLocation)) return listed
    val table = listed.table
    val source = listed.rows
    val kept = IntArray(source.size)
    var count = 0
    for (row in source) {
        if (matches(table, row, userLocation)) {
            kept[count++] = row
        }
    }
    return if (count == source.size) listed else PostRows(table, kept.copyOf(count))
}

/** Whether [row] of [table] passes this filter, as [select] decides it. */
internal fun FeedFilterState.matches(table: PostTable, row: Int, userLocation: GeoPoint?): Boolean {
    if (categories.isNotEmpty() && table.category(row) !in categories) return false
    val here = userLocation
    if (here == null || distanceFilter == DistanceFilter.ANYWHERE) return true
    return distanceMeters(
        table.latitude(row),
        table.longitude(row),
        here.latitude,
        here.longitude
    ) <= distanceFilter.maxMeters
}

private fun FeedFilterState.filtersByDistance(userLocation: GeoPoint?): Boolean =
    userLocation != null && distanceFilter != DistanceFilter.ANYWHERE
