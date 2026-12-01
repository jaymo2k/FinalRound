package com.finalround.domain

import com.finalround.validProfile
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.arbitrary.choice
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * Property 4: Edit-form draft round trip.
 *
 * Profiles come from [Arb.Companion.validProfile], both saved (with id) and unsaved (null id),
 * covering either Round_Mode, 1..30 categories, boundary name lengths, and emoji.
 *
 * **Validates: Requirements 2.2**
 */
@OptIn(io.kotest.common.ExperimentalKotest::class)
class ProfileDraftMapperPropertyTest {

    private val config = PropTestConfig(iterations = 1000)

    private val profiles: Arb<GameProfile> =
        Arb.choice(Arb.validProfile(withId = true), Arb.validProfile(withId = false))

    // Feature: board-game-score-tracker, Property 4: Edit-form draft round trip
    @Test
    fun toProfile_of_toDraft_returns_the_original_profile_and_the_draft_is_valid() = runTest {
        checkAll(config, profiles) { p ->
            val draft = ProfileDraftMapper.toDraft(p)

            val result = ProfileValidator.validate(draft)
            result shouldBe ProfileValidationResult(
                nameError = null,
                categoryCountError = null,
                categoryErrors = emptyMap(),
                roundCountError = null,
            )
            result.isValid shouldBe true

            ProfileDraftMapper.toProfile(draft, p.id, p.categories.map { it.id }) shouldBe p
        }
    }
}
