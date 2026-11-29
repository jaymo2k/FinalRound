package com.finalround.domain

import io.kotest.matchers.shouldBe
import org.junit.Test

/** Regression anchors for Stepper boundaries and parse edge cases (Requirements 5.4, 5.5, 5.6). */
class ScoreInputTest {

    @Test
    fun increment_on_empty_cell_gives_one() {
        ScoreInput.increment(null) shouldBe 1
    }

    @Test
    fun decrement_on_empty_cell_gives_minus_one() {
        ScoreInput.decrement(null) shouldBe -1
    }

    @Test
    fun increment_at_max_stays_at_max() {
        ScoreInput.increment(9999) shouldBe 9999
    }

    @Test
    fun decrement_at_min_stays_at_min() {
        ScoreInput.decrement(-9999) shouldBe -9999
    }

    @Test
    fun lone_minus_sign_is_not_an_integer() {
        ScoreInput.parse("-") shouldBe ScoreInput.ParseResult.NotInteger
    }

    @Test
    fun thirty_digit_string_is_out_of_range() {
        ScoreInput.parse("1".repeat(30)) shouldBe ScoreInput.ParseResult.OutOfRange
    }
}
