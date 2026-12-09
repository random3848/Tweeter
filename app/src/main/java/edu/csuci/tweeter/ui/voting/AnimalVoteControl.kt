package edu.csuci.tweeter.ui.voting

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.csuci.tweeter.R
import edu.csuci.tweeter.data.Animal
import edu.csuci.tweeter.data.AnimalSuggestion
import edu.csuci.tweeter.data.PostBallot
import edu.csuci.tweeter.ui.theme.LocalVoteColors

/**
 * A post's animal name control, `[ name | ↑ | ↓ ]`: the animal the post shows, green while every
 * vote agrees with it and yellow otherwise, then the user's vote controls.
 *
 * The name opens the animal's page while every vote agrees with the animal the poster named, and
 * the post's voting page otherwise. For other users, ↑ votes for the animal the post shows, and ↓
 * opens the dialog that votes for another; the arrow of the user's vote is highlighted, and
 * tapping it again takes the vote back. The poster has only ↓, which reclassifies the post as the
 * animal they pick, or names it if they didn't know it, and guests' arrows open Log in.
 *
 * A post that shows no animal, since its poster didn't know what it is and no animal has a
 * majority yet, asks "What animal is this?" in yellow instead of a name. With nothing to agree
 * with, it has no ↑, and other users' ↓ always opens the dialog that suggests an animal, even once
 * they suggested one; the voting page takes a suggestion back. Once the votes pick one, the post
 * shows it like a named post, but its name still opens the voting page, since the animal's page
 * lists only posts whose poster named that animal.
 *
 * @param postId The post's ID.
 * @param posterAnimal The animal the poster named ([edu.csuci.tweeter.data.Post.animalType]).
 * @param shownAnimal The animal the post shows ([edu.csuci.tweeter.data.shownAnimalOf]), blank for
 *     none.
 * @param agreement The share of the votes that name [shownAnimal].
 * @param round The post's current voting round, which a new vote is cast in.
 * @param voter Who the user is to the post.
 * @param userVote The animal the user's vote of [round] names, or null if they have none in it.
 * @param actions What the control's parts do.
 * @param onLogIn Opens Log in, for a guest who tries to vote.
 * @param modifier Applied to the control.
 */
@Composable
internal fun AnimalVoteControl(
    postId: String,
    posterAnimal: String,
    shownAnimal: String,
    agreement: Double,
    round: Int,
    voter: Voter,
    userVote: String?,
    actions: VoteActions,
    onLogIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val identification = Identification.of(shownAnimal, agreement)
    val opensAnimalPage = identification.opensAnimalPage(shownAnimal, posterAnimal)
    val ballot = PostBallot(postId, round, userVote)
    // A post that shows no animal asks what it is, and has nothing to agree with, so guests and
    // other users get only ↓, which always suggests one: a suggestion isn't a disagreement that
    // tapping again takes back.
    val nameText: String
    val guestArrows: @Composable () -> Unit
    val userArrows: @Composable () -> Unit
    when (identification) {
        Identification.UNKNOWN -> {
            nameText = stringResource(R.string.animal_vote_unknown)
            guestArrows = { SuggestArrow(onClick = onLogIn) }
            userArrows = { UserSuggestArrow(ballot, actions.onVoteFor) }
        }

        Identification.AGREED, Identification.DISPUTED -> {
            nameText = shownAnimal
            guestArrows = {
                VoteArrows(
                    isAgreeing = false,
                    isDisagreeing = false,
                    onAgree = onLogIn,
                    onDisagree = onLogIn
                )
            }
            userArrows = {
                UserVoteArrows(ballot, shownAnimal, actions.onToggleVote, actions.onVoteFor)
            }
        }
    }
    Row(
        modifier = modifier
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimalName(
            text = nameText,
            isAgreed = identification == Identification.AGREED,
            opensAnimalPage = opensAnimalPage,
            onClick = {
                if (opensAnimalPage) {
                    actions.onOpenAnimal(shownAnimal)
                } else {
                    actions.onOpenVoting(postId)
                }
            },
            // Gives way to the arrows, so a long name is cut short instead of them.
            modifier = Modifier.weight(1f, fill = false)
        )
        VerticalDivider(
            modifier = Modifier.height(24.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )
        val arrows = voter.pick<@Composable () -> Unit>(
            forGuest = guestArrows,
            forPoster = { ReclassifyArrow(postId, posterAnimal, actions.onReclassify) },
            forUser = userArrows
        )
        arrows()
    }
}

// The name of the animal a post shows, or the question that asks what it is while it shows none,
// green while every vote agrees and yellow otherwise. [opensAnimalPage] says whether pressing it
// opens the animal's page or the post's voting page.
@Composable
private fun AnimalName(
    text: String,
    isAgreed: Boolean,
    opensAnimalPage: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val openLabel = if (opensAnimalPage) {
        R.string.animal_vote_open_posts
    } else {
        R.string.animal_vote_open_votes
    }
    val voteColors = LocalVoteColors.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = if (isAgreed) voteColors.agreed else voteColors.disputed,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(CircleShape)
            .clickable(
                onClickLabel = stringResource(openLabel),
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 12.dp)
    )
}

