package com.finalround.fakes

import com.finalround.domain.CategoryId
import com.finalround.domain.GameProfile
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoringCategory
import com.finalround.domain.SessionFactory
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant

/** Checks that the fakes follow the repository contracts later ViewModel tests rely on. */
class FakeRepositoriesTest {

    private val profile = GameProfile(
        id = null,
        name = "Wingspan",
        categories = listOf(ScoringCategory(CategoryId(0), "Birds"), ScoringCategory(CategoryId(0), "Eggs")),
        roundMode = RoundMode.ROUND_BASED,
        roundCount = 2,
    )
    private val newSession = SessionFactory.create(profile, listOf("Ana", "Ben"), Instant.ofEpochMilli(1_000))

    @Test
    fun profileSaveAssignsIdsRecordsCallsAndDeletes() = runTest {
        val repo = FakeProfileRepository()
        val id = repo.save(profile)

        val stored = repo.get(id).shouldNotBeNull()
        stored.categories.map { it.name } shouldContainExactly listOf("Birds", "Eggs")
        stored.categories.map { it.id }.toSet() shouldHaveSize 2
        repo.observeProfiles().first().map { it.name } shouldContainExactly listOf("Wingspan")

        repo.save(stored.copy(name = "Wingspan 2")) shouldBe id
        repo.get(id)!!.name shouldBe "Wingspan 2"
        repo.saveCalls shouldHaveSize 2

        repo.delete(id)
        repo.get(id).shouldBeNull()
        repo.deleteCalls shouldContainExactly listOf(id)
    }

    @Test
    fun profileFailWritesThrowsButRecordsAttempt() = runTest {
        val repo = FakeProfileRepository()
        repo.failWrites = true
        shouldThrow<FakeStoreException> { repo.save(profile) }
        repo.saveCalls shouldContainExactly listOf(profile)
        repo.profiles shouldBe emptyMap()
    }

    @Test
    fun sessionCreateBuildsFullGridAndWritesAreObservable() = runTest {
        val repo = FakeSessionRepository()
        val id = repo.create(newSession)

        val session = repo.observeSession(id).first().shouldNotBeNull()
        session.players.map { it.name } shouldContainExactly listOf("Ana", "Ben")
        session.categories.map { it.name } shouldContainExactly listOf("Birds", "Eggs")
        session.scores.size shouldBe 2 * 2 * 2
        session.scores.values.all { it == null } shouldBe true

        val key = session.scores.keys.first()
        repo.setScore(id, key, 7)
        repo.setStatus(id, SessionStatus.FINISHED)
        val updated = repo.get(id)!!
        updated.scores[key] shouldBe 7
        updated.status shouldBe SessionStatus.FINISHED
        repo.setScoreCalls shouldContainExactly listOf(FakeSessionRepository.SetScoreCall(id, key, 7))
        repo.setStatusCalls shouldContainExactly listOf(FakeSessionRepository.SetStatusCall(id, SessionStatus.FINISHED))
        repo.observeSessions().first().single().playerNames shouldContainExactly listOf("Ana", "Ben")

        shouldThrow<NoSuchElementException> { repo.setScore(SessionId(999), key, 1) }
        repo.delete(id)
        repo.get(id).shouldBeNull()
        repo.deleteCalls shouldContainExactly listOf(id)
    }

    @Test
    fun sessionFailWritesThrowsRecordsAttemptAndKeepsState() = runTest {
        val repo = FakeSessionRepository()
        val id = repo.create(newSession)
        val key = repo.get(id)!!.scores.keys.first()

        repo.failWrites = true
        shouldThrow<FakeStoreException> { repo.setScore(id, key, 3) }
        shouldThrow<FakeStoreException> { repo.setStatus(id, SessionStatus.FINISHED) }
        shouldThrow<FakeStoreException> { repo.create(newSession) }
        shouldThrow<FakeStoreException> { repo.delete(id) }

        repo.setScoreCalls shouldHaveSize 1
        repo.setStatusCalls shouldHaveSize 1
        repo.createCalls shouldHaveSize 2
        repo.deleteCalls shouldHaveSize 1
        val unchanged = repo.get(id).shouldNotBeNull()
        unchanged.scores[key].shouldBeNull()
        unchanged.status shouldBe SessionStatus.IN_PROGRESS

        repo.failWrites = false
        repo.setScore(id, key, 3) // retry succeeds
        repo.get(id)!!.scores[key] shouldBe 3
    }

    @Test
    fun appStateRecordsCallsAndChecksSessionStatus() = runTest {
        val sessions = FakeSessionRepository()
        val id = sessions.create(newSession)
        val appState = FakeAppStateRepository(sessions = sessions)

        appState.setLastOpenSession(id)
        appState.lastOpenSessionId() shouldBe id

        sessions.setStatus(id, SessionStatus.FINISHED)
        appState.lastOpenSessionId().shouldBeNull()
        appState.marker.shouldBeNull() // stale marker cleared

        appState.setLastOpenSession(null)
        appState.setCalls shouldContainExactly listOf(id, null)
        appState.lastOpenReads shouldBe 2
    }

    @Test
    fun appStateWithoutSessionsReturnsRawMarker() = runTest {
        val appState = FakeAppStateRepository(initialMarker = SessionId(5))
        appState.lastOpenSessionId() shouldBe SessionId(5)
    }
}
