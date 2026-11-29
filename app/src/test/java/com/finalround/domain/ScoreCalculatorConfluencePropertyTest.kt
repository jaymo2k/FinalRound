package com.finalround.domain

import com.finalround.gameSession
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.arbitrary.choice
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.random.Random

/**
 * Property 22: Reordering players or categories does not change results.
 *
 * For any [GameSession] and any permutations of its `players` and `categories` lists,
 * calculating on the reordered session yields the same total for each player id and the same
 * `winners` set as calculating on the original.
 *
 * **Validates: Requirements 8.11**
 */
class ScoreCalculatorConfluencePropertyTest {

    // Feature: board-game-score-tracker, Property 22: Reordering players or categories does not change results
    @OptIn(io.kotest.common.ExperimentalKotest::class)
    @Test
    fun reordering_players_or_categories_does_not_change_results() = runTest {
        // Mix in tie-biased sessions so multi-winner outcomes are exercised often.
        val sessions = Arb.choice(Arb.gameSession(), Arb.gameSession(tieBiased = true))
        checkAll(PropTestConfig(iterations = 1000), sessions, Arb.long()) { session, permutationSeed ->
            // Permutations derived from a generated seed, so failures reproduce from the Kotest seed.
            val random = Random(permutationSeed)
            val reordered = session.copy(
                players = session.players.shuffled(random),
                categories = session.categories.shuffled(random),
            )

            val original = ScoreCalculator.calculate(session)
            val permuted = ScoreCalculator.calculate(reordered)

            val originalTotals = original.ranked.associate { it.player.id to it.total }
            val permutedTotals = permuted.ranked.associate { it.player.id to it.total }
            permutedTotals shouldBe originalTotals
            permuted.winners shouldBe original.winners
        }
    }
}
