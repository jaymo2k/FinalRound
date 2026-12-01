package com.finalround.ui.finalscore

import androidx.lifecycle.SavedStateHandle
import com.finalround.domain.CategoryId
import com.finalround.domain.GameSession
import com.finalround.domain.Player
import com.finalround.domain.PlayerId
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoreKey
import com.finalround.domain.ScoringCategory
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import com.finalround.domain.WinRule
import com.finalround.fakes.FakeAppStateRepository
import com.finalround.fakes.FakeSessionRepository
import com.finalround.ui.common.UiEvent
import com.finalround.ui.nav.Destination
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant

/** Final_Score_Screen behavior: "Edit scores" (Req 8.9) and the missing-session path. */
@OptIn(ExperimentalCoroutinesApi::class)
class FinalScoreViewModelTest {

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val sessionId = SessionId(7)

    private fun finishedSession(): GameSession {
        val players = listOf(Player(PlayerId(1), "Ada"), Player(PlayerId(2), "Bo"))
        val category = ScoringCategory(CategoryId(10), "Points")
        return GameSession(
            id = sessionId,
            sourceProfileId = null,
            gameName = "Azul",
            categories = listOf(category),
            roundMode = RoundMode.SINGLE_TALLY,
            roundCount = null,
            winRule = WinRule.HIGHEST_WINS,
            players = players,
            scores = mapOf(
                ScoreKey(players[0].id, category.id, 1) to 12,
                ScoreKey(players[1].id, category.id, 1) to 9,
            ),
            status = SessionStatus.FINISHED,
            createdAt = Instant.parse("2026-01-01T12:00:00Z"),
        )
    }

    private fun vm(sessions: FakeSessionRepository, appState: FakeAppStateRepository, id: SessionId = sessionId) =
        FinalScoreViewModel(
            SavedStateHandle(mapOf(FinalScoreViewModel.SESSION_ID_KEY to id.value)),
            sessions,
            appState,
        )

    @Test
    fun editScoresSetsInProgressAndLastOpenThenNavigatesPoppingFinalScore() = runTest {
        val sessions = FakeSessionRepository(listOf(finishedSession()))
        val appState = FakeAppStateRepository()
        val vm = vm(sessions, appState)
        vm.uiState.value.shouldBeInstanceOf<FinalScoreUiState.Loaded>()

        vm.onEditScores()

        sessions.setStatusCalls shouldContainExactly
            listOf(FakeSessionRepository.SetStatusCall(sessionId, SessionStatus.IN_PROGRESS))
        sessions.sessions.getValue(sessionId).status shouldBe SessionStatus.IN_PROGRESS
        appState.setCalls shouldContainExactly listOf(sessionId)
        vm.events.first() shouldBe
            UiEvent.Navigate(Destination.ScoreEntry(sessionId.value), popCurrent = true)
        vm.uiState.value.shouldBeInstanceOf<FinalScoreUiState.Loaded>().isEditing shouldBe false
    }

    @Test
    fun missingSessionEmitsNotFoundMessageThenNavigatesToSessionList() = runTest {
        val sessions = FakeSessionRepository()
        val appState = FakeAppStateRepository()
        val vm = vm(sessions, appState, id = SessionId(404))

        vm.uiState.value shouldBe FinalScoreUiState.Missing
        vm.events.take(2).toList() shouldContainExactly listOf(
            UiEvent.ShowMessage(FinalScoreViewModel.SESSION_MISSING_MESSAGE),
            UiEvent.Navigate(Destination.SessionList, popCurrent = true),
        )

        // Edit scores is ignored when there is nothing to edit.
        vm.onEditScores()
        sessions.setStatusCalls.shouldBeEmpty()
        appState.setCalls.shouldBeEmpty()
    }

    @Test
    fun sessionDeletedWhileShownEmitsNotFoundEvent() = runTest {
        val sessions = FakeSessionRepository(listOf(finishedSession()))
        val vm = vm(sessions, FakeAppStateRepository())
        vm.uiState.value.shouldBeInstanceOf<FinalScoreUiState.Loaded>()

        sessions.delete(sessionId)

        vm.uiState.value shouldBe FinalScoreUiState.Missing
        vm.events.take(2).toList() shouldContainExactly listOf(
            UiEvent.ShowMessage(FinalScoreViewModel.SESSION_MISSING_MESSAGE),
            UiEvent.Navigate(Destination.SessionList, popCurrent = true),
        )
    }

    @Test
    fun writeFailureEmitsSaveFailedAndRetryCompletesEdit() = runTest {
        val sessions = FakeSessionRepository(listOf(finishedSession())).apply { failWrites = true }
        val appState = FakeAppStateRepository()
        val vm = vm(sessions, appState)

        vm.onEditScores()

        val failed = vm.events.first().shouldBeInstanceOf<UiEvent.SaveFailed>()
        sessions.sessions.getValue(sessionId).status shouldBe SessionStatus.FINISHED
        appState.setCalls.shouldBeEmpty()
        vm.uiState.value.shouldBeInstanceOf<FinalScoreUiState.Loaded>().isEditing shouldBe false

        sessions.failWrites = false
        failed.retry()

        sessions.setStatusCalls.size shouldBe 2
        sessions.sessions.getValue(sessionId).status shouldBe SessionStatus.IN_PROGRESS
        appState.setCalls shouldContainExactly listOf(sessionId)
        vm.events.first() shouldBe
            UiEvent.Navigate(Destination.ScoreEntry(sessionId.value), popCurrent = true)
    }
}
