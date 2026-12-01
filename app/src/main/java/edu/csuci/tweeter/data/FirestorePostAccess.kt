package edu.csuci.tweeter.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.tasks.await

/**
 * Finds the authors whose posts the current viewer may read.
 *
 * Public accounts are readable by everyone browsing the app.
 * Private accounts require ownership or an accepted follower document.
 * Pending follow requests never grant access.
 *
 * @param guestSignIn Establishes a Firebase browsing session when needed.
 * @param auth Identifies the current viewer.
 * @param firestore Stores profiles and accepted followers.
 */
class FirestorePostAccess(
    private val guestSignIn: GuestSignIn,
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) {
    private val profiles = firestore.collection(ProfileDocument.COLLECTION)

    /** Readable authors, updated when the session, privacy or followers change. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAuthors(): Flow<Set<String>> = flow {
        guestSignIn.signInIfSignedOut()

        emitAll(
            sessions().flatMapLatest { session ->
                if (session.uid == null) {
                    flowOf(emptySet())
                } else {
                    profiles.serverSnapshots()
                        .map { it.privacyByUid() }
                        .distinctUntilChanged()
                        .flatMapLatest { privacy ->
                            authorsFor(privacy, session)
                        }
                        .onStart { emit(emptySet()) }
                }
            }
        )
    }

    /** Reads the current permitted authors directly from the server for background checks. */
    suspend fun readAuthors(): Set<String> {
        guestSignIn.signInIfSignedOut()

        val session = currentSession()
        val privacy = profiles.get(Source.SERVER).await().privacyByUid()
        val authors = baseAuthors(privacy, session).toMutableSet()

        if (session.registered) {
            val viewerUid = checkNotNull(session.uid)

            for ((ownerUid, isPrivate) in privacy) {
                if (isPrivate && ownerUid != viewerUid) {
                    val accepted = follower(ownerUid, viewerUid)
                        .get(Source.SERVER)
                        .await()

                    if (accepted.exists()) {
                        authors.add(ownerUid)
                    }
                }
            }
        }

        if (session != currentSession()) {
            throw PostLookupException(
                IllegalStateException("Account changed during the lookup")
            )
        }

        return authors
    }

    private fun authorsFor(privacy: Map<String, Boolean>, session: Session): Flow<Set<String>> {
        val base = baseAuthors(privacy, session)

        if (!session.registered) {
            return flowOf(base)
        }

        val viewerUid = checkNotNull(session.uid)
        val privateOwners = privacy
            .filter { (uid, isPrivate) -> isPrivate && uid != viewerUid }
            .keys

        if (privateOwners.isEmpty()) {
            return flowOf(base)
        }

        val checks: List<Flow<String?>> = privateOwners.map { ownerUid ->
            follower(ownerUid, viewerUid).serverExists()
                .catch { error ->
                    emit(null)
                    throw error
                }
                .retryWithBackoff(TAG, resetsBackoff = { it != null })
                .map { accepted ->
                    ownerUid.takeIf { accepted == true }
                }
                .onStart { emit(null) }
        }

        return combine(checks) { accepted: Array<String?> ->
            base + accepted.filterNotNull()
        }.distinctUntilChanged()
    }

    private fun baseAuthors(privacy: Map<String, Boolean>, session: Session): Set<String> =
        buildSet {
            for ((uid, isPrivate) in privacy) {
                if (!isPrivate) {
                    add(uid)
                }
            }

            if (session.registered) {
                session.uid?.let { add(it) }
            }
        }

    private fun QuerySnapshot.privacyByUid(): Map<String, Boolean> =
        documents.associate { document ->
            document.id to (document.getBoolean("isPrivate") ?: false)
        }

    private fun follower(ownerUid: String, viewerUid: String): DocumentReference =
        profiles.document(ownerUid)
            .collection("followers")
            .document(viewerUid)

    private fun sessions(): Flow<Session> = callbackFlow {
        val listener = FirebaseAuth.IdTokenListener {
            trySend(currentSession())
        }

        auth.addIdTokenListener(listener)

        awaitClose {
            auth.removeIdTokenListener(listener)
        }
    }.distinctUntilChanged()

    private fun currentSession(): Session {
        val user = auth.currentUser
        return Session(
            uid = user?.uid,
            registered = user != null && !user.isAnonymous
        )
    }

    private data class Session(val uid: String?, val registered: Boolean)

    private companion object {
        const val TAG = "FirestorePostAccess"
    }
}

/** Emits server-confirmed query snapshots instead of trusting cached permission data. */
internal fun Query.serverSnapshots(): Flow<QuerySnapshot> = callbackFlow {
    val registration = addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        if (error != null) {
            close(error)
            return@addSnapshotListener
        }

        if (snapshot != null && !snapshot.metadata.isFromCache &&
            !snapshot.metadata.hasPendingWrites()
        ) {
            trySend(snapshot)
        }
    }

    awaitClose {
        registration.remove()
    }
}.conflate()

// Null is reserved for a failed permission read in the retrying flow above.
private fun DocumentReference.serverExists(): Flow<Boolean?> = callbackFlow {
    val registration = addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        if (error != null) {
            close(error)
            return@addSnapshotListener
        }

        if (snapshot != null && !snapshot.metadata.isFromCache &&
            !snapshot.metadata.hasPendingWrites()
        ) {
            trySend(snapshot.exists())
        }
    }

    awaitClose {
        registration.remove()
    }
}.conflate()