// A logged-in user's arrows on someone else's post that shows an animal, and the dialog ↓ opens to
// vote for another one.
@Composable
private fun UserVoteArrows(
    ballot: PostBallot,
    shownAnimal: String,
    onToggleVote: (ballot: PostBallot, animal: String) -> Unit,
    onVoteFor: (ballot: PostBallot, animal: AnimalSuggestion) -> Unit
) {
    var isPickingAnimal by rememberSaveable(ballot.postId) { mutableStateOf(false) }
    val userVote = ballot.userVote
    val otherAnimalVotedFor = userVote?.takeIf { animal -> animal != shownAnimal }
    VoteArrows(
        isAgreeing = userVote == shownAnimal,
        isDisagreeing = otherAnimalVotedFor != null,
        onAgree = { onToggleVote(ballot, shownAnimal) },
        onDisagree = {
            if (otherAnimalVotedFor != null) {
                // Toggling the animal the vote names takes the vote back.
                onToggleVote(ballot, otherAnimalVotedFor)
            } else {
                isPickingAnimal = true
            }
        }
    )
    if (isPickingAnimal) {
        VoteForAnimalDialog(ballot, onVoteFor, onClose = { isPickingAnimal = false })
    }
}

// A logged-in user's ↓ on someone else's post that shows no animal, which opens the dialog that
// suggests one, whether or not they suggested one already. The voting page's arrows take a
// suggestion back.
@Composable
private fun UserSuggestArrow(
    ballot: PostBallot,
    onVoteFor: (ballot: PostBallot, animal: AnimalSuggestion) -> Unit
) {
    var isPickingAnimal by rememberSaveable(ballot.postId) { mutableStateOf(false) }
    SuggestArrow(onClick = { isPickingAnimal = true })
    if (isPickingAnimal) {
        VoteForAnimalDialog(ballot, onVoteFor, onClose = { isPickingAnimal = false })
    }
}

// The dialog that votes for the animal the user picks instead of the [ballot]'s vote, which it
// keeps if it names that animal already ([PostVoter.voteFor]).
@Composable
private fun VoteForAnimalDialog(
    ballot: PostBallot,
    onVoteFor: (ballot: PostBallot, animal: AnimalSuggestion) -> Unit,
    onClose: () -> Unit
) {
    AnimalVoteDialog(
        posterNote = null,
        onPick = { suggestion ->
            onClose()
            onVoteFor(ballot, suggestion)
        },
        onDismiss = onClose
    )
}

// The poster's ↓ on their own post, and the dialog it opens to reclassify the post, or to name
// its animal if they didn't know it, which clears the animals others suggested instead.
@Composable
private fun ReclassifyArrow(
    postId: String,
    posterAnimal: String,
    onReclassify: (postId: String, animal: AnimalSuggestion) -> Unit
) {
    var isPickingAnimal by rememberSaveable(postId) { mutableStateOf(false) }
    val isNaming = posterAnimal.isBlank()
    VoteArrow(
        icon = R.drawable.ic_arrow_downward,
        description = if (isNaming) R.string.animal_vote_name else R.string.animal_vote_reclassify,
        isChecked = false,
        onClick = { isPickingAnimal = true }
    )
    if (isPickingAnimal) {
        AnimalVoteDialog(
            posterNote = if (isNaming) {
                R.string.animal_vote_dialog_name_note
            } else {
                R.string.animal_vote_dialog_reclassify_note
            },
            onPick = { suggestion ->
                isPickingAnimal = false
                // Picking the animal the post already names changes nothing.
                if (suggestion.name != posterAnimal) {
                    onReclassify(postId, suggestion)
                }
            },
            onDismiss = { isPickingAnimal = false }
        )
    }
}

// ↑ and ↓ on a post that shows an animal, each highlighted while the user's vote is what it
// stands for.
@Composable
private fun VoteArrows(
    isAgreeing: Boolean,
    isDisagreeing: Boolean,
    onAgree: () -> Unit,
    onDisagree: () -> Unit
) {
    VoteArrow(
        icon = R.drawable.ic_arrow_upward,
        description = R.string.animal_vote_agree,
        isChecked = isAgreeing,
        onClick = onAgree
    )
    VoteArrow(
        icon = R.drawable.ic_arrow_downward,
        description = R.string.animal_vote_disagree,
        isChecked = isDisagreeing,
        onClick = onDisagree
    )
}

// ↓ on a post that shows no animal, which suggests one.
@Composable
private fun SuggestArrow(onClick: () -> Unit) {
    VoteArrow(
        icon = R.drawable.ic_arrow_downward,
        description = R.string.animal_vote_suggest,
        isChecked = false,
        onClick = onClick
    )
}

@Composable
private fun VoteArrow(
    @DrawableRes icon: Int,
    @StringRes description: Int,
    isChecked: Boolean,
    onClick: () -> Unit
) {
    IconToggleButton(checked = isChecked, onCheckedChange = { onClick() }) {
        Icon(
            painter = painterResource(icon),
            contentDescription = stringResource(description),
            tint = if (isChecked) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            }
        )
    }
}
