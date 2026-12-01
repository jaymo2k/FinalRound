package com.finalround.domain

import com.finalround.scoreText
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.RandomSource
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.choice
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.math.BigInteger

/**
 * Property 9: Score parsing accepts exactly the valid integers.
 *
 * The expected result comes from an independent oracle built on the design's reference pattern
 * `^\s*[+-]?[0-9]+\s*$` and [BigInteger] arithmetic, so it never calls into [ScoreInput].
 *
 * **Validates: Requirements 5.1, 5.6**
 */
class ScoreInputParsePropertyTest {

    // Feature: board-game-score-tracker, Property 9: Score parsing accepts exactly the valid integers
    @OptIn(io.kotest.common.ExperimentalKotest::class)
    @Test
    fun score_parsing_accepts_exactly_the_valid_integers() = runTest {
        val inputs = Arb.choice(Arb.scoreText(), formattedInRange(), formattedAnyInteger(), looseText())
        checkAll(PropTestConfig(iterations = 1000), inputs) { text ->
            ScoreInput.parse(text) shouldBe Oracle.parse(text)
        }
    }

    /** Reference rules from requirements 5.1, 5.6 and design Property 9. */
    private object Oracle {
        // Java's default \s is ASCII whitespace only: [ \t\n\x0B\f\r].
        private val INTEGER = Regex("""\s*([+-]?)([0-9]+)\s*""")
        private val BLANK = Regex("""\s*""")
        private val MIN = BigInteger.valueOf(-9999)
        private val MAX = BigInteger.valueOf(9999)

        fun parse(text: String): ScoreInput.ParseResult {
            // Blank means ASCII whitespace only, like the design's `\s`; NBSP-only text is not blank.
            if (BLANK.matches(text)) return ScoreInput.ParseResult.Valid(null)
            val match = INTEGER.matchEntire(text) ?: return ScoreInput.ParseResult.NotInteger
            val (sign, digits) = match.destructured
            val magnitude = BigInteger(digits)
            val value = if (sign == "-") magnitude.negate() else magnitude
            return if (value in MIN..MAX) {
                ScoreInput.ParseResult.Valid(value.toInt())
            } else {
                ScoreInput.ParseResult.OutOfRange
            }
        }
    }

    private companion object {
        val ASCII_WHITESPACE = listOf("", "", " ", "  ", "\t", "\n", " \t ")

        fun RandomSource.pad(s: String): String =
            ASCII_WHITESPACE.random(random) + s + ASCII_WHITESPACE.random(random)

        /** v in −9999..9999 written with optional whitespace, leading zeros, or a leading '+'. */
        fun formattedInRange(): Arb<String> = arbitrary { rs ->
            val r = rs.random
            val v = when (r.nextInt(5)) {
                0 -> listOf(-9999, 9999, 0, -1, 1).random(r)
                else -> r.nextInt(-9999, 10000)
            }
            val sign = if (v < 0) "-" else if (r.nextBoolean()) "+" else ""
            val zeros = "0".repeat(r.nextInt(0, 4))
            rs.pad(sign + zeros + kotlin.math.abs(v).toString())
        }

        /** Arbitrary signed integers near and far outside the range, including huge digit strings. */
        fun formattedAnyInteger(): Arb<String> = arbitrary { rs ->
            val r = rs.random
            val magnitude = when (r.nextInt(4)) {
                0 -> (r.nextInt(9999, 10002)).toString() // around the boundary
                1 -> r.nextLong(0, Long.MAX_VALUE).toString()
                else -> BigInteger(r.nextInt(1, 200), java.util.Random(r.nextLong())).toString()
            }
            val sign = listOf("", "+", "-").random(r)
            val zeros = "0".repeat(r.nextInt(0, 3))
            rs.pad(sign + zeros + magnitude)
        }

        /** Short strings from a pool of digits, signs, whitespace, separators, and non-ASCII digits. */
        private val POOL = listOf(
            "0", "1", "5", "9", "-", "+", " ", "\t", ".", ",", "e", "a", "x",
            "−", "１", "٣", "\u00A0", "🎲",
        )

        fun looseText(): Arb<String> = arbitrary { rs ->
            val r = rs.random
            (0 until r.nextInt(0, 9)).joinToString("") { POOL.random(r) }
        }
    }
}
