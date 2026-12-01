package com.finalround.domain

import com.finalround.validPlayerNames
import com.finalround.validProfile
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant

/**
 * Property 6: New sessions snapshot the profile and contain a complete empty grid.
 *
 * The expected key set is built independently from the profile and player list, not from
 * [NewSession.rounds] or any other value produced by [SessionFactory].
 *
 * **Validates: Requirements 3.1, 3.5**
 */
class SessionFactoryPropertyTest {

    // Feature: board-game-score-tracker, Property 6: New sessions snapshot the profile and contain a complete empty grid
    @OptIn(io.kotest.common.ExperimentalKotest::class)
    @Test
    fun new_sessions_snapshot_the_profile_and_contain_a_complete_empty_grid() = runTest {
        val createdAt = Instant.ofEpochMilli(1_700_000_000_000)
        checkAll(PropTestConfig(iterations = 1000), Arb.validProfile(), Arb.validPlayerNames()) { profile, names ->
            // Precondition: the generator only yields lists the validator accepts.
            PlayerListValidator.validate(names).isValid shouldBe true

            val session = SessionFactory.create(profile, names, createdAt)

            // 3.1: profile snapshot.
            session.gameName shouldBe profile.name
            session.categoryNames shouldBe profile.categories.map { it.name }
            session.roundMode shouldBe profile.roundMode
            session.roundCount shouldBe profile.roundCount
            session.winRule shouldBe profile.winRule

            // Trimmed player names, in input order.
            session.playerNames shouldBe names.map { it.trim() }

            // 3.5: one empty entry per player × category × round.
            val roundCount = profile.roundCount ?: 1
            val expectedKeys = buildSet {
                for (p in names.indices) for (c in profile.categories.indices) for (r in 1..roundCount) {
                    add(NewScoreKey(p, c, r))
                }
            }
            session.scores.keys shouldBe expectedKeys
            session.scores.size shouldBe names.size * profile.categories.size * roundCount
            session.scores.values.all { it == null } shouldBe true
        }
    }
}
