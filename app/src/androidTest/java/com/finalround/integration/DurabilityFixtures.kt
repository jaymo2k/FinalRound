package com.finalround.integration

import com.finalround.domain.CategoryId
import com.finalround.domain.GameProfile
import com.finalround.domain.GameSession
import com.finalround.domain.NewScoreKey
import com.finalround.domain.NewSession
import com.finalround.domain.ProfileId
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoreKey
import com.finalround.domain.ScoringCategory
import com.finalround.domain.SessionFactory
import com.finalround.domain.SessionStatus
import org.junit.Assert.assertEquals
import java.time.Instant

/** Representative fixtures for the instrumented durability tests (task 12.3, Req 6.1–6.3). */
object DurabilityFixtures {

    /** Millisecond precision, matching what the database stores. */
    private val CREATED_AT: Instant = Instant.parse("2026-03-04T19:30:00.123Z")

    fun profile(
        name: String,
        categoryCount: Int,
        roundMode: RoundMode,
        roundCount: Int?,
        id: ProfileId? = null,
    ): GameProfile = GameProfile(
        id = id,
        name = name,
        // Placeholder ids: SessionFactory only reads names, and ProfileRepository assigns ids.
        categories = (1..categoryCount).map { ScoringCategory(CategoryId(0), "Category $it") },
        roundMode = roundMode,
        roundCount = roundCount,
    )

    /**
     * A session built with [SessionFactory] from [profile] and [playerCount] players, with every
     * entry set by [score] (null = empty).
     */
    fun newSession(
        profile: GameProfile,
        playerCount: Int,
        status: SessionStatus = SessionStatus.IN_PROGRESS,
        score: (NewScoreKey) -> Int? = ::mixedScore,
    ): NewSession {
        val base = SessionFactory.create(profile, (1..playerCount).map { " Player $it " }, CREATED_AT)
        return base.copy(scores = base.scores.mapValues { (key, _) -> score(key) }, status = status)
    }

    /** Mixes empty entries, 0, both range limits, and ordinary values. */
    fun mixedScore(key: NewScoreKey): Int? =
        when ((key.playerIndex * 31 + key.categoryIndex * 7 + key.round) % 6) {
            0 -> null
            1 -> 0
            2 -> 9999
            3 -> -9999
            4 -> key.playerIndex - key.categoryIndex
            else -> key.round * 13
        }

    /** Single-tally, 2 players × 3 categories, mixed scores, in progress. */
    fun small(): NewSession =
        newSession(profile("Small Game", 3, RoundMode.SINGLE_TALLY, null), playerCount = 2)

    /** Round-based, 4 players × 5 categories × 3 rounds, finished. */
    fun medium(): NewSession = newSession(
        profile("Medium Game", 5, RoundMode.ROUND_BASED, 3),
        playerCount = 4,
        status = SessionStatus.FINISHED,
    )

    /** The largest allowed session: 12 players × 30 categories × 20 rounds = 7,200 entries. */
    fun largest(): NewSession =
        newSession(profile("Largest Game", 30, RoundMode.ROUND_BASED, 20), playerCount = 12)

    /** The key of [stored] at the given positions. */
    fun keyAt(stored: GameSession, playerIndex: Int, categoryIndex: Int, round: Int): ScoreKey =
        ScoreKey(stored.players[playerIndex].id, stored.categories[categoryIndex].id, round)

    /** Asserts that [stored] holds exactly the data of [expected], mapping ids by position. */
    fun assertMatches(expected: NewSession, stored: GameSession) {
        assertEquals(expected.sourceProfileId, stored.sourceProfileId)
        assertEquals(expected.gameName, stored.gameName)
        assertEquals(expected.categoryNames, stored.categories.map { it.name })
        assertEquals(expected.roundMode, stored.roundMode)
        assertEquals(expected.roundCount, stored.roundCount)
        assertEquals(expected.winRule, stored.winRule)
        assertEquals(expected.playerNames, stored.players.map { it.name })
        assertEquals(expected.status, stored.status)
        assertEquals(expected.createdAt, stored.createdAt)
        val expectedScores = expected.scores.mapKeys { (k, _) ->
            keyAt(stored, k.playerIndex, k.categoryIndex, k.round)
        }
        assertEquals(expectedScores, stored.scores)
    }
}
