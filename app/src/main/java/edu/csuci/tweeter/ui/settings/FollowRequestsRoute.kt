package edu.csuci.tweeter.ui.settings

import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import edu.csuci.tweeter.ui.navigation.opaqueComposable
import kotlinx.serialization.Serializable

/** The incoming follow requests destination opened from Settings. */
@Serializable
object FollowRequestsRoute

/**
 * Registers incoming requests, sharing Settings' privacy ViewModel.
 *
 * @param onBack Returns to Settings.
 * @param settingsEntry Supplies the Settings entry that owns the shared ViewModel.
 */
fun NavGraphBuilder.addFollowRequestsScreen(
    onBack: () -> Unit,
    settingsEntry: () -> NavBackStackEntry
) {
    opaqueComposable<FollowRequestsRoute> { backStackEntry ->
        val owner = remember(backStackEntry) { settingsEntry() }
        val privacyViewModel: PrivacySettingsViewModel = viewModel(
            viewModelStoreOwner = owner,
            factory = PrivacySettingsViewModel.factory
        )

        FollowRequestsScreen(
            onBack = onBack,
            privacyViewModel = privacyViewModel
        )
    }
}
