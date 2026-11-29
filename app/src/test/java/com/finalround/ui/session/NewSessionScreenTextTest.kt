package com.finalround.ui.session

import com.finalround.domain.PlayerCountError
import com.finalround.domain.PlayerNameError
import io.kotest.matchers.shouldBe
import org.junit.Test

class NewSessionScreenTextTest {

    @Test
    fun `error summary pluralizes`() {
        errorSummary(1) shouldBe "Fix 1 error to start"
        errorSummary(3) shouldBe "Fix 3 errors to start"
    }

    @Test
    fun `every name error has distinct text, with the 30 character limit`() {
        val messages = PlayerNameError.entries.map(::nameErrorMessage)
        messages.toSet().size shouldBe PlayerNameError.entries.size
        nameErrorMessage(PlayerNameError.TOO_LONG) shouldBe "Use 30 characters or fewer"
    }

    @Test
    fun `count errors state the 1 to 12 bounds`() {
        countErrorMessage(PlayerCountError.TOO_FEW) shouldBe "Add at least 1 player"
        countErrorMessage(PlayerCountError.TOO_MANY) shouldBe "Use at most 12 players"
    }
}
