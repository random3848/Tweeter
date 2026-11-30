package edu.csuci.tweeter.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.tasks.await

/**
 * Stores account privacy and pending follow requests in Firestore.
 *
 * Requests are stored at users/{ownerUid}/followRequests/{requesterUid}.
 *
 * @param auth Identifies the registered user performing an operation.
 * @param firestore Stores profiles, requests and approved followers.
 */
class FirestorePrivacyRepository(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : PrivacyRepository {
    private val profiles = firestore.collection(ProfileDocument.COLLECTION)

    override fun observePrivate(userUid: String): Flow<Boolean> = callbackFlow {
        val registration = profiles.document(userUid)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }

                if (snapshot != null && !snapshot.metadata.isFromCache &&
                    !snapshot.metadata.hasPendingWrites()
                ) {
                    trySend(snapshot.getBoolean("isPrivate") ?: false)
                }
            }

        awaitClose { registration.remove() }
    }.conflate()

    override fun observeRequested(requesterUid: String, ownerUid: String): Flow<Boolean> =
        callbackFlow {
            val registration = request(ownerUid, requesterUid)
                .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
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

            awaitClose { registration.remove() }
        }.conflate()

    override fun observeRequests(ownerUid: String): Flow<Set<String>> = callbackFlow {
        val registration = profiles.document(ownerUid)
            .collection("followRequests")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }

                if (snapshot != null && !snapshot.metadata.isFromCache &&
                    !snapshot.metadata.hasPendingWrites()
                ) {
                    trySend(snapshot.documents.mapTo(HashSet()) { it.id })
                }
            }

        awaitClose { registration.remove() }
    }.conflate()

    override suspend fun setPrivate(isPrivate: Boolean) {
        val uid = registeredUid()
        val profile = profiles.document(uid)

        firestore.runTransaction { transaction ->
            val snapshot = transaction.get(profile)

            if (snapshot.exists()) {
                transaction.update(profile, "isPrivate", isPrivate)
            } else {
                transaction.set(
                    profile,
                    ProfileDocument.fieldsOf(UserProfile.createDefault(uid)) +
                        ("isPrivate" to isPrivate)
                )
            }
        }.await()

        if (!isPrivate) {
            approvePendingRequestsWhilePublic(uid)
        }
    }

    override suspend fun cancelRequest(ownerUid: String) {
        request(ownerUid, registeredUid()).delete().await()
    }

    override suspend fun acceptRequest(requesterUid: String) {
        approveRequest(
            ownerUid = registeredUid(),
            requesterUid = requesterUid,
            requirePublic = false
        )
    }

    override suspend fun declineRequest(requesterUid: String) {
        request(registeredUid(), requesterUid).delete().await()
    }

    private suspend fun approvePendingRequestsWhilePublic(ownerUid: String) {
        val requests = profiles.document(ownerUid)
            .collection("followRequests")
            .get(Source.SERVER)
            .await()

        for (document in requests.documents) {
            val remainsPublic = approveRequest(
                ownerUid = ownerUid,
                requesterUid = document.id,
                requirePublic = true
            )

            if (!remainsPublic) {
                return
            }
        }
    }

    // Returns false when automatic approval stops because the account is private.
    private suspend fun approveRequest(
        ownerUid: String,
        requesterUid: String,
        requirePublic: Boolean
    ): Boolean {
        require(ownerUid != requesterUid)
        check(registeredUid() == ownerUid) {
            "The logged-in account changed"
        }

        val profile = profiles.document(ownerUid)
        val pending = request(ownerUid, requesterUid)
        val follower = profile.collection("followers").document(requesterUid)

        return firestore.runTransaction { transaction ->
            val profileSnapshot = transaction.get(profile)
            val requestSnapshot = transaction.get(pending)
            val followerSnapshot = transaction.get(follower)

            if (requirePublic &&
                (!profileSnapshot.exists() || profileSnapshot.getBoolean("isPrivate") == true)
            ) {
                return@runTransaction false
            }

            if (requestSnapshot.exists()) {
                // An already accepted follower needs no additional write.
                if (!followerSnapshot.exists()) {
                    transaction.set(
                        follower,
                        mapOf("followerUid" to requesterUid)
                    )
                }

                transaction.delete(pending)
            }

            true
        }.await()
    }

    private fun request(ownerUid: String, requesterUid: String): DocumentReference =
        profiles.document(ownerUid)
            .collection("followRequests")
            .document(requesterUid)

    private fun registeredUid(): String {
        val user = auth.currentUser

        check(user != null && !user.isAnonymous) {
            "Log in to change account privacy"
        }

        return user.uid
    }
}
