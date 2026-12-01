package com.finalround.ui.finalscore

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.finalround.domain.GameSession
import com.finalround.domain.ScoreCalculator
import com.finalround.domain.SessionStatus
import com.finalround.ui.UiTestFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Final_Score_Screen UI tests (Requirements 8.5, 8.6, 8.7, 8.8). */
@RunWith(AndroidJUnit4::class)
class FinalScoreScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        composeRule.enableAccessibilityChecks()
    }

    /** Checks only run after actions; also check the final state of tests that make none. */
    @After
    fun checkAccessibility() {
        composeRule.onRoot().tryPerformAccessibilityChecks()
    }

    private fun setScreen(session: GameSession) {
        composeRule.setContent {
            UiTestFixtures.Themed {
                FinalScoreScreen(
                    uiState = FinalScoreUiState.Loaded(session, ScoreCalculator.calculate(session)),
                    onEditScores = {},
                    onBack = {},
                )
            }
        }
    }

    /**
     * Each player card exposes one merged description ("Rank 1, Ada, Winner, 21 points, Birds 12, ...").
     * Returns those descriptions in on-screen (top to bottom) order.
     */
    private fun cardDescriptionsInOrder(): List<String> =
        composeRule.onAllNodes(hasContentDescription("Rank ", substring = true))
            .fetchSemanticsNodes()
            .sortedBy { it.boundsInRoot.top }
            .map { node -> node.config.getOrNull(SemanticsProperties.ContentDescription)!!.joinToString() }

    @Test
    fun players_areRankedHighestFirst_withSubtotals_andSingleWinner() {
        // Players in entry order: Ada 8 (5+3), Grace 21 (12+9), Linus 13 (6+7).
        val values = listOf(listOf(5, 3), listOf(12, 9), listOf(6, 7))
        setScreen(
            UiTestFixtures.session(
                players = listOf("Ada", "Grace", "Linus"),
                status = SessionStatus.FINISHED,
                score = { p, c, _ -> values[p][c] },
            ),
        )

        val cards = cardDescriptionsInOrder()
        assertEquals(
            listOf(
                "Rank 1, Grace, Winner, 21 points, Birds 12, Eggs 9",
                "Rank 2, Linus, 13 points, Birds 6, Eggs 7",
                "Rank 3, Ada, 8 points, Birds 5, Eggs 3",
            ),
            cards,
        )
        // Exactly one winner, badged "Winner" rather than "Tied winner".
        assertEquals(1, cards.count { it.contains(", ${WinnerBadge.WINNER.label},") })
        assertTrue(cards.none { it.contains(WinnerBadge.TIED_WINNER.label) })
    }

    @Test
    fun tiedHighestTotals_markEveryTiedPlayerAsTiedWinner() {
        // Ada 10, Grace 4, Linus 10: Ada and Linus tie for the win.
        val values = listOf(listOf(6, 4), listOf(1, 3), listOf(2, 8))
        setScreen(
            UiTestFixtures.session(
                players = listOf("Ada", "Grace", "Linus"),
                status = SessionStatus.FINISHED,
                score = { p, c, _ -> values[p][c] },
            ),
        )

        val cards = cardDescriptionsInOrder()
        assertEquals(3, cards.size)
        // Ties are broken by player position, so Ada comes before Linus; both share rank 1.
        assertEquals("Rank 1, Ada, Tied winner, 10 points, Birds 6, Eggs 4", cards[0])
        assertEquals("Rank 1, Linus, Tied winner, 10 points, Birds 2, Eggs 8", cards[1])
        assertEquals("Rank 3, Grace, 4 points, Birds 1, Eggs 3", cards[2])
        assertTrue(cards.none { it.contains(", ${WinnerBadge.WINNER.label},") })
    }
}
