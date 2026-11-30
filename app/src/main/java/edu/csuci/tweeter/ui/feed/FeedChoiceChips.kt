package edu.csuci.tweeter.ui.feed

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import edu.csuci.tweeter.R

/**
 * A chip for each of [choices], the [selected] one checked, along with a filter button chip.
 *
 * @param choices The offered feed choices.
 * @param selected The currently selected feed choice.
 * @param onSelect Shows the posts as the chip pressed picks them.
 * @param filterState The current state of filters.
 * @param onOpenFilter Opens the filter bottom sheet.
 */
@Composable
internal fun FeedChoiceChips(
    choices: List<FeedChoice>,
    selected: FeedChoice,
    onSelect: (FeedChoice) -> Unit,
    filterState: FeedFilterState,
    onOpenFilter: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (choice in choices) {
            FilterChip(
                selected = choice == selected,
                onClick = { onSelect(choice) },
                label = { Text(stringResource(choice.labelRes)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    labelColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
        FilterChip(
            selected = filterState.isActive,
            onClick = onOpenFilter,
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.ic_filter_list),
                    contentDescription = stringResource(R.string.feed_filter),
                    tint = if (filterState.isActive) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            },
            label = {
                Text(
                    if (filterState.isActive) {
                        stringResource(R.string.feed_filter_count, filterState.activeCount)
                    } else {
                        stringResource(R.string.feed_filter)
                    }
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primary,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                labelColor = MaterialTheme.colorScheme.onSurface,
                iconColor = MaterialTheme.colorScheme.onSurface
            )
        )
    }
}
