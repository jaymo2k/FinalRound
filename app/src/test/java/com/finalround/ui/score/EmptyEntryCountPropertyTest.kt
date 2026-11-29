package com.finalround.ui.score

import androidx.lifecycle.SavedStateHandle
import com.finalround.domain.ScoreCalculator
import com.finalround.domain.SessionStatus
import com.finalround.fakes.FakeAppStateRepository
import com.finalround.fakes.FakeSessionRepository
import com.finalround.gameSession
import com.finalround.ui.common.UiEvent
import com.finalround.ui.nav.Destination
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.arbitrary.boolean
import io.kotest.property.checkAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Property 19: Empty entry count is exact.
 *
 * The expected count is computed independently by counting `null` values in `session.scores`.
 * The ViewModel part checks that Who Won shows the empty-entry prompt exactly when that count
 * is > 0, and otherwise finishes the session and navigates to FinalScore.
 *
 * **Validates: Requirements 8.3**
 */
@OptIn(ExperimentalCoroutinesApi::class, io.kotest.common.ExperimentalKotest::class)
class EmptyEntryCountPropertyTest {

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    // Feature: board-game-score-tracker, Property 19: Empty entry count is exact
    @Test
    fun emptyEntryCount_equals_number_of_null_scores() = runTest {
        checkAll(PropTestConfig(iterations = 1000), Arb.gameSession()) { session ->
            val nullCount = session.scores.values.count { it == null }
            ScoreCalculator.calculate(session).emptyEntryCount shouldBe nullCount
        }
    }

    // Feature: board-game-score-tracker, Property 19: Empty entry count is exact
    @Test
    fun onWhoWon_prompts_exactly_when_entries_are_empty() = runTest {
        checkAll(PropTestConfig(iterations = 1000), Arb.gameSession(), Arb.boolean()) { generated, fill ->
            // Most generated grids have some empty entry; filling them half the time makes
            // sure the no-prompt branch is exercised as often as the prompt branch.
            val scores = if (fill) generated.scores.mapValues { it.value ?: 0 } else generated.scores
            val session = generated.copy(status = SessionStatus.IN_PROGRESS, scores = scores)
            val nullCount = session.scores.values.count { it == null }
            val sessions = FakeSessionRepository(listOf(session))
            val appState = FakeAppStateRepository(sessions = sessions)
            val vm = ScoreEntryViewModel(
                SavedStateHandle(mapOf(ScoreEntryViewModel.ARG_SESSION_ID to session.id.value)),
                sessions,
                appState,
            )

            vm.onWhoWon()

            if (nullCount > 0) {
                vm.emptyEntryDialog.value?.emptyEntryCount shouldBe nullCount
                vm.uiState.value.emptyEntryDialog?.emptyEntryCount shouldBe nullCount
                sessions.setStatusCalls.shouldBeEmpty()
            } else {
                vm.emptyEntryDialog.value shouldBe null
                sessions.setStatusCalls shouldContainExactly listOf(
                    FakeSessionRepository.SetStatusCall(session.id, SessionStatus.FINISHED),
                )
                vm.uiEvents.first() shouldBe
                    UiEvent.Navigate(Destination.FinalScore(session.id.value), popCurrent = true)
            }
        }
    }
}
