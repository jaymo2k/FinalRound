package com.finalround.domain

import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.longs.shouldBeLessThan
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.RandomSource
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.text.Collator
import java.util.Locale

// Feature: board-game-score-tracker, Property 13: Profile list is alphabetically sorted

/**
 * Property 13: Profile list is alphabetically sorted.
 *
 * For any list of profile summaries, [Sorting.profilesByName] returns a permutation of the
 * input in which every adjacent pair (a, b) satisfies `collator.compare(a.name, b.name) <= 0`.
 * Pairs the collator treats as equal are ordered by id ascending.
 *
 * Names are drawn from a small pool with case and accent variants so collator ties
 * ("apple" / "Apple" at SECONDARY strength) are common.
 *
 * **Validates: Requirements 2.1**
 */
@OptIn(io.kotest.common.ExperimentalKotest::class)
class SortingProfilesPropertyTest {

    private val config = PropTestConfig(iterations = 1000)

    /** Configured as the design says: device-style locale, SECONDARY strength. */
    private fun collator(): Collator = Collator.getInstance(Locale.US).apply {
        strength = Collator.SECONDARY
    }

    private val baseNames = listOf(
        "apple", "Apple", "APPLE", "banana", "Banana", "cafe", "café", "Café",
        "Zebra", "zebra", "123", "Ügo", "ugo", "🎲 Dice", "", "a b", "Catan", "catan",
    )

    /** Lists of size 0..20 with ids drawn from a small range so duplicates and ties occur. */
    private val profileList: Arb<List<ProfileSummary>> = arbitrary { rs: RandomSource ->
        val r = rs.random
        val size = when (r.nextInt(6)) {
            0 -> 0
            1 -> 1
            else -> r.nextInt(2, 21)
        }
        List(size) {
            val name = if (r.nextInt(5) == 0) {
                // Occasional free-form ASCII name for broader coverage.
                String(CharArray(r.nextInt(1, 8)) { "abcXYZ019 "[r.nextInt(10)] })
            } else {
                baseNames[r.nextInt(baseNames.size)]
            }
            ProfileSummary(ProfileId(r.nextLong(1, 1000)), name)
        }
    }

    @Test
    fun profilesByName_returnsSortedPermutation() = runTest {
        checkAll(config, profileList) { input ->
            val collator = collator()
            val sorted = Sorting.profilesByName(input, collator)

            sorted shouldContainExactlyInAnyOrder input

            sorted.zipWithNext().forEach { (a, b) ->
                val cmp = collator.compare(a.name, b.name)
                cmp shouldBeLessThanOrEqual 0
                if (cmp == 0 && a.id != b.id) {
                    a.id.value shouldBeLessThan b.id.value
                }
            }
        }
    }
}
