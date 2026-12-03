@file:OptIn(ExperimentalCoroutinesApi::class)

package edu.csuci.tweeter.ui.settings

import androidx.lifecycle.ViewModelStore
import edu.csuci.tweeter.data.FakeAccountRepository
import edu.csuci.tweeter.data.FakePrivacyRepository
import edu.csuci.tweeter.data.FakeProfileRepository
import edu.csuci.tweeter.data.PrivacyRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PrivacySettingsViewModelTest {
    private val accountRepository = FakeAccountRepository(initialUid = "owner")
    private val privacyRepository = FakePrivacyRepository()
    private val profileRepository = FakeProfileRepository()
    private val viewModelStore = ViewModelStore()

    @Before
    fun useTestMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun clearViewModelsAndResetMainDispatcher() {
        viewModelStore.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun setPrivate_saveFails_setsPrivacySaveFailed() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.setPrivate(true)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.privacySaveFailed)
    }

    @Test
    fun setPrivate_saveFails_keepsRequestActionFailedClear() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.setPrivate(true)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.requestActionFailed)
    }

    @Test
    fun accept_fails_setsRequestActionFailed() = runTest {
        privacyRepository.privateAccount.value = true
        privacyRepository.requests.value = setOf("requester")
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.accept("requester")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.requestActionFailed)
    }

    @Test
    fun accept_fails_keepsPrivacySaveFailedClear() = runTest {
        privacyRepository.privateAccount.value = true
        privacyRepository.requests.value = setOf("requester")
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.accept("requester")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.privacySaveFailed)
    }

    @Test
    fun decline_fails_setsRequestActionFailed() = runTest {
        privacyRepository.privateAccount.value = true
        privacyRepository.requests.value = setOf("requester")
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.decline("requester")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.requestActionFailed)
    }

    @Test
    fun decline_fails_keepsPrivacySaveFailedClear() = runTest {
        privacyRepository.privateAccount.value = true
        privacyRepository.requests.value = setOf("requester")
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.decline("requester")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.privacySaveFailed)
    }

    @Test
    fun logOut_setsIsLoggedInFalse() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        accountRepository.logOut()
        advanceUntilIdle()

        assertEquals(false, viewModel.uiState.value.isLoggedIn)
    }

    private fun createViewModel(): PrivacySettingsViewModel {
        val viewModel = PrivacySettingsViewModel(
            accountRepository = accountRepository,
            privacyRepository = FailingPrivacyRepository(privacyRepository),
            profileRepository = profileRepository
        )
        viewModelStore.put("privacy", viewModel)
        return viewModel
    }

    private class FailingPrivacyRepository(delegate: PrivacyRepository) :
        PrivacyRepository by delegate {
        override suspend fun setPrivate(isPrivate: Boolean): Unit =
            throw IllegalStateException("Privacy save rejected")

        override suspend fun acceptRequest(requesterUid: String): Unit =
            throw IllegalStateException("Follow request acceptance rejected")

        override suspend fun declineRequest(requesterUid: String): Unit =
            throw IllegalStateException("Follow request decline rejected")
    }
}
