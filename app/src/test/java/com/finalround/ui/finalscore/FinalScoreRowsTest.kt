package com.finalround.ui.finalscore

import com.finalround.domain.CategoryId
import com.finalround.domain.GameSession
import com.finalround.domain.Player
import com.finalround.domain.PlayerId
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoreCalculator
import com.finalround.domain.ScoreKey
import com.finalround.domain.ScoringCategory
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import com.finalround.domain.WinRule
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.Test
import java.time.Instant

/** Final_Score_Screen display rows: order, subtotals, and winner badges (Req 8.5–8.8). */
class FinalScoreRowsTest {

    private val points = ScoringCategory(CategoryId(10), "Points")
    private val bonus = ScoringCategory(CategoryId(11), "Bonus")

    private fun session(vararg playerScores: Pair<String, Pair<Int?, Int?>>): GameSession {
        val players = playerScores.mapIndexed { i, (name, _) -> Player(PlayerId(i + 1L), name) }
        val scores = buildMap<ScoreKey, Int?> {
            playerScores.forEachIndexed { i, (_, values) ->
                put(ScoreKey(players[i].id, points.id, 1), values.first)
                put(ScoreKey(players[i].id, bonus.id, 1), values.second)
            }
        }
        return GameSession(
            id = SessionId(1),
            sourceProfileId = null,
            gameName = "Azul",
            categories = listOf(points, bonus),
            roundMode = RoundMode.SINGLE_TALLY,
            roundCount = null,
            winRule = WinRule.HIGHEST_WINS,
            players = players,
            scores = scores,
            status = SessionStatus.FINISHED,
            createdAt = Instant.EPOCH,
        )
    }

    private fun rows(s: GameSession) = finalScoreRows(s, ScoreCalculator.calculate(s))

    @Test
    fun `single winner is ranked first with Winner badge and subtotals in category order`() {
        val rows = rows(session("Ada" to (5 to 1), "Bo" to (10 to null), "Cy" to (2 to 2)))

        rows.map { it.playerName } shouldContainExactly listOf("Bo", "Ada", "Cy")
        rows.map { it.total } shouldContainExactly listOf(10, 6, 4)
        rows.map { it.rank } shouldContainExactly listOf(1, 2, 3)
        rows.map { it.badge } shouldContainExactly listOf(WinnerBadge.WINNER, null, null)
        rows[0].subtotals shouldContainExactly listOf(SubtotalLine("Points", 10), SubtotalLine("Bonus", 0))
    }

    @Test
    fun `tied best totals all get Tied winner badge and share rank 1`() {
        val rows = rows(session("Ada" to (3 to 4), "Bo" to (1 to 1), "Cy" to (7 to null)))

        rows.map { it.playerName } shouldContainExactly listOf("Ada", "Cy", "Bo")
        rows.map { it.rank } shouldContainExactly listOf(1, 1, 3)
        rows.map { it.badge } shouldContainExactly
            listOf(WinnerBadge.TIED_WINNER, WinnerBadge.TIED_WINNER, null)
    }

    @Test
    fun `accessibility label names rank, player, badge, and total`() {
        val row = rows(session("Ada" to (1 to null))).single()

        row.badge shouldBe WinnerBadge.WINNER
        row.accessibilityLabel shouldContain "Rank 1, Ada, Winner, 1 point"
    }
}
