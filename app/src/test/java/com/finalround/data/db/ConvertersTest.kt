package com.finalround.data.db

import com.finalround.domain.RoundMode
import com.finalround.domain.SessionStatus
import com.finalround.domain.WinRule
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.Test

class ConvertersTest {
    private val c = Converters()

    @Test
    fun enumsRoundTripByName() {
        RoundMode.entries.forEach { c.toRoundMode(c.fromRoundMode(it)) shouldBe it }
        SessionStatus.entries.forEach { c.toSessionStatus(c.fromSessionStatus(it)) shouldBe it }
        WinRule.entries.forEach { c.toWinRule(c.fromWinRule(it)) shouldBe it }
        c.fromRoundMode(RoundMode.ROUND_BASED) shouldBe "ROUND_BASED"
    }

    @Test
    fun unknownValuesThrow() {
        shouldThrow<IllegalStateException> { c.toRoundMode("round_based") }
        shouldThrow<IllegalStateException> { c.toSessionStatus("DONE") }
        shouldThrow<IllegalStateException> { c.toWinRule("") }
    }
}
