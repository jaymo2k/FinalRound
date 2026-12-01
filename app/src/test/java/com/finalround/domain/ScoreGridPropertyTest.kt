package com.finalround.domain

import com.finalround.gameSession
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test

// Feature: board-game-score-tracker, Property 7: Score grid shows exactly the session's cells in order

/**
 * Property 7: Score grid shows exactly the session's cells in order.
 *
 * For every generated [GameSession], every round in [GameSession.rounds] is checked: the grid
 * has one row per player in player order, each row has one key per category in category order,
 * all for that round. The union of all rounds' cells must equal `session.scores.keys`.
 *
 * **Validates: Requirements 4.1, 4.2, 4.5**
 */
@OptIn(io.kotest.common.ExperimentalKotest::class)
class ScoreGridPropertyTest {

    private val config = PropTestConfig(iterations = 1000)

    @Test
    fun scoreGridShowsExactlyTheSessionsCellsInOrder() = runTest {
        checkAll(config, Arb.gameSession()) { session ->
            val allCells = mutableListOf<ScoreKey>()

            for (round in session.rounds) {
                val grid = ScoreGrid.cellsFor(session, round)

                // One row per player, in player order.
                grid shouldHaveSize session.players.size
                grid.forEachIndexed { rowIndex, row ->
                    val player = session.players[rowIndex]
                    row.map { it.playerId } shouldBe List(session.categories.size) { player.id }
                    // One key per category, in category order.
                    row.map { it.categoryId } shouldBe session.categories.map { it.id }
                    // Every key in the row is for this round.
                    row.map { it.round } shouldBe List(session.categories.size) { round }
                }
                allCells += grid.flatten()
            }

            // No cell repeats across the grid, and together the rounds cover exactly the scores map.
            allCells.toSet() shouldHaveSize allCells.size
            allCells.toSet() shouldBe session.scores.keys
        }
    }
}
