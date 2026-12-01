package com.finalround.domain

import io.kotest.matchers.shouldBe
import org.junit.Test

class SessionNameRulesTest {

    @Test
    fun `blank names normalize to null and are never too long`() {
        SessionNameRules.normalize(null) shouldBe null
        SessionNameRules.normalize("") shouldBe null
        SessionNameRules.normalize(" \t ") shouldBe null
        SessionNameRules.isTooLong("   ") shouldBe false
    }

    @Test
    fun `names are trimmed`() {
        SessionNameRules.normalize("  Rematch ") shouldBe "Rematch"
    }

    @Test
    fun `length limit counts trimmed code points`() {
        val max = "a".repeat(SessionNameRules.NAME_MAX)
        SessionNameRules.isTooLong(max) shouldBe false
        SessionNameRules.isTooLong("  $max  ") shouldBe false
        SessionNameRules.isTooLong(max + "a") shouldBe true
        // An emoji is one character.
        SessionNameRules.isTooLong("🎲".repeat(SessionNameRules.NAME_MAX)) shouldBe false
    }

    @Test
    fun `title falls back to the game name`() {
        val summary = SessionSummary(
            id = SessionId(1),
            gameName = "Azul",
            playerNames = emptyList(),
            createdAt = java.time.Instant.EPOCH,
            status = SessionStatus.IN_PROGRESS,
        )
        summary.title shouldBe "Azul"
        summary.copy(sessionName = "Rematch").title shouldBe "Rematch"
    }
}
