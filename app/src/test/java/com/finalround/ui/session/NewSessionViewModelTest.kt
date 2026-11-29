package com.finalround.ui.session

import androidx.lifecycle.SavedStateHandle
import com.finalround.data.ProfileRepository
import com.finalround.domain.CategoryId
import com.finalround.domain.GameProfile
import com.finalround.domain.NewScoreKey
import com.finalround.domain.PlayerCountError
import com.finalround.domain.PlayerNameError
import com.finalround.domain.ProfileId
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoringCategory
import com.finalround.domain.SessionId
import com.finalround.domain.SessionNameRules
import com.finalround.domain.SessionStatus
import com.finalround.fakes.FakeProfileRepository
import com.finalround.fakes.FakeSessionRepository
import com.finalround.fakes.FakeStoreException
import com.finalround.ui.common.UiEvent
import com.finalround.ui.nav.Destination
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.maps.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant

/** Unit tests for [NewSessionViewModel] (Req 3.2, 3.4, 3.5, 3.6). */
@OptIn(ExperimentalCoroutinesApi::class)
class NewSessionViewModelTest {

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private val now = Instant.parse("2026-01-02T03:04:05Z")

    private val wingspan = GameProfile(
        id = ProfileId(7),
        name = "Wingspan",
        categories = listOf(ScoringCategory(CategoryId(11), "Birds"), ScoringCategory(CategoryId(12), "Eggs")),
        roundMode = RoundMode.ROUND_BASED,
        roundCount = 3,
    )

    private val profiles = FakeProfileRepository(listOf(wingspan))
    private val sessions = FakeSessionRepository()
    private val loggedErrors = mutableListOf<Throwable>()

    private fun vm(
        profileRepository: ProfileRepository = profiles,
        initialNames: List<String>? = null,
    ): NewSessionViewModel {
        val args = buildMap<String, Any> {
            put(NewSessionViewModel.ARG_PROFILE_ID, wingspan.id!!.value)
            if (initialNames != null) put(NewSessionViewModel.KEY_PLAYER_NAMES, ArrayList(initialNames))
        }
        return NewSessionViewModel(
            savedStateHandle = SavedStateHandle(args),
            profileRepository = profileRepository,
            sessionRepository = sessions,
            clock = { now },
            logError = { _, t -> loggedErrors += t },
        )
    }

