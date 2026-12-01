package edu.csuci.tweeter.data

import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/**
 * Ends this flow of one document's snapshots with null once Firestore refuses to read the document,
 * as the rules of a post do once it's deleted, since reading it again won't change that. Other
 * failures are thrown on, for a retry to handle.
 */
internal fun <T : Any> Flow<T>.endingWithNullWhenDenied(): Flow<T?> =
    map<T, T?> { snapshot -> snapshot }
        .catch { error ->
            if (error.isReadDenied()) emit(null) else throw error
        }

private fun Throwable.isReadDenied(): Boolean =
    this is FirebaseFirestoreException && code == FirebaseFirestoreException.Code.PERMISSION_DENIED
