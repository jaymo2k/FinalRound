package com.finalround.domain

import com.finalround.Limits
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.string.shouldNotContain
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.RandomSource
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * Property 8: Accessibility labels name the player, category, and action.
 *
 * Names are non-blank, trimmed, and mix ASCII letters, digits, accented letters, emoji, and
 * interior spaces. Rounds are null (single-tally) or 1..20, biased to the boundaries.
 *
 * **Validates: Requirements 4.4, 5.7**
 */
@OptIn(io.kotest.common.ExperimentalKotest::class)
class A11yLabelsPropertyTest {

    private val config = PropTestConfig(iterations = 1000)

    private val pieces = listOf(
        "a", "Z", "q", "M", "7", "0", "é", "Ü", "ñ", "Ø", "😀", "🎲", "🏆",
    )

    /**
     * Pieces cannot spell "Increase", "Decrease", or ", round ", so those checks are meaningful.
     * A non-blank trimmed name of 1..[max] code points; interior spaces allowed. */
    private fun name(max: Int): Arb<String> = arbitrary { rs: RandomSource ->
        val r = rs.random
        val len = when (r.nextInt(5)) {
            0 -> 1
            1 -> max
            else -> r.nextInt(1, max + 1)
        }
        buildString {
            for (i in 0 until len) {
                val interior = i in 1 until len - 1
                append(if (interior && r.nextInt(6) == 0) " " else pieces[r.nextInt(pieces.size)])
            }
        }
    }

    private val round: Arb<Int?> = arbitrary { rs: RandomSource ->
        val r = rs.random
        when (r.nextInt(6)) {
            0, 1 -> null
            2 -> 1
            3 -> Limits.ROUND_COUNT_MAX
            else -> r.nextInt(1, Limits.ROUND_COUNT_MAX + 1)
        }
    }

    // Feature: board-game-score-tracker, Property 8: Accessibility labels name the player, category, and action
    @Test
    fun labels_name_the_player_category_round_and_action() = runTest {
        checkAll(
            config,
            name(Limits.PLAYER_NAME_MAX),
            name(Limits.CATEGORY_NAME_MAX),
            round,
        ) { player, category, k ->
            val cell = A11yLabels.cell(player, category, k)
            cell shouldContain player
            cell shouldContain category
            if (k != null) {
                cell shouldEndWith ", round $k"
            } else {
                cell shouldNotContain ", round "
            }

            val up = A11yLabels.increment(player, category)
            val down = A11yLabels.decrement(player, category)
            for (label in listOf(up, down)) {
                label shouldContain player
                label shouldContain category
            }
            up shouldContain "Increase"
            up shouldNotContain "Decrease"
            down shouldContain "Decrease"
            down shouldNotContain "Increase"
            up shouldNotBe down
        }
    }
}
