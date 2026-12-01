package com.finalround.ui

import com.finalround.domain.CategoryId
import com.finalround.domain.GameProfile
import com.finalround.domain.GameSession
import com.finalround.domain.Player
import com.finalround.domain.PlayerId
import com.finalround.domain.ProfileId
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoreKey
import com.finalround.domain.ScoringCategory
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import com.finalround.domain.WinRule
import com.finalround.fakes.FakeAppStateRepository
import com.finalround.fakes.FakeProfileRepository
import com.finalround.fakes.FakeSessionRepository
import com.finalround.ui.common.UiEvent
import com.finalround.ui.nav.Destination
import com.finalround.ui.profiles.ProfileListViewModel
import com.finalround.ui.session.SessionListViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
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
import java.text.Collator
import java.time.Instant
import java.util.Locale

/**
 * Unit tests for [ProfileListViewModel] and [SessionListViewModel]: two-step delete
 * (Req 2.5, 2.6, 7.4, 7.5), tap routing by status (Req 7.2, 7.3), and list ordering.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ListViewModelsTest {

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() = Dispatchers.resetMain()

    private val collator = Collator.getInstance(Locale.US).apply { strength = Collator.SECONDARY }

    // ---- fixtures ----

    private fun profile(id: Long, name: String) = GameProfile(
        id = ProfileId(id),
        name = name,
        categories = listOf(ScoringCategory(CategoryId(id * 10), "Points")),
        roundMode = RoundMode.SINGLE_TALLY,
        roundCount = null,
        winRule = WinRule.HIGHEST_WINS,
    )

    private fun session(id: Long, name: String, createdAtSec: Long, status: SessionStatus): GameSession {
        val player = Player(PlayerId(id * 100 + 1), "Ann")
        val category = ScoringCategory(CategoryId(id * 100 + 2), "Points")
        return GameSession(
            id = SessionId(id),
            sourceProfileId = null,
            gameName = name,
            categories = listOf(category),
            roundMode = RoundMode.SINGLE_TALLY,
            roundCount = null,
            winRule = WinRule.HIGHEST_WINS,
            players = listOf(player),
            scores = mapOf(ScoreKey(player.id, category.id, 1) to null),
            status = status,
            createdAt = Instant.ofEpochSecond(createdAtSec),
        )
    }

    private fun TestScope.profileVm(repo: FakeProfileRepository) =
        ProfileListViewModel(repo, collator).also { vm ->
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        }

    private fun TestScope.sessionVm(repo: FakeSessionRepository, appState: FakeAppStateRepository) =
        SessionListViewModel(repo, appState).also { vm ->
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        }

    // ---- profile list ----

    @Test
    fun profiles_areSortedByName() = runTest {
        val repo = FakeProfileRepository(listOf(profile(1, "zebra"), profile(2, "Apple"), profile(3, "banana")))
        val vm = profileVm(repo)

        assertEquals(listOf("Apple", "banana", "zebra"), vm.uiState.value.profiles.map { it.name })
        assertEquals(false, vm.uiState.value.isLoading)
    }

    @Test
    fun profileDelete_requestThenCancel_deletesNothing() = runTest {
        val repo = FakeProfileRepository(listOf(profile(1, "Catan")))
        val vm = profileVm(repo)
        val target = vm.uiState.value.profiles.single()

        vm.onDeleteRequested(target)
        assertEquals(target, vm.uiState.value.pendingDelete)
        assertTrue(repo.deleteCalls.isEmpty())

        vm.onDeleteCancelled()
        advanceUntilIdle()
        assertNull(vm.uiState.value.pendingDelete)
        assertTrue(repo.deleteCalls.isEmpty())
        assertEquals(listOf("Catan"), vm.uiState.value.profiles.map { it.name })
    }

    @Test
    fun profileDelete_requestThenConfirm_deletesOnlyTarget() = runTest {
        val repo = FakeProfileRepository(listOf(profile(1, "Catan"), profile(2, "Azul")))
        val vm = profileVm(repo)
        val target = vm.uiState.value.profiles.first { it.name == "Catan" }

        vm.onDeleteRequested(target)
        vm.onDeleteConfirmed()
        advanceUntilIdle()

        assertEquals(listOf(ProfileId(1)), repo.deleteCalls)
        assertNull(vm.uiState.value.pendingDelete)
        assertEquals(listOf("Azul"), vm.uiState.value.profiles.map { it.name })
    }

    @Test
    fun profileDelete_confirmWithoutRequest_doesNothing() = runTest {
        val repo = FakeProfileRepository(listOf(profile(1, "Catan")))
        val vm = profileVm(repo)

        vm.onDeleteConfirmed()
        // A confirm after a cancel has no pending request either.
        vm.onDeleteRequested(vm.uiState.value.profiles.single())
        vm.onDeleteCancelled()
        vm.onDeleteConfirmed()
        advanceUntilIdle()

        assertTrue(repo.deleteCalls.isEmpty())
        assertEquals(1, repo.profiles.size)
    }

    // ---- session list ----

    @Test
    fun sessions_areNewestFirst() = runTest {
        val repo = FakeSessionRepository(
            listOf(
                session(1, "Old", 100, SessionStatus.FINISHED),
                session(2, "Newest", 300, SessionStatus.IN_PROGRESS),
                session(3, "Middle", 200, SessionStatus.FINISHED),
            ),
        )
        val vm = sessionVm(repo, FakeAppStateRepository(sessions = repo))

        assertEquals(listOf("Newest", "Middle", "Old"), vm.uiState.value.sessions.map { it.gameName })
        assertEquals(false, vm.uiState.value.isLoading)
    }

    @Test
    fun sessionGroups_openOnlyWithInProgressGames_andToggleIndependently() = runTest {
        val repo = FakeSessionRepository(
            listOf(
                session(1, "Azul", 100, SessionStatus.FINISHED),
                session(2, "Catan", 200, SessionStatus.IN_PROGRESS),
                session(3, "Azul", 300, SessionStatus.FINISHED),
            ),
        )
        val vm = sessionVm(repo, FakeAppStateRepository(sessions = repo))
        val (azul, catan) = vm.uiState.value.groups

        assertEquals(listOf("Azul", "Catan"), listOf(azul.gameName, catan.gameName))
        assertEquals(listOf(3L, 1L), azul.sessions.map { it.id.value })
        // Defaults: only the group with an in-progress game is open.
        assertEquals(false, vm.uiState.value.isExpanded(azul))
        assertEquals(true, vm.uiState.value.isExpanded(catan))

        vm.onGroupToggled(azul.key)
        vm.onGroupToggled(catan.key)
        assertEquals(true, vm.uiState.value.isExpanded(azul))
        assertEquals(false, vm.uiState.value.isExpanded(catan))

        vm.onGroupToggled(azul.key)
        assertEquals(false, vm.uiState.value.isExpanded(azul))
    }

    @Test
    fun sessionTap_inProgress_navigatesToScoreEntry() = runTest {
        val repo = FakeSessionRepository(listOf(session(7, "Catan", 100, SessionStatus.IN_PROGRESS)))
        val vm = sessionVm(repo, FakeAppStateRepository(sessions = repo))

        vm.onSessionSelected(vm.uiState.value.sessions.single())

        assertEquals(UiEvent.Navigate(Destination.ScoreEntry(7)), vm.events.first())
    }

    @Test
    fun sessionTap_finished_navigatesToFinalScore() = runTest {
        val repo = FakeSessionRepository(listOf(session(8, "Azul", 100, SessionStatus.FINISHED)))
        val vm = sessionVm(repo, FakeAppStateRepository(sessions = repo))

        vm.onSessionSelected(vm.uiState.value.sessions.single())

        assertEquals(UiEvent.Navigate(Destination.FinalScore(8)), vm.events.first())
    }

    @Test
    fun sessionDelete_requestThenCancel_deletesNothing() = runTest {
        val repo = FakeSessionRepository(listOf(session(1, "Catan", 100, SessionStatus.IN_PROGRESS)))
        val appState = FakeAppStateRepository(initialMarker = SessionId(1), sessions = repo)
        val vm = sessionVm(repo, appState)
        val target = vm.uiState.value.sessions.single()

        vm.onDeleteRequested(target)
        assertEquals(target, vm.uiState.value.pendingDelete)
        assertTrue(repo.deleteCalls.isEmpty())

        vm.onDeleteCancelled()
        advanceUntilIdle()
        assertNull(vm.uiState.value.pendingDelete)
        assertTrue(repo.deleteCalls.isEmpty())
        assertEquals(SessionId(1), appState.marker)
        assertEquals(1, vm.uiState.value.sessions.size)
    }

    @Test
    fun sessionDelete_requestThenConfirm_deletesAndClearsMatchingLastOpen() = runTest {
        val repo = FakeSessionRepository(
            listOf(
                session(1, "Catan", 100, SessionStatus.IN_PROGRESS),
                session(2, "Azul", 200, SessionStatus.FINISHED),
            ),
        )
        val appState = FakeAppStateRepository(initialMarker = SessionId(1), sessions = repo)
        val vm = sessionVm(repo, appState)

        vm.onDeleteRequested(vm.uiState.value.sessions.first { it.id == SessionId(1) })
        vm.onDeleteConfirmed()
        advanceUntilIdle()

        assertEquals(listOf(SessionId(1)), repo.deleteCalls)
        assertNull(vm.uiState.value.pendingDelete)
        assertEquals(listOf("Azul"), vm.uiState.value.sessions.map { it.gameName })
        assertEquals(listOf<SessionId?>(null), appState.setCalls)
        assertNull(appState.marker)
    }

    @Test
    fun sessionDelete_ofOtherSession_leavesLastOpenUntouched() = runTest {
        val repo = FakeSessionRepository(
            listOf(
                session(1, "Catan", 100, SessionStatus.IN_PROGRESS),
                session(2, "Azul", 200, SessionStatus.IN_PROGRESS),
            ),
        )
        val appState = FakeAppStateRepository(initialMarker = SessionId(1), sessions = repo)
        val vm = sessionVm(repo, appState)

        vm.onDeleteRequested(vm.uiState.value.sessions.first { it.id == SessionId(2) })
        vm.onDeleteConfirmed()
        advanceUntilIdle()

        assertEquals(listOf(SessionId(2)), repo.deleteCalls)
        assertTrue(appState.setCalls.isEmpty())
        assertEquals(SessionId(1), appState.marker)
    }

    @Test
    fun sessionDelete_confirmWithoutRequest_doesNothing() = runTest {
        val repo = FakeSessionRepository(listOf(session(1, "Catan", 100, SessionStatus.IN_PROGRESS)))
        val appState = FakeAppStateRepository(initialMarker = SessionId(1), sessions = repo)
        val vm = sessionVm(repo, appState)

        vm.onDeleteConfirmed()
        vm.onDeleteRequested(vm.uiState.value.sessions.single())
        vm.onDeleteCancelled()
        vm.onDeleteConfirmed()
        advanceUntilIdle()

        assertTrue(repo.deleteCalls.isEmpty())
        assertTrue(appState.setCalls.isEmpty())
        assertEquals(SessionId(1), appState.marker)
        assertEquals(1, repo.sessions.size)
    }
}
