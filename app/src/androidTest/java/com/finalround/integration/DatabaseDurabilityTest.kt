package com.finalround.integration

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.finalround.data.RoomAppStateRepository
import com.finalround.data.RoomProfileRepository
import com.finalround.data.RoomSessionRepository
import com.finalround.data.db.FinalRoundDatabase
import com.finalround.domain.GameSession
import com.finalround.domain.NewScoreKey
import com.finalround.domain.NewSession
import com.finalround.domain.RoundMode
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.system.measureNanoTime

/**
 * File-backed database durability and write latency (Req 6.1, 6.2).
 *
 * Uses its own database file, built the same way as [FinalRoundDatabase.create], so it never
 * touches the app's data. "Restart" is modeled as closing the database and opening a new
 * instance on the same file.
 */
@RunWith(AndroidJUnit4::class)
class DatabaseDurabilityTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var db: FinalRoundDatabase? = null

    private fun open(): FinalRoundDatabase =
        Room.databaseBuilder(context, FinalRoundDatabase::class.java, TEST_DB_NAME).build().also { db = it }

    private fun reopen(): FinalRoundDatabase {
        db?.close()
        return open()
    }

    @Before
    fun setUp() {
        context.deleteDatabase(TEST_DB_NAME)
    }

    @After
    fun tearDown() {
        db?.close()
        context.deleteDatabase(TEST_DB_NAME)
    }

    /** Req 6.2: sessions of every shape, profiles, and the last-open marker survive a reopen. */
    @Test
    fun allDataIsEqualAfterCloseAndReopen() = runBlocking {
        var database = open()
        val profiles = RoomProfileRepository(database)
        val savedProfileId = profiles.save(DurabilityFixtures.profile("Wingspan", 4, RoundMode.ROUND_BASED, 4))
        val otherProfileId = profiles.save(DurabilityFixtures.profile("Azul", 1, RoundMode.SINGLE_TALLY, null))
        val savedProfiles = listOf(savedProfileId, otherProfileId).associateWith { profiles.get(it)!! }

        val fixtures: List<NewSession> = listOf(
            DurabilityFixtures.small(),
            DurabilityFixtures.medium(),
            DurabilityFixtures.largest(),
            // Linked to a stored profile, so source_profile_id is non-null.
            DurabilityFixtures.newSession(savedProfiles.getValue(savedProfileId), playerCount = 3),
        )
        val sessions = RoomSessionRepository(database)
        val ids = fixtures.map { sessions.create(it) }
        // Writes after creation: a clear, a change, and a status change.
        val first = sessions.get(ids[0])!!
        sessions.setScore(ids[0], DurabilityFixtures.keyAt(first, 0, 0, 1), 42)
        sessions.setScore(ids[0], DurabilityFixtures.keyAt(first, 1, 2, 1), null)
        sessions.setStatus(ids[1], SessionStatus.IN_PROGRESS)
        RoomAppStateRepository(database).setLastOpenSession(ids[0])

        val before: Map<SessionId, GameSession> = ids.associateWith { sessions.get(it)!! }
        // The stored data is what was written, not just self-consistent.
        fixtures.forEachIndexed { i, fixture ->
            val expected = when (i) {
                0 -> fixture.copy(scores = fixture.scores.toMutableMap().apply {
                    put(keyOf(0, 0, 1), 42)
                    put(keyOf(1, 2, 1), null)
                })
                1 -> fixture.copy(status = SessionStatus.IN_PROGRESS)
                else -> fixture
            }
            DurabilityFixtures.assertMatches(expected, before.getValue(ids[i]))
        }

        database = reopen()
        val reopenedSessions = RoomSessionRepository(database)
        val reopenedProfiles = RoomProfileRepository(database)
        for (id in ids) assertEquals(before.getValue(id), reopenedSessions.get(id))
        for ((id, profile) in savedProfiles) assertEquals(profile, reopenedProfiles.get(id))
        assertEquals(ids[0], RoomAppStateRepository(database).lastOpenSessionId())
        assertEquals(7_200, before.getValue(ids[2]).scores.size)
    }

    /** Req 6.1: one Score_Entry write on the largest session is persisted in under 1 second. */
    @Test
    fun setScoreOnLargestSessionCompletesWithinOneSecond() = runBlocking {
        var database = open()
        val sessions = RoomSessionRepository(database)
        val id = sessions.create(DurabilityFixtures.largest())
        val stored = sessions.get(id)!!

        // Cells spread across the grid, including the first and last entries.
        val keys = listOf(
            DurabilityFixtures.keyAt(stored, 0, 0, 1),
            DurabilityFixtures.keyAt(stored, 5, 14, 10),
            DurabilityFixtures.keyAt(stored, 11, 29, 20),
        ).plus((0 until 12).map { p -> DurabilityFixtures.keyAt(stored, p, (p * 7) % 30, p + 1) })
            .distinct() // Each cell is written once, so the reload check sees its only value.
        val written = keys.mapIndexed { i, key -> key to (i * 101 - 700) }
        // Warm-up write so the timing does not include opening the database connection.
        sessions.setScore(id, keys.first(), 1)

        val slowestMs = written.maxOf { (key, value) ->
            measureNanoTime { sessions.setScore(id, key, value) } / 1_000_000.0
        }
        assertTrue("Slowest setScore took $slowestMs ms", slowestMs < 1_000.0)

        // The writes are durable, not just fast.
        database = reopen()
        val reloaded = RoomSessionRepository(database).get(id)!!
        for ((key, value) in written) assertEquals(value, reloaded.scores[key])
    }

    private fun keyOf(player: Int, category: Int, round: Int) = NewScoreKey(player, category, round)

    private companion object {
        const val TEST_DB_NAME = "finalround-durability-test.db"
    }
}
