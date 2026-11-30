package edu.csuci.tweeter.ui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import edu.csuci.tweeter.R
import edu.csuci.tweeter.data.PostCategory

/**
 * A modal bottom sheet for filtering posts by category and location distance.
 *
 * @param currentFilters The currently active filters.
 * @param onApply Called when the user applies new filters.
 * @param onDismiss Called when the sheet is dismissed.
 * @param sheetState The state of the bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun FeedFilterBottomSheet(
    currentFilters: FeedFilterState,
    onApply: (Set<PostCategory>, DistanceFilter) -> Unit,
    onDismiss: () -> Unit,
    sheetState: SheetState
) {
    var selectedCategories by remember { mutableStateOf(currentFilters.categories) }
    var selectedDistance by remember { mutableStateOf(currentFilters.distanceFilter) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.filter_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Category Section
            Text(
                text = stringResource(R.string.filter_category_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (category in PostCategory.entries) {
                    val isSelected = category in selectedCategories
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedCategories = if (isSelected) {
                                selectedCategories - category
                            } else {
                                selectedCategories + category
                            }
                        },
                        label = { Text(stringResource(category.labelRes)) }
                    )
                }
            }

            // Location Distance Section
            Text(
                text = stringResource(R.string.filter_location_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (distance in DistanceFilter.entries) {
                    val isSelected = distance == selectedDistance
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedDistance = distance },
                        label = { Text(stringResource(distance.labelRes)) }
                    )
                }
            }

            // Action Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        selectedCategories = emptySet()
                        selectedDistance = DistanceFilter.ANYWHERE
                    }
                ) {
                    Text(stringResource(R.string.filter_clear_all))
                }
                Button(
                    onClick = {
                        onApply(selectedCategories, selectedDistance)
                        onDismiss()
                    }
                ) {
                    Text(stringResource(R.string.filter_apply))
                }
            }
        }
    }
}
