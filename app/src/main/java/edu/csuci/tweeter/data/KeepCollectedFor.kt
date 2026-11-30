package edu.csuci.tweeter.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Collects this flow in [scope] for [durationMillis], ignoring its values, and returns the job
 * that does.
 *
 * On a flow from [sharedWhileCollected], this starts the flow before the screen that shows it
 * collects it, so its latest value is ready for that screen at once. The hold then ends by
 * itself, and the flow stops if nothing else collects it.
 */
internal fun Flow<*>.keepCollectedFor(scope: CoroutineScope, durationMillis: Long): Job =
    scope.launch {
        withTimeoutOrNull(durationMillis) { collect {} }
    }
