package com.finalround.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.finalround.data.db.FinalRoundDatabase
import com.finalround.domain.CategoryId
import com.finalround.domain.GameProfile
import com.finalround.domain.GameSession
import com.finalround.domain.NewScoreKey
import com.finalround.domain.NewSession
import com.finalround.domain.Player
import com.finalround.domain.ScoreKey
import com.finalround.domain.ScoringCategory
import com.finalround.domain.SessionStatus
import com.finalround.gameSession
import io.kotest.matchers.collections.shouldBeUnique
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.random.Random
import kotlin.time.Duration.Companion.minutes

/**
 * Room-backed property test for the Session_Store (Robolectric, in-memory Room, fresh DB per
 * iteration).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SessionRepositoryPropertyTest {

    /** One mutation applied both to the repository and to the in-memory model. */
    private sealed interface Op {
        data class SetScore(val playerIndex: Int, val categoryIndex: Int, val round: Int, val value: Int?) : Op
        data class SetStatus(val status: SessionStatus) : Op
    }

    private fun Random.scoreValue(): Int? = when (nextInt(6)) {
        0, 1 -> null
        2 -> 9999
        3 -> -9999
        else -> nextInt(-9999, 10_000)
    }

    /**
     * 0..40 ops. Score ops target random cells, and about a third of them hit a recently written
     * cell again, so overwrites (including back to null) are exercised.
     */
    private fun opsFor(generated: GameSession, seed: Long): List<Op> {
        val r = Random(seed)
        val written = ArrayList<Op.SetScore>()
        return List(r.nextInt(0, 41)) {
            if (r.nextInt(5) == 0) {
                Op.SetStatus(SessionStatus.entries.random(r))
            } else {
                val target = if (written.isNotEmpty() && r.nextInt(3) == 0) {
                    written.random(r).copy(value = r.scoreValue())
                } else {
                    Op.SetScore(
                        playerIndex = r.nextInt(generated.players.size),
                        categoryIndex = r.nextInt(generated.categories.size),
                        round = r.nextInt(generated.rounds.first, generated.rounds.last + 1),
                        value = r.scoreValue(),
                    )
                }
                written.add(target)
                target
            }
        }
    }

    // Feature: board-game-score-tracker, Property 16: Session store round trip
    @Test
    fun session_store_round_trip() = runTest(timeout = 10.minutes) {
        checkAll(PropTestConfig(iterations = 100), Arb.gameSession(), Arb.long()) { generated, opSeed ->
            val db = Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                FinalRoundDatabase::class.java,
            ).allowMainThreadQueries().build()
            try {
                val repo = RoomSessionRepository(db)

                // sourceProfileId is a FK: back a non-null id with a real profile row.
                val sourceProfileId = if (generated.sourceProfileId != null) {
                    RoomProfileRepository(db).save(
                        GameProfile(
                            id = null,
                            name = generated.gameName,
                            categories = generated.categories.map { ScoringCategory(CategoryId(0), it.name) },
                            roundMode = generated.roundMode,
                            roundCount = generated.roundCount,
                            winRule = generated.winRule,
                        ),
                    )
                } else {
                    null
                }

                // Initial scores and status come from the generator, so create is checked with
                // any mix of null/non-null values and either status, not only an empty grid.
                val playerIndex = generated.players.withIndex().associate { (i, p) -> p.id to i }
                val categoryIndex = generated.categories.withIndex().associate { (i, c) -> c.id to i }
                val newSession = NewSession(
                    sourceProfileId = sourceProfileId,
                    gameName = generated.gameName,
                    categoryNames = generated.categories.map { it.name },
                    roundMode = generated.roundMode,
                    roundCount = generated.roundCount,
                    winRule = generated.winRule,
                    playerNames = generated.players.map { it.name },
                    scores = generated.scores.mapKeys { (k, _) ->
                        NewScoreKey(playerIndex.getValue(k.playerId), categoryIndex.getValue(k.categoryId), k.round)
                    },
                    status = generated.status,
                    createdAt = generated.createdAt,
                )

                val id = repo.create(newSession)

                // Room assigns session, player, and category ids. Take them from the loaded
                // session by position; names and order are still checked by the final equality.
                val loaded = repo.get(id).shouldNotBeNull()
                loaded.players.size shouldBe generated.players.size
                loaded.categories.size shouldBe generated.categories.size
                val playerIds = loaded.players.map { it.id }.also { it.shouldBeUnique() }
                val categoryIds = loaded.categories.map { it.id }.also { it.shouldBeUnique() }

                var expected = GameSession(
                    id = id,
                    sourceProfileId = sourceProfileId,
                    gameName = generated.gameName,
                    categories = generated.categories.mapIndexed { i, c -> ScoringCategory(categoryIds[i], c.name) },
                    roundMode = generated.roundMode,
                    roundCount = generated.roundCount,
                    winRule = generated.winRule,
                    players = generated.players.mapIndexed { i, p -> Player(playerIds[i], p.name) },
                    scores = generated.scores.mapKeys { (k, _) ->
                        ScoreKey(
                            playerIds[playerIndex.getValue(k.playerId)],
                            categoryIds[categoryIndex.getValue(k.categoryId)],
                            k.round,
                        )
                    },
                    status = generated.status,
                    createdAt = generated.createdAt,
                )

                for (op in opsFor(generated, opSeed)) {
                    expected = when (op) {
                        is Op.SetScore -> {
                            val key = ScoreKey(playerIds[op.playerIndex], categoryIds[op.categoryIndex], op.round)
                            repo.setScore(id, key, op.value)
                            expected.copy(scores = expected.scores + (key to op.value))
                        }
                        is Op.SetStatus -> {
                            repo.setStatus(id, op.status)
                            expected.copy(status = op.status)
                        }
                    }
                }

                repo.get(id) shouldBe expected
            } finally {
                db.close()
            }
        }
    }
}
