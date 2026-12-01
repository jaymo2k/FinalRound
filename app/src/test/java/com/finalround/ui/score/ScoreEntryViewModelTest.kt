package com.finalround.ui.score

import androidx.lifecycle.SavedStateHandle
import com.finalround.domain.CategoryId
import com.finalround.domain.GameProfile
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoringCategory
import com.finalround.domain.SessionFactory
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import com.finalround.fakes.FakeAppStateRepository
import com.finalround.fakes.FakeSessionRepository
import com.finalround.fakes.FakeSessionRepository.SetScoreCall
import com.finalround.fakes.FakeSessionRepository.SetStatusCall
import com.finalround.ui.common.UiEvent
import com.finalround.ui.nav.Destination
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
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
import java.time.Instant

/** Unit tests for [ScoreEntryViewModel] (Req 6.1, 6.3, 6.6, 8.4). */
@OptIn(ExperimentalCoroutinesApi::class)
class ScoreEntryViewModelTest {

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val profile = GameProfile(
        id = null,
        name = "Wingspan",
        categories = listOf(ScoringCategory(CategoryId(0), "Birds"), ScoringCategory(CategoryId(0), "Eggs")),
        roundMode = RoundMode.ROUND_BASED,
        roundCount = 2,
    )

    private class Fixture(
        val sessions: FakeSessionRepository,
        val appState: FakeAppStateRepository,
        val id: SessionId,
        val vm: ScoreEntryViewModel,
    )

    private suspend fun fixture(): Fixture {
        val sessions = FakeSessionRepository()
        val id = sessions.create(SessionFactory.create(profile, listOf("Ana", "Ben"), Instant.ofEpochMilli(1_000)))
        val appState = FakeAppStateRepository(sessions = sessions)
        val vm = ScoreEntryViewModel(
            SavedStateHandle(mapOf(ScoreEntryViewModel.ARG_SESSION_ID to id.value)),
            sessions,
            appState,
        )
        return Fixture(sessions, appState, id, vm)
    }

    @Test
    fun initMarksSessionAsLastOpen() = runTest {
        val f = fixture()

        f.vm.uiState.value.load.shouldBeInstanceOf<SessionLoad.Loaded>()
        f.appState.setCalls shouldContainExactly listOf(f.id)
    }

    @Test
    fun commitWritesScoreImmediately() = runTest {
        val f = fixture()
        val key = f.vm.uiState.value.rows.first().cells.first().key

        f.vm.onValueCommitted(key, 12)

        // No debounce or time advance needed: the write has already been sent.
        f.sessions.setScoreCalls shouldContainExactly listOf(SetScoreCall(f.id, key, 12))
        f.sessions.sessions.getValue(f.id).scores[key] shouldBe 12
        f.vm.uiState.value.rows.first().cells.first().value shouldBe 12
    }

    @Test
    fun failedWriteEmitsSaveFailedAndRetryResendsWrite() = runTest {
        val f = fixture()
        val key = f.vm.uiState.value.rows.first().cells.first().key
        f.sessions.failWrites = true

        f.vm.onValueCommitted(key, 5)

        val event = f.vm.uiEvents.first().shouldBeInstanceOf<UiEvent.SaveFailed>()
        f.sessions.sessions.getValue(f.id).scores[key].shouldBeNull()
        // The grid keeps showing what the user entered.
        f.vm.uiState.value.rows.first().cells.first().value shouldBe 5

        f.sessions.failWrites = false
        event.retry()

        f.sessions.setScoreCalls shouldContainExactly listOf(SetScoreCall(f.id, key, 5), SetScoreCall(f.id, key, 5))
        f.sessions.sessions.getValue(f.id).scores[key] shouldBe 5
    }

    @Test
    fun whoWonWithNoEmptyEntriesFinishesClearsLastOpenAndNavigates() = runTest {
        val f = fixture()
        val keys = f.sessions.sessions.getValue(f.id).scores.keys
        keys.forEachIndexed { i, key -> f.vm.onValueCommitted(key, i) }

        f.vm.onWhoWon()

        f.vm.uiState.value.emptyEntryDialog.shouldBeNull()
        f.sessions.setStatusCalls shouldContainExactly listOf(SetStatusCall(f.id, SessionStatus.FINISHED))
        f.sessions.sessions.getValue(f.id).status shouldBe SessionStatus.FINISHED
        f.appState.setCalls shouldContainExactly listOf(f.id, null)
        f.vm.uiEvents.first() shouldBe UiEvent.Navigate(Destination.FinalScore(f.id.value), popCurrent = true)
    }

    @Test
    fun whoWonWithEmptyEntriesPromptsThenContinueFinishes() = runTest {
        val f = fixture()

        f.vm.onWhoWon()

        f.vm.uiState.value.emptyEntryDialog shouldBe EmptyEntryDialogState(emptyEntryCount = 8)
        f.sessions.setStatusCalls.shouldBeEmpty()

        f.vm.onContinueWhoWon()

        f.sessions.setStatusCalls shouldContainExactly listOf(SetStatusCall(f.id, SessionStatus.FINISHED))
        f.appState.setCalls shouldContainExactly listOf(f.id, null)
        f.vm.uiEvents.first() shouldBe UiEvent.Navigate(Destination.FinalScore(f.id.value), popCurrent = true)
    }

    @Test
    fun backClearsLastOpen() = runTest {
        val f = fixture()

        f.vm.onBack()

        f.appState.setCalls shouldContainExactly listOf(f.id, null)
        f.appState.marker.shouldBeNull()
        f.sessions.setStatusCalls.shouldBeEmpty()
    }
}
