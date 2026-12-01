package com.finalround.ui.profiles

import androidx.lifecycle.SavedStateHandle
import com.finalround.fakes.FakeProfileRepository
import com.finalround.domain.ProfileValidator
import com.finalround.profileDraft
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.checkAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Property 2: Invalid profiles are never persisted.
 *
 * For any draft, Save reaches the repository exactly when the validator accepts the draft. When it
 * rejects it, the UI state exposes the validator's full result.
 *
 * **Validates: Requirements 1.9, 1.10**
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileFormViewModelPropertyTest {

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    // Feature: board-game-score-tracker, Property 2: Invalid profiles are never persisted
    @OptIn(io.kotest.common.ExperimentalKotest::class)
    @Test
    fun save_is_called_exactly_when_the_draft_is_valid() = runTest {
        checkAll(PropTestConfig(iterations = 1000), Arb.profileDraft()) { draft ->
            val repo = FakeProfileRepository()
            val vm = ProfileFormViewModel(
                SavedStateHandle(ProfileFormViewModel.initialState(draft = draft)),
                repo,
            )
            val expected = ProfileValidator.validate(draft)

            vm.onSave()

            val state = vm.uiState.value
            state.errors shouldBe expected
            if (expected.isValid) {
                repo.saveCalls shouldHaveSize 1
                state.errorCount shouldBe 0
            } else {
                repo.saveCalls.shouldBeEmpty()
                repo.profiles.size shouldBe 0
                state.errorCount shouldBe expected.errorCount()
                state.isSaving shouldBe false
            }
        }
    }
}
