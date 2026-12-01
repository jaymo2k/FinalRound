package com.finalround.domain

import com.finalround.Limits
import com.finalround.scoreText
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.RandomSource
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * Property 10: Invalid typed input keeps the last valid value.
 *
 * Starting states always hold a valid stored value (null or −9999..9999). They are either a
 * clean cell from [ScoreCellState.of] or a cell already showing invalid text with an error, so
 * consecutive invalid edits are covered too. Typed text comes from the shared [scoreText]
 * generator, which mixes valid, out-of-range, partial, blank, and junk input.
 *
 * **Validates: Requirements 5.6**
 */
@OptIn(io.kotest.common.ExperimentalKotest::class)
class ScoreCellStatePropertyTest {

    private val config = PropTestConfig(iterations = 1000)

    private val storedValue: Arb<Int?> = arbitrary { rs: RandomSource ->
        val r = rs.random
        when (r.nextInt(8)) {
            0 -> null
            1 -> 0
            2 -> Limits.SCORE_MAX
            3 -> Limits.SCORE_MIN
            else -> r.nextInt(Limits.SCORE_MIN, Limits.SCORE_MAX + 1)
        }
    }

    /** A state with a valid stored value: clean, or already showing rejected text with an error. */
    private val startState: Arb<ScoreCellState> = arbitrary { rs: RandomSource ->
        val r = rs.random
        val stored = storedValue.sample(rs).value
        if (r.nextBoolean()) {
            ScoreCellState.of(stored)
        } else {
            val (badText, error) = listOf(
                "abc" to ScoreCellError.NOT_INTEGER,
                "-" to ScoreCellError.NOT_INTEGER,
                "1.5" to ScoreCellError.NOT_INTEGER,
                "10000" to ScoreCellError.OUT_OF_RANGE,
                "-123456789012345" to ScoreCellError.OUT_OF_RANGE,
            ).random(r)
            ScoreCellState(badText, stored, error)
        }
    }

    // Feature: board-game-score-tracker, Property 10: Invalid typed input keeps the last valid value
    @Test
    fun invalid_text_keeps_stored_value_and_valid_text_replaces_it() = runTest {
        checkAll(config, startState, Arb.scoreText()) { state, text ->
            val next = ScoreCellState.onTextChanged(state, text)

            // The field always shows exactly what was typed.
            next.text shouldBe text

            when (val parsed = ScoreInput.parse(text)) {
                is ScoreInput.ParseResult.Valid -> {
                    next.storedValue shouldBe parsed.value
                    next.error.shouldBeNull()
                }
                ScoreInput.ParseResult.NotInteger -> {
                    next.storedValue shouldBe state.storedValue
                    next.error shouldBe ScoreCellError.NOT_INTEGER
                    ScoreCellState.shouldCommit(state, next) shouldBe false
                }
                ScoreInput.ParseResult.OutOfRange -> {
                    next.storedValue shouldBe state.storedValue
                    next.error shouldBe ScoreCellError.OUT_OF_RANGE
                    ScoreCellState.shouldCommit(state, next) shouldBe false
                }
            }
        }
    }

    // Feature: board-game-score-tracker, Property 10: Invalid typed input keeps the last valid value
    @Test
    fun focus_loss_after_invalid_text_restores_stored_value_and_clears_error() = runTest {
        checkAll(config, startState, Arb.scoreText()) { state, text ->
            val typed = ScoreCellState.onTextChanged(state, text)
            val blurred = ScoreCellState.onFocusLost(typed)

            if (typed.error != null) {
                blurred shouldBe ScoreCellState.of(state.storedValue)
            } else {
                // Valid input is left as typed on focus loss.
                blurred shouldBe typed
            }
            blurred.error.shouldBeNull()
        }
    }
}
