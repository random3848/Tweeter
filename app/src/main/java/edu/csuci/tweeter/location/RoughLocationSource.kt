package edu.csuci.tweeter.location

/** Where the feed gets the user's rough location from. */
fun interface RoughLocationSource {
    /** The user's rough location, or null if it isn't saved and can't be found. */
    suspend fun roughLocation(): GeoPoint?
}

/** A [RoughLocationSource] that asks the device, then reads what it saved. */
class DeviceRoughLocationSource(
    private val lastLocationStore: LastLocationStore,
    private val deviceLocationProvider: DeviceLocationProvider
) : RoughLocationSource {
    override suspend fun roughLocation(): GeoPoint? {
        deviceLocationProvider.saveRoughLocation()
        return lastLocationStore.lastLocation()
    }
}
