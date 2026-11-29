package com.finalround.domain

import com.finalround.profileDraft
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.util.Locale

/**
 * Property 1: Profile validation matches the reference rules.
 *
 * The expected result is computed by an independent oracle written from the requirements, not by
 * calling into [ProfileValidator] or [NameRules].
 *
 * **Validates: Requirements 1.2, 1.3, 1.4, 1.5, 1.7, 1.10**
 */
class ProfileValidatorPropertyTest {

    // Feature: board-game-score-tracker, Property 1: Profile validation matches the reference rules
    @OptIn(io.kotest.common.ExperimentalKotest::class)
    @Test
    fun profile_validation_matches_the_reference_rules() = runTest {
        checkAll(PropTestConfig(iterations = 1000), Arb.profileDraft()) { draft ->
            val actual = ProfileValidator.validate(draft)
            val expected = Oracle.validate(draft)

            actual.nameError shouldBe expected.nameError
            actual.categoryCountError shouldBe expected.categoryCountError
            actual.categoryErrors shouldBe expected.categoryErrors
            actual.roundCountError shouldBe expected.roundCountError
            actual.isValid shouldBe (
                expected.nameError == null &&
                    expected.categoryCountError == null &&
                    expected.categoryErrors.isEmpty() &&
                    expected.roundCountError == null
                )
        }
    }

    /** Replays the seed that found fullwidth Round_Count digits ("１０") being accepted. */
    @OptIn(io.kotest.common.ExperimentalKotest::class)
    @Test
    fun profile_validation_matches_the_reference_rules_regression_seed() = runTest {
        checkAll(PropTestConfig(seed = 4752892145199099218L, iterations = 1000), Arb.profileDraft()) { draft ->
            ProfileValidator.validate(draft) shouldBe Oracle.validate(draft)
        }
    }

    /** Reference rules from requirements 1.2–1.7 and design Property 1. */
    private object Oracle {
        private val ASCII_INTEGER = Regex("[+-]?[0-9]+")

        private fun cpLen(s: String): Int = s.trim().let { it.codePointCount(0, it.length) }

        private fun key(s: String): String = s.trim().lowercase(Locale.ROOT)

        fun validate(draft: ProfileDraft): ProfileValidationResult {
            val nameLen = cpLen(draft.name)
            val nameError = when {
                nameLen < 1 -> NameError.EMPTY
                nameLen > 50 -> NameError.TOO_LONG
                else -> null
            }

            val count = draft.categoryNames.size
            val countError = when {
                count < 1 -> CountError.TOO_FEW
                count > 30 -> CountError.TOO_MANY
                else -> null
            }

            // Occurrence count of each normalized key among non-blank names.
            val occurrences = draft.categoryNames
                .filter { cpLen(it) > 0 }
                .groupingBy { key(it) }
                .eachCount()

            // Documented precedence: EMPTY/TOO_LONG win over DUPLICATE at the same index.
            val categoryErrors = buildMap {
                draft.categoryNames.forEachIndexed { i, n ->
                    val len = cpLen(n)
                    val error = when {
                        len < 1 -> CategoryError.EMPTY
                        len > 40 -> CategoryError.TOO_LONG
                        (occurrences[key(n)] ?: 0) > 1 -> CategoryError.DUPLICATE
                        else -> null
                    }
                    if (error != null) put(i, error)
                }
            }

            val roundCountError = if (draft.roundMode == RoundMode.ROUND_BASED) {
                val t = draft.roundCountText.trim()
                when {
                    t.isEmpty() -> RoundCountError.MISSING
                    !ASCII_INTEGER.matches(t) -> RoundCountError.OUT_OF_RANGE
                    // Bound the digit count so very long input cannot overflow.
                    t.trimStart('+', '-').trimStart('0').length > 2 -> RoundCountError.OUT_OF_RANGE
                    t.toInt() !in 1..20 -> RoundCountError.OUT_OF_RANGE
                    else -> null
                }
            } else {
                null
            }

            return ProfileValidationResult(nameError, countError, categoryErrors, roundCountError)
        }
    }
}
