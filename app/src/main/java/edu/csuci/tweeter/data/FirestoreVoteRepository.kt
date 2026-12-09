package edu.csuci.tweeter.data

import com.google.firebase.FirebaseException
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Transaction
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * A [VoteRepository] that stores votes in Cloud Firestore, as the documents
 * `users/{uid}/votes/{postId}` that [VoteDocument] describes. A vote and the post's
 * [Post.voteCounts] change together, in one transaction that first reads the post and the saved
 * vote ([VoteRequest.changeFrom], [voteCountsAfter]), so that the vote replaced is the saved one
 * and an animal whose last vote goes is taken out of the counts. The Firestore rules refuse counts
 * that change otherwise than by the user's vote, so the two always agree. Reclassifying a post
 * clears its counts, sets its group and starts its next [Post.voteRound], which leaves the votes
 * of earlier rounds uncounted where they are, since only their voters may delete them.
 *
 * A vote for an animal also saves its group with the post's votes, and the last vote for it takes
 * the group out again.
 *
 * The user's votes come from one listener on their votes, set up again whenever someone else logs
 * in, and again with [retryWithBackoff] when it fails, as for [FirestoreLikeRepository]'s likes.
 * A post's votes come from a listener on the post, which signs a guest in first if nobody is
 * signed in, and ends once the rules refuse to read the post, as they do once it's deleted.
 *
 * @param accountRepository Who is logged in, whose votes these are.
 * @param guestSignIn Signs a guest in if nobody is signed in, before a listener is set up.
 * @param dispatcher Where the listeners deliver snapshots and they are read, off the main thread.
 */
