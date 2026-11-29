package com.finalround.ui.profiles

import com.finalround.domain.GameProfile
import com.finalround.domain.ProfileId
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoringCategory
import com.finalround.domain.CategoryId
import com.finalround.domain.WinRule
import com.finalround.fakes.FakeProfileRepository
import com.finalround.ui.common.UiEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale
import java.text.Collator

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileListViewModelSanityTest {

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val collator = Collator.getInstance(Locale.US).apply { strength = Collator.SECONDARY }

    private fun profile(name: String) = GameProfile(
        id = null,
        name = name,
        categories = listOf(ScoringCategory(CategoryId(0), "Points")),
        roundMode = RoundMode.SINGLE_TALLY,
        roundCount = null,
        winRule = WinRule.HIGHEST_WINS,
    )

    @Test
    fun profilesAreSortedAndDeleteRequiresConfirmation() = runTest {
        val repo = FakeProfileRepository(listOf(profile("zebra"), profile("Apple"), profile("banana")))
        val vm = ProfileListViewModel(repo, collator)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        assertEquals(listOf("Apple", "banana", "zebra"), vm.uiState.value.profiles.map { it.name })

        val target = vm.uiState.value.profiles.first()
        vm.onDeleteRequested(target)
        assertEquals(target, vm.uiState.value.pendingDelete)
        vm.onDeleteCancelled()
        assertNull(vm.uiState.value.pendingDelete)
        assertTrue(repo.deleteCalls.isEmpty())

        vm.onDeleteRequested(target)
        vm.onDeleteConfirmed()
        advanceUntilIdle()
        assertEquals(listOf(target.id), repo.deleteCalls)
        assertEquals(listOf("banana", "zebra"), vm.uiState.value.profiles.map { it.name })
    }

    @Test
    fun failedDeleteEmitsMessage() = runTest {
        val repo = FakeProfileRepository(listOf(profile("Catan")))
        repo.failWrites = true
        val vm = ProfileListViewModel(repo, collator)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        vm.onDeleteRequested(vm.uiState.value.profiles.single())
        vm.onDeleteConfirmed()

        assertEquals(
            UiEvent.ShowMessage(ProfileListViewModel.deleteFailedMessage("Catan")),
            vm.events.first(),
        )
        assertEquals(listOf(ProfileId(1)), repo.deleteCalls)
    }
}
