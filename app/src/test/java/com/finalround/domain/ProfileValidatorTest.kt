package com.finalround.domain

import io.kotest.matchers.shouldBe
import org.junit.Test

class ProfileValidatorTest {

    private fun draft(
        name: String = "Wingspan",
        categories: List<String> = listOf("Birds", "Eggs"),
        mode: RoundMode = RoundMode.SINGLE_TALLY,
        roundCount: String = "",
    ) = ProfileDraft(name, categories, mode, roundCount)

    @Test
    fun valid_draft_has_no_errors() {
        val result = ProfileValidator.validate(draft())
        result.isValid shouldBe true
        result shouldBe ProfileValidationResult(null, null, emptyMap(), null)
    }

    @Test
    fun name_is_trimmed_and_counted_in_code_points() {
        ProfileValidator.validate(draft(name = "   ")).nameError shouldBe NameError.EMPTY
        ProfileValidator.validate(draft(name = "  " + "a".repeat(50) + "  ")).nameError shouldBe null
        ProfileValidator.validate(draft(name = "a".repeat(51))).nameError shouldBe NameError.TOO_LONG
        // 50 emoji = 100 UTF-16 chars but 50 code points.
        ProfileValidator.validate(draft(name = "\uD83C\uDFB2".repeat(50))).nameError shouldBe null
    }

    @Test
    fun category_count_bounds() {
        ProfileValidator.validate(draft(categories = emptyList())).categoryCountError shouldBe CountError.TOO_FEW
        ProfileValidator.validate(draft(categories = (1..30).map { "c$it" })).categoryCountError shouldBe null
        ProfileValidator.validate(draft(categories = (1..31).map { "c$it" })).categoryCountError shouldBe
            CountError.TOO_MANY
    }

    @Test
    fun category_length_errors() {
        val result = ProfileValidator.validate(
            draft(categories = listOf(" ", "x".repeat(40), "x".repeat(41))),
        )
        result.categoryErrors shouldBe mapOf(0 to CategoryError.EMPTY, 2 to CategoryError.TOO_LONG)
        result.isValid shouldBe false
    }

    @Test
    fun every_member_of_duplicate_group_is_marked() {
        val result = ProfileValidator.validate(
            draft(categories = listOf("Birds", " birds ", "Eggs", "BIRDS", "eggs", "Food")),
        )
        result.categoryErrors shouldBe mapOf(
            0 to CategoryError.DUPLICATE,
            1 to CategoryError.DUPLICATE,
            2 to CategoryError.DUPLICATE,
            3 to CategoryError.DUPLICATE,
            4 to CategoryError.DUPLICATE,
        )
    }

    @Test
    fun blank_categories_are_empty_not_duplicate() {
        ProfileValidator.validate(draft(categories = listOf("", "  "))).categoryErrors shouldBe
            mapOf(0 to CategoryError.EMPTY, 1 to CategoryError.EMPTY)
    }

    @Test
    fun round_count_checked_only_when_round_based() {
        ProfileValidator.validate(draft(mode = RoundMode.SINGLE_TALLY, roundCount = "abc")).roundCountError shouldBe
            null

        fun rc(text: String) = ProfileValidator.validate(draft(mode = RoundMode.ROUND_BASED, roundCount = text))
            .roundCountError

        rc("") shouldBe RoundCountError.MISSING
        rc("  ") shouldBe RoundCountError.MISSING
        rc("0") shouldBe RoundCountError.OUT_OF_RANGE
        rc("21") shouldBe RoundCountError.OUT_OF_RANGE
        rc("abc") shouldBe RoundCountError.OUT_OF_RANGE
        rc("1") shouldBe null
        rc(" 20 ") shouldBe null
        // Only ASCII digits 0-9 count; fullwidth and other Unicode digits are rejected.
        rc("１０") shouldBe RoundCountError.OUT_OF_RANGE
        rc("٥") shouldBe RoundCountError.OUT_OF_RANGE
    }
}
