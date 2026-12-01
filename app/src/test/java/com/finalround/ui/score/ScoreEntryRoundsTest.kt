package com.finalround.ui.score

import com.finalround.domain.CategoryId
import com.finalround.domain.GameSession
import com.finalround.domain.Player
import com.finalround.domain.PlayerId
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoreKey
import com.finalround.domain.ScoringCategory
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import com.finalround.domain.WinRule
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant

/** All Rounds on one screen, with per-Round subtotals after every Round but the last. */
class ScoreEntryRoundsTest {

    private val ada = Player(PlayerId(1), "Ada")
    private val bo = Player(PlayerId(2), "Bo")
    private val birds = ScoringCategory(CategoryId(10), "Birds")
    private val eggs = ScoringCategory(CategoryId(11), "Eggs")

    private fun session(
        roundMode: RoundMode,
        roundCount: Int?,
        score: (player: Player, category: ScoringCategory, round: Int) -> Int?,
    ): GameSession {
        val rounds = 1..(roundCount ?: 1)
        val scores = buildMap {
            for (p in listOf(ada, bo)) for (c in listOf(birds, eggs)) for (r in rounds) {
                put(ScoreKey(p.id, c.id, r), score(p, c, r))
            }
        }
        return GameSession(
            id = SessionId(1),
            sourceProfileId = null,
            gameName = "Wingspan",
            categories = listOf(birds, eggs),
            roundMode = roundMode,
            roundCount = roundCount,
            winRule = WinRule.HIGHEST_WINS,
            players = listOf(ada, bo),
            scores = scores,
            status = SessionStatus.IN_PROGRESS,
            createdAt = Instant.EPOCH,
        )
    }

    @Test
    fun `every round is listed, with running subtotals except after the last`() {
        // Ada scores the round number in each category; Bo scores 10 × round in Birds only.
        val s = session(RoundMode.ROUND_BASED, 3) { p, c, r ->
            when {
                p == ada -> r
                c == birds -> 10 * r
                else -> null // Empty counts as 0.
            }
        }

        val rounds = ScoreEntryViewModel.roundsFor(s)

        rounds.map { it.round } shouldContainExactly listOf(1, 2, 3)
        rounds[0].subtotals shouldBe listOf(2, 10)
        // Running total: rounds 1 and 2 together (Ada 2 + 4, Bo 10 + 20).
        rounds[1].subtotals shouldBe listOf(6, 30)
        rounds[2].subtotals shouldBe null
        rounds.forEach { round ->
            round.rows.flatMap { it.cells }.all { it.key.round == round.round } shouldBe true
        }
    }

    @Test
    fun `single tally has one round and no subtotal`() {
        val rounds = ScoreEntryViewModel.roundsFor(session(RoundMode.SINGLE_TALLY, null) { _, _, _ -> 5 })

        rounds.single().round shouldBe 1
        rounds.single().subtotals shouldBe null
    }
}