class FirestoreVoteRepository(
    private val accountRepository: AccountRepository,
    private val guestSignIn: GuestSignIn,
    private val firestore: FirebaseFirestore,
    private val dispatcher: CoroutineDispatcher
) : VoteRepository {
    private val posts = firestore.collection(PostDocument.COLLECTION)

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getVotes(): Flow<Map<String, AnimalVote>> =
        accountRepository.loggedInUid.flatMapLatest { uid ->
            if (uid == null) flowOf(emptyMap()) else votesOf(uid)
        }

    override fun getVoteTally(postId: String): Flow<VoteTally?> =
        posts.document(postId).signedInSnapshots(guestSignIn, dispatcher)
            .endingWithNullWhenDenied()
            .retryWithBackoff(TAG, resetsBackoff = { post -> post == null || post.isFromServer })
            .map { post -> post?.toVoteTally() }
            .flowOn(dispatcher)

    override suspend fun vote(request: VoteRequest) {
        val uid = accountRepository.loggedInUid.value ?:
            throw VoteException(IllegalStateException("Nobody is logged in"))
        val vote = votesCollectionOf(uid).document(request.postId)
        val post = posts.document(request.postId)
        commitTransaction { writeVote(vote, post, request) }
    }

    override suspend fun reclassify(postId: String, animal: AnimalSuggestion) {
        try {
            posts.document(postId).update(PostDocument.reclassifiedFields(animal)).await()
        } catch (error: FirebaseException) {
            throw VoteException(error)
        }
    }

    private fun votesOf(uid: String): Flow<Map<String, AnimalVote>> =
        votesCollectionOf(uid).signedInSnapshots(guestSignIn, dispatcher)
            .retryWithBackoff(TAG, resetsBackoff = QuerySnapshot::isFromServer)
            .map(::votesIn)
            .flowOn(dispatcher)

    // The well-formed votes of [snapshot], by post ID; the others are left out.
    private fun votesIn(snapshot: QuerySnapshot): Map<String, AnimalVote> {
        val votes = HashMap<String, AnimalVote>(snapshot.size())
        val fields = arrayOfNulls<Any>(voteFieldPaths.size)
        for (document in snapshot.documents) {
            fields.fillFrom(document)
            VoteDocument.toVote(fields)?.let { vote -> votes[document.id] = vote }
        }
        return votes
    }

    // Overwrites this array with [document]'s fields, in VoteDocument.Field order.
    private fun Array<Any?>.fillFrom(document: DocumentSnapshot) {
        for (index in voteFieldPaths.indices) {
            this[index] = document.get(voteFieldPaths[index])
        }
    }

    // The vote saved in [document], or null if there's none.
    private fun savedVoteIn(document: DocumentSnapshot): AnimalVote? {
        val fields = arrayOfNulls<Any>(voteFieldPaths.size)
        fields.fillFrom(document)
        return VoteDocument.toVote(fields)
    }

    // Saves what [writes] does in one transaction, all or none of it. Firestore runs [writes]
    // again if a document it read changes before the transaction is saved.
    private suspend fun commitTransaction(writes: Transaction.() -> Unit) {
        try {
            firestore.runTransaction { transaction -> transaction.writes() }.await()
        } catch (error: FirebaseException) {
            throw VoteException(error)
        }
    }

    // Reads the post and the user's saved vote on it, then writes the vote [request] asks for, or
    // deletes it, and the counts of the animals it moves between. The VoteExceptions of a post
    // that's gone or was reclassified, or of an animal past the cap, come before any write, and
    // fail the transaction.
    private fun Transaction.writeVote(
        vote: DocumentReference,
        post: DocumentReference,
        request: VoteRequest
    ) {
        val tally = get(post).toVoteTally() ?:
            throw VoteException(IllegalStateException("Post ${request.postId} is gone"))
        val change = request.changeFrom(savedVoteIn(get(vote)), tally.round) ?: return
        val countsAfter = voteCountsAfter(change, tally.voteCounts)
        val newAnimal = change.newAnimal
        if (newAnimal == null) {
            delete(vote)
        } else {
            set(vote, VoteDocument.fieldsOf(AnimalVote(newAnimal, change.round)))
        }
        updateCounts(post, change, countsAfter)
    }

    // Sets the count of each animal [change] moves a vote between to its count in
    // [countsAfter], or deletes it where it has none, with the group of an animal the vote
    // adds, and without the group of one that has no votes left. Field paths name them, since
    // an animal's name can hold a dot, which a dotted path would split at.
    private fun Transaction.updateCounts(
        post: DocumentReference,
        change: VoteChange,
        countsAfter: Map<String, Int>
    ) {
        val animals = listOfNotNull(change.previousAnimal, change.newAnimal)
        val countWrites = animals.map { animal ->
            countPathOf(animal) to (countsAfter[animal] ?: FieldValue.delete())
        }
        val groupWrites = animals.mapNotNull { animal ->
            groupWriteOf(animal, change, countsAfter)
        }
        val fieldsAndValues = countWrites + groupWrites
        val (firstField, firstValue) = fieldsAndValues.first()
        val otherFieldsAndValues = fieldsAndValues.drop(1).flatMap { (field, value) ->
            listOf(field, value)
        }
        update(post, firstField, firstValue, *otherFieldsAndValues.toTypedArray())
    }

    // The write of [animal]'s group, or null to leave it as it is.
    private fun groupWriteOf(
        animal: String,
        change: VoteChange,
        countsAfter: Map<String, Int>
    ): Pair<FieldPath, Any>? = when {
        animal !in countsAfter -> groupPathOf(animal) to FieldValue.delete()

        animal == change.newAnimal && change.iconicTaxonName.isNotEmpty() -> {
            groupPathOf(animal) to change.iconicTaxonName
        }

        else -> null
    }

    private fun groupPathOf(animal: String): FieldPath =
        FieldPath.of(PostDocument.Field.VOTE_GROUPS.key, animal)

    private fun countPathOf(animal: String): FieldPath =
        FieldPath.of(PostDocument.Field.VOTE_COUNTS.key, animal)

    private fun votesCollectionOf(uid: String): CollectionReference =
        firestore.collection(ProfileDocument.COLLECTION).document(uid)
            .collection(VoteDocument.COLLECTION)

    private companion object {
        const val TAG = "FirestoreVoteRepo"

        val voteFieldPaths = fieldPathsOf(VoteDocument.Field.entries)
    }
}
