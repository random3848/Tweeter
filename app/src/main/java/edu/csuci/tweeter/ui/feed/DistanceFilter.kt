package edu.csuci.tweeter.ui.feed

import androidx.annotation.StringRes
import edu.csuci.tweeter.R

/** Location distance filters for the feed. */
enum class DistanceFilter(val maxMiles: Double?, @param:StringRes val labelRes: Int) {
    /** No distance limit. */
    ANYWHERE(null, R.string.filter_location_anywhere),

    /** Within 1 mile. */
    ONE_MILE(1.0, R.string.filter_location_1_mi),

    /** Within 5 miles. */
    FIVE_MILES(5.0, R.string.filter_location_5_mi),

    /** Within 25 miles. */
    TWENTY_FIVE_MILES(25.0, R.string.filter_location_25_mi);

    val maxMeters: Double?
        get() = maxMiles?.let { it * 1609.34 }
}
