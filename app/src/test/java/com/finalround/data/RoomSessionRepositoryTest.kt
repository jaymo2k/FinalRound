package com.finalround.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.finalround.data.db.FinalRoundDatabase
import com.finalround.domain.CategoryId
import com.finalround.domain.GameProfile
import com.finalround.domain.PlayerId
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoreKey
import com.finalround.domain.ScoringCategory
import com.finalround.domain.SessionFactory
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomSessionRepositoryTest {

    private lateinit var db: FinalRoundDatabase
    private lateinit var repo: RoomSessionRepository

    private val profile = GameProfile(
        id = null,
        name = "Wingspan",
        categories = listOf(ScoringCategory(CategoryId(0), "Birds"), ScoringCategory(CategoryId(0), "Eggs")),
        roundMode = RoundMode.ROUND_BASED,
        roundCount = 3,
    )
    private val createdAt = Instant.ofEpochMilli(1_700_000_000_000)

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            FinalRoundDatabase::class.java,
        ).allowMainThreadQueries().build()
        repo = RoomSessionRepository(db)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun createSession(): SessionId =
        repo.create(SessionFactory.create(profile, listOf("Ana", "Ben"), createdAt))

    @Test
    fun create_persists_snapshot_and_complete_empty_grid() = runTest {
        val id = createSession()
        val session = repo.get(id).shouldNotBeNull()

        session.gameName shouldBe "Wingspan"
        session.categories.map { it.name } shouldContainExactly listOf("Birds", "Eggs")
        session.players.map { it.name } shouldContainExactly listOf("Ana", "Ben")
        session.roundCount shouldBe 3
        session.status shouldBe SessionStatus.IN_PROGRESS
        session.createdAt shouldBe createdAt
        session.scores.size shouldBe 2 * 2 * 3
        session.scores.values.all { it == null } shouldBe true
    }

    @Test
    fun setScore_updates_one_entry_and_observers_see_it() = runTest {
        val id = createSession()
        val session = repo.get(id)!!
        val key = ScoreKey(session.players[1].id, session.categories[0].id, 2)

        repo.setScore(id, key, -42)

        val updated = repo.observeSession(id).first().shouldNotBeNull()
        updated.scores[key] shouldBe -42
        updated.scores.filterKeys { it != key }.values.all { it == null } shouldBe true

        repo.setScore(id, key, null)
        repo.get(id)!!.scores[key].shouldBeNull()
    }

    @Test
    fun setScore_and_setStatus_throw_when_target_is_missing() = runTest {
        val id = createSession()
        val session = repo.get(id)!!

        shouldThrow<NoSuchElementException> {
            repo.setScore(id, ScoreKey(session.players[0].id, session.categories[0].id, 99), 1)
        }
        shouldThrow<NoSuchElementException> {
            repo.setScore(SessionId(id.value + 1000), ScoreKey(PlayerId(1), CategoryId(1), 1), 1)
        }
        shouldThrow<NoSuchElementException> {
            repo.setStatus(SessionId(id.value + 1000), SessionStatus.FINISHED)
        }
    }

    @Test
    fun setStatus_and_delete_round_trip() = runTest {
        val id = createSession()

        repo.setStatus(id, SessionStatus.FINISHED)
        repo.get(id)!!.status shouldBe SessionStatus.FINISHED
        repo.observeSessions().first().single().status shouldBe SessionStatus.FINISHED

        repo.setStatus(id, SessionStatus.IN_PROGRESS)
        repo.get(id)!!.status shouldBe SessionStatus.IN_PROGRESS

        repo.delete(id)
        repo.get(id).shouldBeNull()
        repo.observeSessions().first() shouldBe emptyList()
        repo.delete(id) // no-op for a missing session
    }
}
