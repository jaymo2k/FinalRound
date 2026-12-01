package com.finalround.domain

import io.kotest.matchers.shouldBe
import org.junit.Test

class WinRuleTest {

    @Test
    fun highest_wins_orders_totals_descending() {
        listOf(3, -5, 10, 0).sortedWith(WinRule.HIGHEST_WINS.totalComparator) shouldBe listOf(10, 3, 0, -5)
    }

    @Test
    fun lowest_wins_orders_totals_ascending() {
        listOf(3, -5, 10, 0).sortedWith(WinRule.LOWEST_WINS.totalComparator) shouldBe listOf(-5, 0, 3, 10)
    }

    @Test
    fun lowest_wins_session_ranks_and_crowns_the_lowest_total() {
        val ada = Player(PlayerId(1), "Ada")
        val bo = Player(PlayerId(2), "Bo")
        val cy = Player(PlayerId(3), "Cy")
        val c = ScoringCategory(CategoryId(10), "Strokes")
        val session = GameSession(
            id = SessionId(1),
            sourceProfileId = null,
            gameName = "Golf",
            categories = listOf(c),
            roundMode = RoundMode.SINGLE_TALLY,
            roundCount = null,
            winRule = WinRule.LOWEST_WINS,
            players = listOf(ada, bo, cy),
            scores = mapOf(
                ScoreKey(ada.id, c.id, 1) to 72,
                ScoreKey(bo.id, c.id, 1) to 68,
                ScoreKey(cy.id, c.id, 1) to 80,
            ),
            status = SessionStatus.FINISHED,
            createdAt = java.time.Instant.EPOCH,
        )

        val result = ScoreCalculator.calculate(session)

        result.ranked.map { it.player.name } shouldBe listOf("Bo", "Ada", "Cy")
        result.winners shouldBe setOf(bo.id)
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
