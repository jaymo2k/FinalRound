package com.finalround.domain

import com.finalround.gameSession
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * Property 21: Winners are exactly the players with the best total: the highest under
 * HIGHEST_WINS, the lowest under LOWEST_WINS.
 *
 * Expected totals are computed independently from `session.scores` (null counted as 0), and the
 * session generator is tie-biased so shared top totals are common.
 *
 * **Validates: Requirements 8.7, 8.8**
 */
@OptIn(io.kotest.common.ExperimentalKotest::class)
class ScoreCalculatorWinnersPropertyTest {

    private val config = PropTestConfig(iterations = 1000)

    // Feature: board-game-score-tracker, Property 21: Winners are exactly the players with the highest total
    @Test
    fun winners_are_exactly_the_players_with_the_highest_total() = runTest {
        checkAll(config, Arb.gameSession(tieBiased = true)) { session ->
            val expectedTotals: Map<PlayerId, Int> = session.players.associate { p ->
                p.id to session.scores.entries
                    .filter { it.key.playerId == p.id }
                    .sumOf { it.value ?: 0 }
            }
            val bestTotal = when (session.winRule) {
                WinRule.HIGHEST_WINS -> expectedTotals.values.max()
                WinRule.LOWEST_WINS -> expectedTotals.values.min()
            }
            val expectedWinners = expectedTotals.filterValues { it == bestTotal }.keys

            val result = ScoreCalculator.calculate(session)

            result.winners.shouldNotBeEmpty()
            result.winners shouldBe expectedWinners
            result.ranked.filter { it.isWinner }.map { it.player.id }.toSet() shouldBe expectedWinners
            result.ranked.map { it.player.id }.toSet() shouldBe session.players.map { it.id }.toSet()
        }
    }
}
