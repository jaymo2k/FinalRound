package com.finalround.domain

import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.RandomSource
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * Property 11: Stepper moves by one and stays in range.
 *
 * The generator draws from {null} ∪ −9999..9999 and is biased toward null, 0, and the
 * values at and next to both range boundaries so clamping is exercised every run.
 *
 * **Validates: Requirements 5.2, 5.3, 5.4, 5.5**
 */
@OptIn(io.kotest.common.ExperimentalKotest::class)
class ScoreInputStepperPropertyTest {

    private val config = PropTestConfig(iterations = 1000)

    private val edgeValues: List<Int?> = listOf(
        null, 0, 1, -1,
        ScoreInput.MAX, ScoreInput.MAX - 1,
        ScoreInput.MIN, ScoreInput.MIN + 1,
    )

    /** Current Score_Entry value: null (empty cell) or an integer in −9999..9999. */
    private val currentValue: Arb<Int?> = arbitrary { rs: RandomSource ->
        val r = rs.random
        if (r.nextInt(4) == 0) {
            edgeValues[r.nextInt(edgeValues.size)]
        } else {
            r.nextInt(ScoreInput.MIN, ScoreInput.MAX + 1)
        }
    }

    // Feature: board-game-score-tracker, Property 11: Stepper moves by one and stays in range
    @Test
    fun increment_and_decrement_move_by_one_and_clamp_to_range() = runTest {
        checkAll(config, currentValue) { current ->
            val base = current ?: 0
            val up = ScoreInput.increment(current)
            val down = ScoreInput.decrement(current)

            up shouldBe minOf(base + 1, ScoreInput.MAX)
            down shouldBe maxOf(base - 1, ScoreInput.MIN)
            up shouldBeInRange ScoreInput.MIN..ScoreInput.MAX
            down shouldBeInRange ScoreInput.MIN..ScoreInput.MAX
        }
    }
}
