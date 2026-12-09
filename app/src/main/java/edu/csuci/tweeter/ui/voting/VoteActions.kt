package edu.csuci.tweeter.ui.voting

import edu.csuci.tweeter.data.AnimalSuggestion
import edu.csuci.tweeter.data.PostBallot

/**
 * What the parts of a post's [AnimalVoteControl] do. Each callback takes the post's ID or values
 * rather than capturing a table, so it stays the same as new tables arrive.
 *
 * @property onToggleVote Votes for the given animal instead of the given ballot's vote, or takes
 *     the vote back if it already names that animal, as tapping an arrow does. Only logged-in
 *     users get to vote.
 * @property onVoteFor Votes for the given animal instead of the given ballot's vote, keeping a
 *     vote that already names it, as picking an animal in a dialog does ([PostVoter.voteFor]).
 * @property onReclassify Has the user's own post with the given ID name the given animal instead,
 *     with its group.
 * @property onOpenAnimal Opens the page of the animal with the given name.
 * @property onOpenVoting Opens the voting page of the post with the given ID.
 */
internal data class VoteActions(
    val onToggleVote: (ballot: PostBallot, animal: String) -> Unit,
    val onVoteFor: (ballot: PostBallot, animal: AnimalSuggestion) -> Unit,
    val onReclassify: (postId: String, animal: AnimalSuggestion) -> Unit,
    val onOpenAnimal: (String) -> Unit,
    val onOpenVoting: (String) -> Unit
)
