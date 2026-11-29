package com.finalround.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.finalround.data.db.FinalRoundDatabase
import com.finalround.domain.CategoryId
import com.finalround.domain.GameProfile
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoringCategory
import com.finalround.domain.SessionFactory
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * Example-based tests for deletion cascades and the last-open-session marker.
 * Requirements 2.6, 6.3, 7.5.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RepositoryBehaviorTest {

    private lateinit var db: FinalRoundDatabase
    private lateinit var profiles: RoomProfileRepository
    private lateinit var sessions: RoomSessionRepository
    private lateinit var appState: RoomAppStateRepository

    private val profile = GameProfile(
        id = null,
        name = "Wingspan",
        categories = listOf(
            ScoringCategory(CategoryId(0), "Birds"),
            ScoringCategory(CategoryId(0), "Eggs"),
            ScoringCategory(CategoryId(0), "Bonus"),
        ),
        roundMode = RoundMode.ROUND_BASED,
        roundCount = 2,
    )
    private val createdAt = Instant.ofEpochMilli(1_700_000_000_000)

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            FinalRoundDatabase::class.java,
        ).allowMainThreadQueries().build()
        profiles = RoomProfileRepository(db)
        sessions = RoomSessionRepository(db)
        appState = RoomAppStateRepository(db)
    }

    @After
    fun tearDown() = db.close()

    private fun count(sql: String, vararg args: Any): Long =
        db.openHelper.readableDatabase.query(sql, args).use { c ->
            c.moveToFirst()
            c.getLong(0)
        }

    private fun childCounts(sessionId: Long): List<Long> = listOf(
        count("SELECT COUNT(*) FROM session_categories WHERE session_id = ?", sessionId),
        count("SELECT COUNT(*) FROM session_players WHERE session_id = ?", sessionId),
        count("SELECT COUNT(*) FROM score_entries WHERE session_id = ?", sessionId),
    )

    /** Raw marker value, bypassing the repository's check-and-clear logic. */
    private fun rawMarker(): Long? =
        db.openHelper.readableDatabase.query("SELECT last_open_session_id FROM app_state WHERE id = 1").use { c ->
            if (!c.moveToFirst() || c.isNull(0)) null else c.getLong(0)
        }

    private suspend fun saveProfile(): GameProfile {
        val id = profiles.save(profile)
        return profiles.get(id).shouldNotBeNull()
    }

    private suspend fun createSession(from: GameProfile, players: List<String> = listOf("Ana", "Ben")): SessionId =
        sessions.create(SessionFactory.create(from, players, createdAt))

    // Req 7.5
    @Test
    fun deleting_a_session_removes_all_child_rows_and_leaves_other_sessions_intact() = runTest {
        val saved = saveProfile()
        val doomed = createSession(saved)
        val kept = createSession(saved, listOf("Cleo", "Dev", "Eli"))

        childCounts(doomed.value) shouldBe listOf(3L, 2L, 2L * 3L * 2L)
        childCounts(kept.value) shouldBe listOf(3L, 3L, 3L * 3L * 2L)

        sessions.delete(doomed)

        sessions.get(doomed).shouldBeNull()
        count("SELECT COUNT(*) FROM sessions WHERE id = ?", doomed.value) shouldBe 0L
        childCounts(doomed.value) shouldBe listOf(0L, 0L, 0L)

        childCounts(kept.value) shouldBe listOf(3L, 3L, 3L * 3L * 2L)
        sessions.get(kept).shouldNotBeNull()
    }

    // Req 2.6 (and 2.7: sessions are retained with source_profile_id NULL)
    @Test
    fun deleting_a_profile_removes_only_the_profile_and_its_categories() = runTest {
        val saved = saveProfile()
        val otherProfile = profiles.get(profiles.save(profile.copy(name = "Azul"))).shouldNotBeNull()
        val pid = saved.id!!.value
        val sessionId = createSession(saved)
        val before = sessions.get(sessionId).shouldNotBeNull()
        val sessionChildrenBefore = childCounts(sessionId.value)

        count("SELECT COUNT(*) FROM profile_categories WHERE profile_id = ?", pid) shouldBe 3L

        profiles.delete(saved.id!!)

        profiles.get(saved.id!!).shouldBeNull()
        count("SELECT COUNT(*) FROM profiles WHERE id = ?", pid) shouldBe 0L
        count("SELECT COUNT(*) FROM profile_categories WHERE profile_id = ?", pid) shouldBe 0L

        // The other profile is untouched.
        profiles.get(otherProfile.id!!) shouldBe otherProfile

        // The session survives with its snapshot and children, and loses only its source link.
        count("SELECT COUNT(*) FROM sessions WHERE id = ?", sessionId.value) shouldBe 1L
        count(
            "SELECT COUNT(*) FROM sessions WHERE id = ? AND source_profile_id IS NULL",
            sessionId.value,
        ) shouldBe 1L
        childCounts(sessionId.value) shouldBe sessionChildrenBefore
        sessions.get(sessionId) shouldBe before.copy(sourceProfileId = null)
    }

    // Req 6.3
    @Test
    fun lastOpenSessionId_returns_id_for_in_progress_session() = runTest {
        appState.lastOpenSessionId().shouldBeNull()

        val id = createSession(saveProfile())
        appState.setLastOpenSession(id)

        appState.lastOpenSessionId() shouldBe id
        rawMarker() shouldBe id.value
        // Reading does not consume the marker.
        appState.lastOpenSessionId() shouldBe id

        appState.setLastOpenSession(null)
        appState.lastOpenSessionId().shouldBeNull()
        rawMarker().shouldBeNull()
    }

    // Req 6.3
    @Test
    fun lastOpenSessionId_returns_null_and_clears_marker_for_finished_session() = runTest {
        val id = createSession(saveProfile())
        appState.setLastOpenSession(id)
        sessions.setStatus(id, SessionStatus.FINISHED)

        rawMarker() shouldBe id.value
        appState.lastOpenSessionId().shouldBeNull()
        rawMarker().shouldBeNull()

        // The marker stays cleared even if the session is reopened for editing later.
        sessions.setStatus(id, SessionStatus.IN_PROGRESS)
        appState.lastOpenSessionId().shouldBeNull()
    }

    // Req 6.3, 7.5
    @Test
    fun lastOpenSessionId_returns_null_and_marker_is_cleared_for_deleted_session() = runTest {
        val id = createSession(saveProfile())
        appState.setLastOpenSession(id)

        sessions.delete(id)

        appState.lastOpenSessionId().shouldBeNull()
        rawMarker().shouldBeNull()
        // A new session that happens to be created later is not resurrected as "last open".
        createSession(saveProfile())
        appState.lastOpenSessionId().shouldBeNull()
    }
}
