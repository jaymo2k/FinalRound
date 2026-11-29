package com.finalround.domain

import io.kotest.matchers.shouldBe
import org.junit.Test

class NameRulesTest {

    @Test
    fun normalize_trims_and_lowercases() {
        NameRules.normalize("  Green Card POINTS \t") shouldBe "green card points"
        NameRules.normalize("Alice") shouldBe NameRules.normalize(" alice ")
    }

    @Test
    fun normalize_uses_root_locale() {
        // Turkish locale would map "I" to dotless "ı"; ROOT must not.
        NameRules.normalize("TITLE") shouldBe "title"
    }

    @Test
    fun length_counts_code_points() {
        NameRules.length("abc") shouldBe 3
        NameRules.length("\uD83C\uDFB2") shouldBe 1 // 🎲 is a surrogate pair
        NameRules.length("") shouldBe 0
    }

    @Test
    fun trimmedLength_ignores_surrounding_whitespace() {
        NameRules.trimmedLength("  \uD83C\uDFB2 ab  ") shouldBe 4
        NameRules.trimmedLength("   ") shouldBe 0
    }
}
