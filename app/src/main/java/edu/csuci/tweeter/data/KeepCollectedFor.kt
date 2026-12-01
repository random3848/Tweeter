package edu.csuci.tweeter.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Collects this shared flow in [scope] for [durationMillis], ignoring its values, and returns the
 * job that does. It can't fail: collectors of a shared flow never see a failure of the flow it
 * shares, which goes to the scope sharing it instead.
 *
 * On a flow from [sharedWhileCollected], this starts the flow before the screen that shows it
 * collects it, so its latest value is ready for that screen at once. The hold then ends by
 * itself, and the flow stops if nothing else collects it.
 */
internal fun SharedFlow<*>.keepCollectedFor(scope: CoroutineScope, durationMillis: Long): Job =
    scope.launch {
        withTimeoutOrNull(durationMillis) { collect {} }
    }
