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
    fun failedPrivacySave_setsOnlyPrivacySaveFailed() = runTest {
        val viewModel = createViewModel(
            FailingPrivacyRepository(privacyRepository)
        )
        advanceUntilIdle()

        assertEquals(false, viewModel.uiState.value.isPrivate)

        viewModel.setPrivate(true)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.privacySaveFailed)
        assertFalse(state.requestActionFailed)
        assertFalse(state.isChanging)
        assertEquals(false, state.isPrivate)
    }

    @Test
    fun failedAccept_setsOnlyRequestActionFailed() = runTest {
        privacyRepository.privateAccount.value = true
        privacyRepository.requests.value = setOf("requester")

        val viewModel = createViewModel(
            FailingPrivacyRepository(privacyRepository)
        )
        advanceUntilIdle()

        assertEquals(
            listOf("requester"),
            viewModel.uiState.value.requests.map { it.uid }
        )

        viewModel.accept("requester")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.requestActionFailed)
        assertFalse(state.privacySaveFailed)
        assertFalse(state.isChanging)
        assertTrue("requester" in privacyRepository.requests.value)
        assertFalse("requester" in privacyRepository.accepted)
    }

    @Test
    fun logOut_setsIsLoggedInFalseAndClearsRequests() = runTest {
        privacyRepository.privateAccount.value = true
        privacyRepository.requests.value = setOf("requester")

        val viewModel = createViewModel(privacyRepository)
        advanceUntilIdle()

        assertEquals(true, viewModel.uiState.value.isLoggedIn)
        assertEquals(1, viewModel.uiState.value.requests.size)

        accountRepository.logOut()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(false, state.isLoggedIn)
        assertTrue(state.requests.isEmpty())
        assertFalse(state.privacySaveFailed)
        assertFalse(state.requestActionFailed)
    }

    private fun createViewModel(repository: PrivacyRepository): PrivacySettingsViewModel {
        val viewModel = PrivacySettingsViewModel(
            accountRepository = accountRepository,
            privacyRepository = repository,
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
    }
}
