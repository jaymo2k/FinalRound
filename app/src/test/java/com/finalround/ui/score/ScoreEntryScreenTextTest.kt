package com.finalround.ui.score

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContainIgnoringCase
import org.junit.Test

class ScoreEntryScreenTextTest {

    @Test
    fun `round heading and subtotal labels name the round`() {
        ScoreEntryText.roundHeading(2, 5) shouldBe "Round 2 of 5"
        ScoreEntryText.subtotalRow(1) shouldBe "Round 1 subtotal"
        ScoreEntryText.subtotalCell("Ada", 2, 14) shouldBe "Ada, round 2 subtotal 14"
    }

    @Test
    fun `empty entry prompt states the count`() {
        ScoreEntryText.emptyEntries(4) shouldBe "4 scores are empty. Empty scores count as 0."
        ScoreEntryText.emptyEntries(1) shouldBe "1 score is empty. Empty scores count as 0."
    }

    @Test
    fun `fixed labels match the spec and never mention totals`() {
        ScoreEntryText.WHO_WON shouldBe "Who Won"
        ScoreEntryText.CONTINUE shouldBe "Continue"
        ScoreEntryText.BACK_TO_SCORES shouldBe "Back to scores"
        ScoreEntryText.RETRY shouldBe "Retry"
        listOf(
            ScoreEntryText.DEFAULT_TITLE,
            ScoreEntryText.CATEGORY_COLUMN,
            ScoreEntryText.WHO_WON,
            ScoreEntryText.EMPTY_DIALOG_TITLE,
        ).forEach { it shouldNotContainIgnoringCase "total" }
    }
}
