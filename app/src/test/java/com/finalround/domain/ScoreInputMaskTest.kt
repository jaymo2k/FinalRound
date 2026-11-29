package com.finalround.domain

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.property.Arb
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** The score field input mask: digits, one leading '-', at most four digits. */
class ScoreInputMaskTest {

    @Test
    fun `allows up to four digits with an optional leading minus`() {
        ScoreInput.mask("") shouldBe ""
        ScoreInput.mask("9999") shouldBe "9999"
        ScoreInput.mask("-9999") shouldBe "-9999"
        ScoreInput.mask("-") shouldBe "-"
        ScoreInput.mask("0042") shouldBe "0042"
    }

    @Test
    fun `rejects a fifth digit`() {
        ScoreInput.mask("10000") shouldBe null
        ScoreInput.mask("-12345") shouldBe null
    }

    @Test
    fun `drops everything except digits and a leading minus`() {
        ScoreInput.mask("1.5") shouldBe "15"
        ScoreInput.mask("1,234") shouldBe "1234"
        ScoreInput.mask(" 12 ") shouldBe "12"
        ScoreInput.mask("+7") shouldBe "7"
        ScoreInput.mask("1-2") shouldBe "12"
        ScoreInput.mask("--3") shouldBe "-3"
        ScoreInput.mask("abc") shouldBe ""
        ScoreInput.mask("١٢") shouldBe "" // Non-ASCII digits are dropped.
    }

    @Test
    fun `masked text is always in range or a lone minus`() = runTest {
        checkAll(Arb.string(0..12)) { raw ->
            val masked = ScoreInput.mask(raw) ?: return@checkAll
            if (masked != "-") ScoreInput.parse(masked).shouldBeInstanceOf<ScoreInput.ParseResult.Valid>()
        }
    }

    @Test
    fun `cell ignores input the mask rejects`() {
        val state = ScoreCellState.of(1234)
        ScoreCellState.onInput(state, "12345") shouldBe state

        val typed = ScoreCellState.onInput(ScoreCellState.of(null), "12a")
        typed.text shouldBe "12"
        typed.storedValue shouldBe 12
        typed.error shouldBe null
    }
}
