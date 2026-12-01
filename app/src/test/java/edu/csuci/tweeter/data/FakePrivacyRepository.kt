package edu.csuci.tweeter.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Privacy settings and requests controlled by unit tests. */
class FakePrivacyRepository : PrivacyRepository {
    val privateAccount = MutableStateFlow(false)
    val requested = MutableStateFlow(false)
    val requests = MutableStateFlow<Set<String>>(emptySet())
    val accepted = mutableSetOf<String>()

    override fun observePrivate(userUid: String): Flow<Boolean> = privateAccount

    override fun observeRequested(requesterUid: String, ownerUid: String): Flow<Boolean> = requested

    override fun observeRequests(ownerUid: String): Flow<Set<String>> = requests

    override suspend fun setPrivate(isPrivate: Boolean) {
        privateAccount.value = isPrivate
    }

    override suspend fun cancelRequest(ownerUid: String) {
        requested.value = false
    }

    override suspend fun acceptRequest(requesterUid: String) {
        accepted += requesterUid
        requests.value -= requesterUid
    }

    override suspend fun declineRequest(requesterUid: String) {
        requests.value -= requesterUid
    }
}
