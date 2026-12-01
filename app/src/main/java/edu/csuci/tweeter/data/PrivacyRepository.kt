package edu.csuci.tweeter.data

import kotlinx.coroutines.flow.Flow

/** Account privacy settings and pending follow requests. */
interface PrivacyRepository {
    /** Whether this account is private. Missing settings mean public. */
    fun observePrivate(userUid: String): Flow<Boolean>

    /** Whether the requester has an unanswered request to follow this account. */
    fun observeRequested(requesterUid: String, ownerUid: String): Flow<Boolean>

    /** The IDs of users requesting to follow the account owner. */
    fun observeRequests(ownerUid: String): Flow<Set<String>>

    /** Changes the logged-in user's account privacy. */
    suspend fun setPrivate(isPrivate: Boolean)

    /** Cancels the logged-in user's request to follow another account. */
    suspend fun cancelRequest(ownerUid: String)

    /** Accepts a request and creates the follower relationship atomically. */
    suspend fun acceptRequest(requesterUid: String)

    /** Declines a request without creating a follower relationship. */
    suspend fun declineRequest(requesterUid: String)
}
