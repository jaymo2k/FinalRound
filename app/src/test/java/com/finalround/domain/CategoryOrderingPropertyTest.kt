package com.finalround.domain

import com.finalround.Limits
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.RandomSource
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * Property 3: Category reordering is a reversible permutation.
 *
 * Lists are drawn from a small alphabet so duplicate elements are common, and sizes span
 * 0..[Limits.CATEGORIES_MAX] + 1 so empty and single-element lists are covered.
 *
 * **Validates: Requirements 1.6**
 */
@OptIn(io.kotest.common.ExperimentalKotest::class)
class CategoryOrderingPropertyTest {

    private val config = PropTestConfig(iterations = 1000)

    /** Lists of size 0..31 with sizes biased to 0, 1 and 2; elements from a 5-letter alphabet. */
    private val categoryList: Arb<List<String>> = arbitrary { rs: RandomSource ->
        val r = rs.random
        val size = when (r.nextInt(8)) {
            0 -> 0
            1 -> 1
            2 -> 2
            3 -> Limits.CATEGORIES_MAX
            else -> r.nextInt(0, Limits.CATEGORIES_MAX + 2)
        }
        List(size) { "abcde"[r.nextInt(5)].toString() }
    }

    /** A list with at least two elements and an index i with 0 < i < size. */
    private val listWithInteriorIndex: Arb<Pair<List<String>, Int>> = arbitrary { rs: RandomSource ->
        val r = rs.random
        val size = if (r.nextInt(4) == 0) 2 else r.nextInt(2, Limits.CATEGORIES_MAX + 2)
        val list = List(size) { "abcde"[r.nextInt(5)].toString() }
        val i = when (r.nextInt(4)) {
            0 -> 1
            1 -> size - 1
            else -> r.nextInt(1, size)
        }
        list to i
    }

    // Feature: board-game-score-tracker, Property 3: Category reordering is a reversible permutation
    @Test
    fun moveUp_swaps_with_previous_and_moveDown_reverses_it() = runTest {
        checkAll(config, listWithInteriorIndex) { (list, i) ->
            val moved = CategoryOrdering.moveUp(list, i)

            moved.size shouldBe list.size
            moved shouldContainExactlyInAnyOrder list
            moved[i - 1] shouldBe list[i]
            moved[i] shouldBe list[i - 1]
            for (k in list.indices) if (k != i && k != i - 1) moved[k] shouldBe list[k]

            CategoryOrdering.moveDown(moved, i - 1) shouldBe list
        }
    }

    // Feature: board-game-score-tracker, Property 3: Category reordering is a reversible permutation
    @Test
    fun moveDown_swaps_with_next_and_moveUp_reverses_it() = runTest {
        checkAll(config, listWithInteriorIndex) { (list, i) ->
            val j = i - 1 // 0 <= j < lastIndex
            val moved = CategoryOrdering.moveDown(list, j)

            moved shouldContainExactlyInAnyOrder list
            moved[j] shouldBe list[j + 1]
            moved[j + 1] shouldBe list[j]
            for (k in list.indices) if (k != j && k != j + 1) moved[k] shouldBe list[k]

            CategoryOrdering.moveUp(moved, j + 1) shouldBe list
        }
    }

    // Feature: board-game-score-tracker, Property 3: Category reordering is a reversible permutation
    @Test
    fun moving_first_up_or_last_down_is_a_no_op() = runTest {
        checkAll(config, categoryList) { list ->
            CategoryOrdering.moveUp(list, 0) shouldBe list
            CategoryOrdering.moveDown(list, list.lastIndex) shouldBe list
        }
    }
}
