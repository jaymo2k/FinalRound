package com.finalround.ui.nav

import com.finalround.data.AppStateRepository
import com.finalround.domain.CategoryId
import com.finalround.domain.GameProfile
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoringCategory
import com.finalround.domain.SessionFactory
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import com.finalround.fakes.FakeAppStateRepository
import com.finalround.fakes.FakeSessionRepository
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.Instant

/** Unit tests for [ResumeViewModel], the launch-time resume lookup (Req 6.3). */
@OptIn(ExperimentalCoroutinesApi::class)
class ResumeViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private val profile = GameProfile(
        id = null,
        name = "Wingspan",
        categories = listOf(ScoringCategory(CategoryId(0), "Birds")),
        roundMode = RoundMode.SINGLE_TALLY,
        roundCount = null,
    )

    private suspend fun sessionsWithOne(): Pair<FakeSessionRepository, SessionId> {
        val sessions = FakeSessionRepository()
        val id = sessions.create(SessionFactory.create(profile, listOf("Ana"), Instant.ofEpochMilli(1_000)))
        return sessions to id
    }

    @Test
    fun `fresh launch with an in-progress last open session resolves to its id`() = runTest {
        val (sessions, id) = sessionsWithOne()
        val appState = FakeAppStateRepository(initialMarker = id, sessions = sessions)

        val vm = ResumeViewModel(appState, freshLaunch = true)

        vm.state.value shouldBe ResumeState.Ready(id.value)
        appState.lastOpenReads shouldBe 1
    }

    @Test
    fun `fresh launch with a finished last open session resolves to null`() = runTest {
        val (sessions, id) = sessionsWithOne()
        sessions.setStatus(id, SessionStatus.FINISHED)
        val appState = FakeAppStateRepository(initialMarker = id, sessions = sessions)

        val vm = ResumeViewModel(appState, freshLaunch = true)

        vm.state.value shouldBe ResumeState.Ready(null)
    }

    @Test
    fun `launch with saved state never reads the marker`() = runTest {
        val (sessions, id) = sessionsWithOne()
        val appState = FakeAppStateRepository(initialMarker = id, sessions = sessions)

        val vm = ResumeViewModel(appState, freshLaunch = false)

        vm.state.value shouldBe ResumeState.Ready(null)
        appState.lastOpenReads shouldBe 0
    }

    @Test
    fun `state stays pending until the lookup completes`() = runTest {
        val gate = CompletableDeferred<SessionId?>()
        val appState = object : AppStateRepository {
            override suspend fun lastOpenSessionId(): SessionId? = gate.await()
            override suspend fun setLastOpenSession(id: SessionId?) = Unit
        }

        val vm = ResumeViewModel(appState, freshLaunch = true)
        vm.state.value shouldBe ResumeState.Pending
        vm.onResumeHandled() // no effect while pending
        vm.state.value shouldBe ResumeState.Pending

        gate.complete(SessionId(7))
        vm.state.value shouldBe ResumeState.Ready(7)
    }

    @Test
    fun `resume is delivered once`() = runTest {
        val (sessions, id) = sessionsWithOne()
        val vm = ResumeViewModel(FakeAppStateRepository(initialMarker = id, sessions = sessions), freshLaunch = true)

        vm.onResumeHandled()

        vm.state.value shouldBe ResumeState.Ready(null)
    }

    @Test
    fun `a failing lookup falls back to the session list and is logged`() = runTest {
        val logged = mutableListOf<Throwable>()
        val appState = object : AppStateRepository {
            override suspend fun lastOpenSessionId(): SessionId? = throw IOException("disk")
            override suspend fun setLastOpenSession(id: SessionId?) = Unit
        }

        val vm = ResumeViewModel(appState, freshLaunch = true, logError = { _, t -> logged += t })

        vm.state.value shouldBe ResumeState.Ready(null)
        logged.size shouldBe 1
    }
}
