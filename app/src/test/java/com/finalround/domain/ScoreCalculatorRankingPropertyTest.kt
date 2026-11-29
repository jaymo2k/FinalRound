package com.finalround.domain

import com.finalround.gameSession
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.arbitrary.choice
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * Property 20: Ranking is ordered highest to lowest.
 *
 * For any [GameSession], `calculate(session).ranked` is a permutation of `session.players`, and
 * its totals are non-increasing. Totals are checked against an independent sum (null = 0) so the
 * ordering is judged on the real totals, not on whatever the calculator reports.
 *
 * **Validates: Requirements 8.5**
 */
class ScoreCalculatorRankingPropertyTest {

    // Feature: board-game-score-tracker, Property 20: Ranking is ordered highest to lowest
    @OptIn(io.kotest.common.ExperimentalKotest::class)
    @Test
    fun ranking_is_ordered_highest_to_lowest() = runTest {
        // Mix in tie-biased sessions so equal totals are exercised often.
        val sessions = Arb.choice(Arb.gameSession(), Arb.gameSession(tieBiased = true))
        checkAll(PropTestConfig(iterations = 1000), sessions) { session ->
            val ranked = ScoreCalculator.calculate(session).ranked

            // Permutation of session.players: same size, same players, each exactly once.
            ranked shouldHaveSize session.players.size
            ranked.map { it.player } shouldContainExactlyInAnyOrder session.players

            // Each reported total matches the independently computed total.
            val expectedTotals = session.players.associate { p ->
                p.id to session.scores.entries
                    .filter { it.key.playerId == p.id }
                    .sumOf { it.value ?: 0 }
            }
            ranked.forEach { it.total shouldBe expectedTotals.getValue(it.player.id) }

            // Totals are non-increasing (HIGHEST_WINS).
            ranked.zipWithNext().forEach { (a, b) -> a.total shouldBeGreaterThanOrEqual b.total }
        }
    }
}
