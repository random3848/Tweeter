package edu.csuci.tweeter.ui.feed

import androidx.annotation.StringRes
import edu.csuci.tweeter.R

private const val METERS_PER_MILE = 1609.34

/**
 * Location distance filters for the feed.
 *
 * @property maxMeters The maximum distance in meters, infinite for anywhere.
 * @property labelRes The string resource for the filter's label.
 */
enum class DistanceFilter(val maxMeters: Double, @param:StringRes val labelRes: Int) {
    /** No distance limit. */
    ANYWHERE(Double.POSITIVE_INFINITY, R.string.filter_location_anywhere),

    /** Within 1 mile. */
    ONE_MILE(1 * METERS_PER_MILE, R.string.filter_location_1_mi),

    /** Within 5 miles. */
    FIVE_MILES(5 * METERS_PER_MILE, R.string.filter_location_5_mi),

    /** Within 25 miles. */
    TWENTY_FIVE_MILES(25 * METERS_PER_MILE, R.string.filter_location_25_mi)
}
