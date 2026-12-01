package com.finalround.domain

import io.kotest.matchers.maps.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.Test

class PlayerListValidatorTest {

    @Test
    fun valid_list_has_no_errors() {
        val result = PlayerListValidator.validate(listOf("Alice", " Bob ", "\uD83C\uDFB2"))
        result.countError shouldBe null
        result.nameErrors.shouldBeEmpty()
        result.isValid shouldBe true
    }

    @Test
    fun count_bounds() {
        PlayerListValidator.validate(emptyList()).countError shouldBe PlayerCountError.TOO_FEW
        PlayerListValidator.validate(listOf("A")).countError shouldBe null
        PlayerListValidator.validate((1..12).map { "P$it" }).countError shouldBe null
        val tooMany = PlayerListValidator.validate((1..13).map { "P$it" })
        tooMany.countError shouldBe PlayerCountError.TOO_MANY
        tooMany.isValid shouldBe false
    }

    @Test
    fun name_length_uses_trimmed_code_points() {
        val result = PlayerListValidator.validate(
            listOf(
                "   ",
                "a".repeat(30),
                "a".repeat(31),
                "  " + "\uD83C\uDFB2".repeat(30) + "  ", // 30 emoji = 30 code points
            ),
        )
        result.nameErrors shouldBe mapOf(
            0 to PlayerNameError.EMPTY,
            2 to PlayerNameError.TOO_LONG,
        )
    }

    @Test
    fun duplicates_are_case_insensitive_and_mark_every_member() {
        val result = PlayerListValidator.validate(listOf("Alice", "Bob", " alice", "ALICE ", ""))
        result.nameErrors shouldBe mapOf(
            0 to PlayerNameError.DUPLICATE,
            2 to PlayerNameError.DUPLICATE,
            3 to PlayerNameError.DUPLICATE,
            4 to PlayerNameError.EMPTY,
        )
        result.isValid shouldBe false
    }

    @Test
    fun multiple_blanks_are_empty_not_duplicate() {
        val result = PlayerListValidator.validate(listOf("", "  "))
        result.nameErrors shouldBe mapOf(0 to PlayerNameError.EMPTY, 1 to PlayerNameError.EMPTY)
    }
}
