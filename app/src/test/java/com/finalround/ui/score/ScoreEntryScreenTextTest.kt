package com.finalround.ui.score

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContainIgnoringCase
import org.junit.Test

class ScoreEntryScreenTextTest {

    @Test
    fun `round tab and heading label the displayed round`() {
        ScoreEntryText.roundTab(3) shouldBe "Round 3"
        ScoreEntryText.roundHeading(2, 5) shouldBe "Round 2 of 5"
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
