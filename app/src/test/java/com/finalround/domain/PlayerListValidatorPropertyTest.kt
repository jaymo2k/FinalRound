package com.finalround.domain

import com.finalround.playerNames
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.util.Locale

/**
 * Property 5: Player list validation matches the reference rules.
 *
 * The expected result is computed by an independent oracle written from the requirements, not by
 * calling into [PlayerListValidator] or [NameRules].
 *
 * **Validates: Requirements 3.2, 3.3, 3.4**
 */
class PlayerListValidatorPropertyTest {

    // Feature: board-game-score-tracker, Property 5: Player list validation matches the reference rules
    @OptIn(io.kotest.common.ExperimentalKotest::class)
    @Test
    fun player_list_validation_matches_the_reference_rules() = runTest {
        checkAll(PropTestConfig(iterations = 1000), Arb.playerNames()) { names ->
            val actual = PlayerListValidator.validate(names)
            val expected = Oracle.validate(names)

            actual.countError shouldBe expected.countError
            actual.nameErrors shouldBe expected.nameErrors
            actual.isValid shouldBe (expected.countError == null && expected.nameErrors.isEmpty())
        }
    }

    /** Reference rules from requirements 3.2–3.4 and design Property 5. */
    private object Oracle {
        private fun cpLen(s: String): Int = s.trim().let { it.codePointCount(0, it.length) }

        private fun key(s: String): String = s.trim().lowercase(Locale.ROOT)

        fun validate(names: List<String>): PlayerValidationResult {
            val countError = when {
                names.size < 1 -> PlayerCountError.TOO_FEW
                names.size > 12 -> PlayerCountError.TOO_MANY
                else -> null
            }

            // Occurrence count of each normalized key among non-blank names.
            val occurrences = names
                .filter { cpLen(it) > 0 }
                .groupingBy { key(it) }
                .eachCount()

            // Documented precedence: EMPTY/TOO_LONG win over DUPLICATE at the same index.
            val nameErrors = buildMap {
                names.forEachIndexed { i, n ->
                    val len = cpLen(n)
                    val error = when {
                        len < 1 -> PlayerNameError.EMPTY
                        len > 30 -> PlayerNameError.TOO_LONG
                        (occurrences[key(n)] ?: 0) > 1 -> PlayerNameError.DUPLICATE
                        else -> null
                    }
                    if (error != null) put(i, error)
                }
            }

            return PlayerValidationResult(countError, nameErrors)
        }
    }
}
