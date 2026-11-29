package com.finalround.domain

import io.kotest.matchers.shouldBe
import org.junit.Test

class WinRuleTest {

    @Test
    fun highest_wins_orders_totals_descending() {
        listOf(3, -5, 10, 0).sortedWith(WinRule.HIGHEST_WINS.totalComparator) shouldBe listOf(10, 3, 0, -5)
    }

    @Test
    fun gameSession_rounds_defaults_to_single_round() {
        val base = GameSession(
            id = SessionId(1),
            sourceProfileId = null,
            gameName = "G",
            categories = emptyList(),
            roundMode = RoundMode.SINGLE_TALLY,
            roundCount = null,
            winRule = WinRule.HIGHEST_WINS,
            players = emptyList(),
            scores = emptyMap(),
            status = SessionStatus.IN_PROGRESS,
            createdAt = java.time.Instant.EPOCH,
        )
        base.rounds shouldBe 1..1
        base.copy(roundMode = RoundMode.ROUND_BASED, roundCount = 5).rounds shouldBe 1..5
    }
}
