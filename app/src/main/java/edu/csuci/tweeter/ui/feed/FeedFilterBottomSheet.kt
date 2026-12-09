package edu.csuci.tweeter.ui.feed

import androidx.annotation.StringRes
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
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import edu.csuci.tweeter.R
import edu.csuci.tweeter.data.PostCategory

// Keeps the picks across rotation as the categories' names.
private val CategoriesSaver = listSaver<Set<PostCategory>, String>(
    save = { categories -> categories.map(PostCategory::name) },
    restore = { names -> names.map(PostCategory::valueOf).toSet() }
)

/**
 * A modal bottom sheet for filtering posts by category and location distance.
 *
 * @param currentFilters The currently active filters, which the picks start as.
 * @param canFilterByDistance Whether the user's location is known: if not, only "anywhere" can
 *     be picked, and the sheet says why.
 * @param isReadingLocation Whether the location is still being read, in which case the
 *     sheet doesn't say that location is off.
 * @param onApply Called when the user applies their picks. The caller closes the sheet.
 * @param onDismiss Called when the sheet is dismissed without applying.
 * @param sheetState The state of the bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeedFilterBottomSheet(
    currentFilters: FeedFilterState,
    canFilterByDistance: Boolean,
    isReadingLocation: Boolean,
    onApply: (Set<PostCategory>, DistanceFilter) -> Unit,
    onDismiss: () -> Unit,
    sheetState: SheetState
) {
    var selectedCategories by rememberSaveable(stateSaver = CategoriesSaver) {
        mutableStateOf(currentFilters.categories)
    }
    var selectedDistance by rememberSaveable { mutableStateOf(currentFilters.distanceFilter) }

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
                style = MaterialTheme.typography.titleLarge
            )
            CategoryChips(
                selected = selectedCategories,
                onToggle = { category ->
                    selectedCategories = if (category in selectedCategories) {
                        selectedCategories - category
                    } else {
                        selectedCategories + category
                    }
                }
            )
            DistanceChips(
                selected = selectedDistance,
                isLocationKnown = canFilterByDistance,
                isReadingLocation = isReadingLocation,
                onSelect = { selectedDistance = it }
            )
            FilterButtons(
                onClearAll = {
                    selectedCategories = emptySet()
                    selectedDistance = DistanceFilter.ANYWHERE
                },
                onApply = { onApply(selectedCategories, selectedDistance) }
            )
        }
    }
}

@Composable
private fun SectionTitle(@StringRes title: Int) {
    Text(text = stringResource(title), style = MaterialTheme.typography.titleMedium)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryChips(selected: Set<PostCategory>, onToggle: (PostCategory) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionTitle(R.string.filter_category_title)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (category in PostCategory.entries) {
                FilterChip(
                    selected = category in selected,
                    onClick = { onToggle(category) },
                    label = { Text(stringResource(category.labelRes)) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DistanceChips(
    selected: DistanceFilter,
    isLocationKnown: Boolean,
    isReadingLocation: Boolean,
    onSelect: (DistanceFilter) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionTitle(R.string.filter_location_title)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (distance in DistanceFilter.entries) {
                FilterChip(
                    selected = distance == selected,
                    onClick = { onSelect(distance) },
                    enabled = isLocationKnown || distance == DistanceFilter.ANYWHERE,
                    label = { Text(stringResource(distance.labelRes)) }
                )
            }
        }
        if (!isLocationKnown && !isReadingLocation) {
            Text(
                text = stringResource(R.string.filter_location_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FilterButtons(onClearAll: () -> Unit, onApply: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(onClick = onClearAll) {
            Text(stringResource(R.string.filter_clear_all))
        }
        Button(onClick = onApply) {
            Text(stringResource(R.string.filter_apply))
        }
    }
}
