package com.finalround

import com.finalround.domain.NameRules
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoreKey
import com.finalround.domain.WinRule
import io.kotest.common.ExperimentalKotest
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** Checks that the shared generators produce what the property tests rely on. */
@OptIn(ExperimentalKotest::class)
class GeneratorsSanityTest {

    private val config = PropTestConfig(iterations = 500)

    @Test
    fun profileDraft_covers_boundaries() = runTest {
        val nameLengths = HashSet<Int>()
        val categoryCounts = HashSet<Int>()
        val categoryLengths = HashSet<Int>()
        var withDuplicates = 0
        var padded = 0
        val roundModes = HashSet<RoundMode>()
        checkAll(config, Arb.profileDraft()) { d ->
            nameLengths += NameRules.trimmedLength(d.name)
            categoryCounts += d.categoryNames.size
            d.categoryNames.forEach { categoryLengths += NameRules.trimmedLength(it) }
            val normalized = d.categoryNames.map(NameRules::normalize)
            if (normalized.size != normalized.toSet().size) withDuplicates++
            if (d.name != d.name.trim()) padded++
            roundModes += d.roundMode
        }
        nameLengths.containsAll(listOf(0, 1, 50, 51)) shouldBe true
        categoryCounts.containsAll(listOf(0, 1, 30, 31)) shouldBe true
        categoryLengths.containsAll(listOf(0, 1, 40, 41)) shouldBe true
        withDuplicates shouldBeGreaterThan 0
        padded shouldBeGreaterThan 0
        roundModes shouldBe RoundMode.entries.toSet()
    }

    @Test
    fun validProfile_satisfies_rules() = runTest {
        val winRules = HashSet<WinRule>()
        checkAll(config, Arb.validProfile()) { p ->
            p.id.shouldNotBeNull()
            NameRules.trimmedLength(p.name) shouldBeInRange 1..50
            p.categories.size shouldBeInRange 1..30
            p.categories.forEach { NameRules.trimmedLength(it.name) shouldBeInRange 1..40 }
            p.categories.map { NameRules.normalize(it.name) }.toSet().size shouldBe p.categories.size
            p.categories.map { it.id }.toSet().size shouldBe p.categories.size
            if (p.roundMode == RoundMode.ROUND_BASED) {
                p.roundCount.shouldNotBeNull() shouldBeInRange 1..20
            } else {
                p.roundCount.shouldBeNull()
            }
            winRules += p.winRule
        }
        winRules shouldBe WinRule.entries.toSet()
        checkAll(PropTestConfig(iterations = 50), Arb.validProfile(withId = false)) { it.id.shouldBeNull() }
    }

    @Test
    fun playerNames_cover_boundaries() = runTest {
        val sizes = HashSet<Int>()
        val lengths = HashSet<Int>()
        var withDuplicates = 0
        checkAll(config, Arb.playerNames()) { names ->
            sizes += names.size
            names.forEach { lengths += NameRules.trimmedLength(it) }
            val normalized = names.map(NameRules::normalize)
            if (normalized.size != normalized.toSet().size) withDuplicates++
        }
        sizes.containsAll(listOf(0, 1, 12, 13)) shouldBe true
        lengths.containsAll(listOf(0, 1, 30, 31)) shouldBe true
        withDuplicates shouldBeGreaterThan 0
    }

    @Test
    fun validPlayerNames_satisfy_rules() = runTest {
        checkAll(config, Arb.validPlayerNames()) { names ->
            names.size shouldBeInRange 1..12
            names.forEach { NameRules.trimmedLength(it) shouldBeInRange 1..30 }
            names.map(NameRules::normalize).toSet().size shouldBe names.size
        }
    }

    @Test
    fun gameSession_has_complete_grid() = runTest {
        checkAll(config, Arb.gameSession()) { s ->
            s.players.size shouldBeInRange 1..12
            s.categories.size shouldBeInRange 1..30
            if (s.roundMode == RoundMode.ROUND_BASED) {
                s.roundCount.shouldNotBeNull() shouldBeInRange 1..20
            } else {
                s.roundCount.shouldBeNull()
            }
            s.players.map { it.id }.toSet().size shouldBe s.players.size
            s.categories.map { it.id }.toSet().size shouldBe s.categories.size
            val expected = buildSet {
                for (p in s.players) for (c in s.categories) for (r in s.rounds) add(ScoreKey(p.id, c.id, r))
            }
            s.scores.keys shouldBe expected
            s.scores.values.filterNotNull().forEach { it shouldBeInRange -9999..9999 }
        }
    }

    @Test
    fun tieBiased_gameSession_shares_top_total() = runTest {
        checkAll(config, Arb.gameSession(tieBiased = true)) { s ->
            if (s.players.size >= 2) {
                val totals = s.players.map { p ->
                    s.scores.filterKeys { it.playerId == p.id }.values.sumOf { it ?: 0 }
                }
                val best = if (s.winRule == WinRule.LOWEST_WINS) totals.min() else totals.max()
                totals.count { it == best } shouldBeGreaterThan 1
            }
        }
    }

    @Test
    fun scoreText_covers_each_kind() = runTest {
        val intPattern = Regex("^\\s*[+-]?\\d+\\s*$")
        var valid = 0
        var outOfRange = 0
        var blank = 0
        var notInteger = 0
        checkAll(PropTestConfig(iterations = 1000), Arb.scoreText()) { t ->
            when {
                t.isBlank() -> blank++
                !intPattern.matches(t) -> notInteger++
                t.trim().trimStart('+', '-').trimStart('0').length > 4 -> outOfRange++
                else -> valid++
            }
        }
        valid shouldBeGreaterThan 0
        outOfRange shouldBeGreaterThan 0
        blank shouldBeGreaterThan 0
        notInteger shouldBeGreaterThan 0
    }
}
