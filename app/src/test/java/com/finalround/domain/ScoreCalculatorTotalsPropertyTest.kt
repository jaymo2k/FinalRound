package com.finalround.domain

import com.finalround.gameSession
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * Property 18: Totals and subtotals match the scores, and points are conserved.
 *
 * Expected values are computed independently by walking players × categories × rounds and
 * looking each cell up in `session.scores`, rather than iterating the map the way the
 * calculator does.
 *
 * **Validates: Requirements 8.2, 8.6, 8.10**
 */
@OptIn(io.kotest.common.ExperimentalKotest::class)
class ScoreCalculatorTotalsPropertyTest {

    private val config = PropTestConfig(iterations = 1000)

    private fun GameSession.rounds(): IntRange = 1..(roundCount ?: 1)

    // Feature: board-game-score-tracker, Property 18: Totals and subtotals match the scores, and points are conserved
    @Test
    fun subtotals_sum_each_category_over_all_rounds() = runTest {
        checkAll(config, Arb.gameSession()) { session ->
            val result = ScoreCalculator.calculate(session)
            val byPlayer = result.ranked.associateBy { it.player.id }

            byPlayer.keys shouldBe session.players.map { it.id }.toSet()
            for (player in session.players) {
                val subtotals = byPlayer.getValue(player.id).categorySubtotals
                subtotals.keys shouldBe session.categories.map { it.id }.toSet()
                for (category in session.categories) {
                    val expected = session.rounds().sumOf { round ->
                        session.scores[ScoreKey(player.id, category.id, round)] ?: 0
                    }
                    subtotals.getValue(category.id) shouldBe expected
                }
            }
        }
    }

    // Feature: board-game-score-tracker, Property 18: Totals and subtotals match the scores, and points are conserved
    @Test
    fun total_is_sum_of_subtotals_and_of_player_entries() = runTest {
        checkAll(config, Arb.gameSession()) { session ->
            val result = ScoreCalculator.calculate(session)
            for (pr in result.ranked) {
                pr.total shouldBe pr.categorySubtotals.values.sum()
                val expected = session.scores.entries
                    .filter { it.key.playerId == pr.player.id }
                    .sumOf { it.value ?: 0 }
                pr.total shouldBe expected
            }
        }
    }

    // Feature: board-game-score-tracker, Property 18: Totals and subtotals match the scores, and points are conserved
    @Test
    fun points_are_conserved_across_all_players() = runTest {
        checkAll(config, Arb.gameSession()) { session ->
            val result = ScoreCalculator.calculate(session)
            val allPoints = session.scores.values.filterNotNull().sum()
            result.ranked.sumOf { it.total } shouldBe allPoints
        }
    }
}
