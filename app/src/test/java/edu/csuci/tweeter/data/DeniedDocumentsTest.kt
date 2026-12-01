package edu.csuci.tweeter.data

import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import java.io.IOException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private const val SNAPSHOT = "snapshot"

class DeniedDocumentsTest {
    @Test
    fun endingWithNullWhenDenied_readDenied_emitsNullAndEnds() = runTest {
        val snapshots = flow {
            emit(SNAPSHOT)
            throw FirebaseFirestoreException("Permission denied", Code.PERMISSION_DENIED)
        }

        assertEquals(listOf(SNAPSHOT, null), snapshots.endingWithNullWhenDenied().toList())
    }

    @Test(expected = FirebaseFirestoreException::class)
    fun endingWithNullWhenDenied_otherFirestoreFailure_throwsIt() = runTest {
        val snapshots = flow<String> {
            throw FirebaseFirestoreException("The service is unavailable", Code.UNAVAILABLE)
        }

        snapshots.endingWithNullWhenDenied().toList()
    }

    @Test(expected = IOException::class)
    fun endingWithNullWhenDenied_otherFailure_throwsIt() = runTest {
        val snapshots = flow<String> { throw IOException("Offline") }

        snapshots.endingWithNullWhenDenied().toList()
    }
}