    /** Collects every one-shot event for the rest of the test. */
    private fun TestScope.collectEvents(vm: NewSessionViewModel): List<UiEvent> {
        val events = mutableListOf<UiEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiEvents.collect { events += it } }
        return events
    }

    private fun NewSessionViewModel.enterNames(vararg names: String) {
        names.forEachIndexed { i, name ->
            if (i > 0) addPlayer()
            onPlayerNameChange(i, name)
        }
    }

    @Test
    fun confirmIsIgnoredUntilProfileHasLoaded() = runTest {
        val gate = CompletableDeferred<Unit>()
        val gated = object : ProfileRepository by profiles {
            override suspend fun get(id: ProfileId): GameProfile? {
                gate.await()
                return profiles.get(id)
            }
        }
        val vm = vm(gated)
        val events = collectEvents(vm)
        vm.enterNames("Ann")

        vm.uiState.value.profile shouldBe ProfileLoad.Loading
        vm.uiState.value.canConfirm shouldBe false
        vm.confirm()
        sessions.createCalls.shouldBeEmpty()
        events.shouldBeEmpty()

        gate.complete(Unit)
        vm.uiState.value.profile shouldBe ProfileLoad.Loaded(wingspan)
        vm.confirm()
        sessions.createCalls shouldHaveSize 1
    }

    @Test
    fun invalidListCreatesNoSessionAndShowsErrors() = runTest {
        val vm = vm()
        val events = collectEvents(vm)
        vm.enterNames("Ann", "   ")

        // Errors stay hidden until the first confirm.
        vm.uiState.value.validation.nameErrors.shouldBeEmpty()
        vm.confirm()

        sessions.createCalls.shouldBeEmpty()
        sessions.sessions.shouldBeEmpty()
        events.shouldBeEmpty()
        vm.uiState.value.validation.nameErrors shouldBe mapOf(1 to PlayerNameError.EMPTY)
        vm.uiState.value.errorCount shouldBe 1

        // After the first confirm, errors track edits live.
        vm.onPlayerNameChange(1, "Bob")
        vm.uiState.value.validation.nameErrors.shouldBeEmpty()
    }

    @Test
    fun duplicateNamesCaseInsensitiveAfterTrimKeepSessionUnstarted() = runTest {
        val vm = vm()
        val events = collectEvents(vm)
        vm.enterNames("Ann", " aNN  ", "Bob")
        vm.confirm()

        sessions.createCalls.shouldBeEmpty()
        events.shouldBeEmpty()
        vm.uiState.value.validation.nameErrors shouldBe
            mapOf(0 to PlayerNameError.DUPLICATE, 1 to PlayerNameError.DUPLICATE)
    }

    @Test
    fun playerCountIsBoundedToOneThroughTwelve() = runTest {
        val form = vm()
        form.removePlayer(0)
        form.uiState.value.playerNames shouldHaveSize 1
        form.uiState.value.canRemovePlayer shouldBe false

        repeat(20) { form.addPlayer() }
        form.uiState.value.playerNames shouldHaveSize 12
        form.uiState.value.canAddPlayer shouldBe false

        // A restored over-long list (e.g. from saved state) is still rejected on confirm.
        val tooMany = vm(initialNames = (1..13).map { "P$it" })
        tooMany.confirm()
        sessions.createCalls.shouldBeEmpty()
        tooMany.uiState.value.validation.countError shouldBe PlayerCountError.TOO_MANY
    }

    @Test
    fun validListCreatesSessionWithTrimmedNamesAndFullEmptyGridThenNavigates() = runTest {
        val vm = vm()
        val events = collectEvents(vm)
        vm.enterNames("  Ann ", "Bob\t")
        vm.confirm()

        val created = sessions.createCalls.single()
        created.sourceProfileId shouldBe wingspan.id
        created.gameName shouldBe "Wingspan"
        created.categoryNames shouldContainExactly listOf("Birds", "Eggs")
        created.roundMode shouldBe RoundMode.ROUND_BASED
        created.roundCount shouldBe 3
        created.playerNames shouldContainExactly listOf("Ann", "Bob")
        created.createdAt shouldBe now
        created.status shouldBe SessionStatus.IN_PROGRESS
        // 2 players × 2 categories × 3 rounds, every entry empty.
        val expectedKeys = (0..1).flatMap { p -> (0..1).flatMap { c -> (1..3).map { r -> NewScoreKey(p, c, r) } } }
        created.scores.keys shouldBe expectedKeys.toSet()
        created.scores.values.all { it == null } shouldBe true

        val id: SessionId = sessions.sessions.keys.single()
        events shouldContainExactly listOf(UiEvent.Navigate(Destination.ScoreEntry(id.value), popCurrent = true))
        vm.uiState.value.isCreating shouldBe false
    }

    @Test
    fun sessionNameIsOptionalAndTrimmed() = runTest {
        val unnamed = vm()
        unnamed.enterNames("Ann")
        unnamed.onSessionNameChange("   ")
        unnamed.confirm()
        sessions.createCalls.single().sessionName shouldBe null

        val named = vm()
        named.enterNames("Ann")
        named.onSessionNameChange("  Friday night rematch ")
        named.uiState.value.sessionName shouldBe "  Friday night rematch "
        named.confirm()
        sessions.createCalls.last().sessionName shouldBe "Friday night rematch"
        sessions.sessions.values.last().title shouldBe "Friday night rematch"
    }

    @Test
    fun tooLongSessionNameBlocksCreationUntilFixed() = runTest {
        val vm = vm()
        val events = collectEvents(vm)
        vm.enterNames("Ann")
        vm.onSessionNameChange("x".repeat(SessionNameRules.NAME_MAX + 1))

        // Hidden until the first confirm.
        vm.uiState.value.sessionNameTooLong shouldBe false
        vm.confirm()

        sessions.createCalls.shouldBeEmpty()
        events.shouldBeEmpty()
        vm.uiState.value.sessionNameTooLong shouldBe true
        vm.uiState.value.errorCount shouldBe 1

        vm.onSessionNameChange("x".repeat(SessionNameRules.NAME_MAX))
        vm.uiState.value.sessionNameTooLong shouldBe false
        vm.confirm()
        sessions.createCalls.single().sessionName shouldBe "x".repeat(SessionNameRules.NAME_MAX)
    }

    @Test
    fun repositoryFailureEmitsSaveFailedAndRetryCreatesSession() = runTest {
        val vm = vm()
        val events = collectEvents(vm)
        vm.enterNames("Ann")
        sessions.failWrites = true
        vm.confirm()

        sessions.sessions.shouldBeEmpty()
        val failed = events.single().shouldBeInstanceOf<UiEvent.SaveFailed>()
        failed.message shouldBe NewSessionViewModel.MSG_CREATE_FAILED
        loggedErrors.single().shouldBeInstanceOf<FakeStoreException>()
        vm.uiState.value.isCreating shouldBe false
        vm.uiState.value.canConfirm shouldBe true

        sessions.failWrites = false
        failed.retry()

        sessions.createCalls shouldHaveSize 2
        val id = sessions.sessions.keys.single()
        events shouldHaveSize 2
        events[1] shouldBe UiEvent.Navigate(Destination.ScoreEntry(id.value), popCurrent = true)
    }
}
