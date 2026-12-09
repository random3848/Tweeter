package edu.csuci.tweeter.location

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

// The Earth's mean radius. Treating the Earth as a sphere of it is off by under 0.5%.
private const val EARTH_RADIUS_METERS = 6_371_000.0

/**
 * The distance from this point to [other] along the Earth's surface, in meters, by the haversine
 * formula, which stays accurate for points close together and takes the short way across the
 * antimeridian.
 */
fun GeoPoint.distanceMetersTo(other: GeoPoint): Double =
    distanceMeters(latitude, longitude, other.latitude, other.longitude)

/**
 * The distance in meters between two points given as latitudes and longitudes in degrees, as
 * [distanceMetersTo] finds it. It takes the coordinates themselves so that a pass over every post
 * needn't make a [GeoPoint] for each.
 */
fun distanceMeters(
    latitude: Double,
    longitude: Double,
    otherLatitude: Double,
    otherLongitude: Double
): Double {
    val latitudeRadians = Math.toRadians(latitude)
    val otherLatitudeRadians = Math.toRadians(otherLatitude)
    val halfLatitudeChange = (otherLatitudeRadians - latitudeRadians) / 2
    val halfLongitudeChange = Math.toRadians(otherLongitude - longitude) / 2
    val haversine = sin(halfLatitudeChange) * sin(halfLatitudeChange) +
        cos(latitudeRadians) * cos(otherLatitudeRadians) *
        sin(halfLongitudeChange) * sin(halfLongitudeChange)
    return 2 * EARTH_RADIUS_METERS * asin(sqrt(haversine))
}
