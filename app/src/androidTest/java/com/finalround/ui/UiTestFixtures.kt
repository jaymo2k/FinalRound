package com.finalround.ui

import androidx.compose.runtime.Composable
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
import com.finalround.ui.theme.FinalRoundTheme
import java.time.Instant

/** Hand-built fixtures for the Compose screen tests (task 11.8). */
object UiTestFixtures {

    /** Static colors so accessibility contrast checks do not depend on the device wallpaper. */
    @Composable
    fun Themed(content: @Composable () -> Unit) {
        FinalRoundTheme(darkTheme = false, dynamicColor = false, content = content)
    }

    /**
     * A session with the given [players] and [categories] (names), every entry from [score]
     * (null = empty). Ids are positional: player i has id i+1, category j has id j+1.
     */
    fun session(
        players: List<String> = listOf("Ada", "Grace"),
        categories: List<String> = listOf("Birds", "Eggs"),
        roundMode: RoundMode = RoundMode.SINGLE_TALLY,
        roundCount: Int? = null,
        status: SessionStatus = SessionStatus.IN_PROGRESS,
        score: (playerIndex: Int, categoryIndex: Int, round: Int) -> Int? = { _, _, _ -> null },
    ): GameSession {
        val ps = players.mapIndexed { i, name -> Player(PlayerId(i + 1L), name) }
        val cs = categories.mapIndexed { j, name -> ScoringCategory(CategoryId(j + 1L), name) }
        val rounds = 1..(roundCount ?: 1)
        val scores = buildMap<ScoreKey, Int?> {
            ps.forEachIndexed { i, p ->
                cs.forEachIndexed { j, c ->
                    for (r in rounds) put(ScoreKey(p.id, c.id, r), score(i, j, r))
                }
            }
        }
        return GameSession(
            id = SessionId(1),
            sourceProfileId = null,
            gameName = "Wingspan",
            categories = cs,
            roundMode = roundMode,
            roundCount = roundCount,
            winRule = WinRule.HIGHEST_WINS,
            players = ps,
            scores = scores,
            status = status,
            createdAt = Instant.parse("2026-03-04T19:30:00Z"),
        )
    }
}
