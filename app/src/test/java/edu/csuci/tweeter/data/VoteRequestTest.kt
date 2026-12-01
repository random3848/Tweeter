package edu.csuci.tweeter.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val POST_ID = "post"
private const val ROUND = 2
private const val POSSUM = "Possum"
private const val RACCOON = "Raccoon"

class VoteRequestTest {
    @Test
    fun changeFrom_noSavedVote_votesForAnimal() {
        val request = VoteRequest(POST_ID, ROUND, animal = POSSUM)

        val change = request.changeFrom(savedVote = null, postRound = ROUND)

        assertEquals(VoteChange(POST_ID, ROUND, previousAnimal = null, newAnimal = POSSUM), change)
    }

    @Test
    fun changeFrom_savedVoteTheScreenDidNotShowYet_movesSavedVote() {
        val request = VoteRequest(POST_ID, ROUND, animal = POSSUM)

        val change = request.changeFrom(AnimalVote(RACCOON, ROUND), postRound = ROUND)

        val moved = VoteChange(POST_ID, ROUND, previousAnimal = RACCOON, newAnimal = POSSUM)
        assertEquals(moved, change)
    }

    @Test
    fun changeFrom_takingBackSavedVote_takesItBack() {
        val request = VoteRequest(POST_ID, ROUND, animal = null)

        val change = request.changeFrom(AnimalVote(RACCOON, ROUND), postRound = ROUND)

        assertEquals(VoteChange(POST_ID, ROUND, previousAnimal = RACCOON, newAnimal = null), change)
    }

    @Test
    fun changeFrom_savedVoteAlreadyNamesAnimal_isNull() {
        val request = VoteRequest(POST_ID, ROUND, animal = POSSUM)

        assertNull(request.changeFrom(AnimalVote(POSSUM, ROUND), postRound = ROUND))
    }

    @Test
    fun changeFrom_takingBackWithNoSavedVote_isNull() {
        val request = VoteRequest(POST_ID, ROUND, animal = null)

        assertNull(request.changeFrom(savedVote = null, postRound = ROUND))
    }

    @Test
    fun changeFrom_savedVoteOfEarlierRound_votesAsIfNone() {
        val request = VoteRequest(POST_ID, ROUND, animal = POSSUM)

        val change = request.changeFrom(AnimalVote(POSSUM, ROUND - 1), postRound = ROUND)

        assertEquals(VoteChange(POST_ID, ROUND, previousAnimal = null, newAnimal = POSSUM), change)
    }

    @Test(expected = VoteException::class)
    fun changeFrom_postReclassifiedSinceTheScreenShowedIt_throws() {
        val request = VoteRequest(POST_ID, ROUND, animal = POSSUM)

        request.changeFrom(savedVote = null, postRound = ROUND + 1)
    }
}
