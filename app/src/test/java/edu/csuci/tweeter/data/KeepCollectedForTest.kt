package edu.csuci.tweeter.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KeepCollectedForTest {
    private val source = CountingSource()

    @Test
    fun keepCollectedFor_startsSharedFlowAtOnce() = runTest {
        val shared = source.flow.sharedWhileCollected(backgroundScope)

        shared.keepCollectedFor(backgroundScope, HOLD_MILLIS)
        runCurrent()

        assertEquals(1, source.starts)
    }

    @Test
    fun keepCollectedFor_collectorDuringHold_getsLatestValueWithoutRestart() = runTest {
        val shared = source.flow.sharedWhileCollected(backgroundScope)
        shared.keepCollectedFor(backgroundScope, HOLD_MILLIS)
        runCurrent()

        val first = shared.first()

        assertEquals(listOf(1, 1), listOf(first, source.starts))
    }

    @Test
    fun keepCollectedFor_afterHold_stopsFlowNothingElseCollects() = runTest {
        val shared = source.flow.sharedWhileCollected(backgroundScope)
        shared.keepCollectedFor(backgroundScope, HOLD_MILLIS)
        runCurrent()

        advanceTimeBy(HOLD_MILLIS + 1)
        runCurrent()

        assertTrue(source.isStopped)
    }

    @Test
    fun keepCollectedFor_beforeHoldEnds_keepsFlowRunning() = runTest {
        val shared = source.flow.sharedWhileCollected(backgroundScope)
        shared.keepCollectedFor(backgroundScope, HOLD_MILLIS)
        runCurrent()

        advanceTimeBy(HOLD_MILLIS - 1)
        runCurrent()

        assertFalse(source.isStopped)
    }

    @Test
    fun keepCollectedFor_afterHold_keepsFlowRunningForOtherCollector() = runTest {
        val shared = source.flow.sharedWhileCollected(backgroundScope)
        shared.keepCollectedFor(backgroundScope, HOLD_MILLIS)
        backgroundScope.launch { shared.collect {} }
        runCurrent()

        advanceTimeBy(HOLD_MILLIS + 1)
        runCurrent()

        assertFalse(source.isStopped)
    }

    // A flow that counts how often it starts, emits that count, and notes when it stops.
    private class CountingSource {
        var starts = 0
            private set

        var isStopped = false
            private set

        val flow: Flow<Int> = flow {
            try {
                emit(++starts)
                awaitCancellation()
            } finally {
                isStopped = true
            }
        }
    }

    private companion object {
        const val HOLD_MILLIS = 5_000L
    }
}
