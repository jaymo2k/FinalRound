package com.finalround.domain

import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * Property 12: Stepper increment/decrement round trip.
 *
 * Values are drawn from −9998..9998, the range where neither step hits a clamp boundary.
 * `Arb.int(range)` includes the range endpoints and 0 among its edge cases.
 *
 * **Validates: Requirements 5.8**
 */
@OptIn(io.kotest.common.ExperimentalKotest::class)
class ScoreInputRoundTripPropertyTest {

    private val config = PropTestConfig(iterations = 1000)

    private val unclampedValue: Arb<Int> = Arb.int(ScoreInput.MIN + 1..ScoreInput.MAX - 1)

    // Feature: board-game-score-tracker, Property 12: Stepper increment/decrement round trip
    @Test
    fun increment_then_decrement_returns_the_original_value() = runTest {
        checkAll(config, unclampedValue) { v ->
            ScoreInput.decrement(ScoreInput.increment(v)) shouldBe v
        }
    }

    // Feature: board-game-score-tracker, Property 12: Stepper increment/decrement round trip
    @Test
    fun decrement_then_increment_returns_the_original_value() = runTest {
        checkAll(config, unclampedValue) { v ->
            ScoreInput.increment(ScoreInput.decrement(v)) shouldBe v
        }
    }
}
