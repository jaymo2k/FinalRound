package com.finalround.ui.score

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.finalround.domain.A11yLabels
import com.finalround.domain.GameSession
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoreCalculator
import com.finalround.ui.UiTestFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Score_Entry_Screen UI tests (Requirements 4.3, 4.6, 5.7, 8.1, 8.3). */
@RunWith(AndroidJUnit4::class)
class ScoreEntryScreenTest {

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

    private var continued = 0

    /** Renders the screen with a local state holder that mirrors the ViewModel's round and Who Won logic. */
    private fun setScreen(session: GameSession) {
        composeRule.setContent {
            var state by remember {
                mutableStateOf(
                    ScoreEntryUiState(
                        load = SessionLoad.Loaded(session),
                        rounds = ScoreEntryViewModel.roundsFor(session),
                    ),
                )
            }
            UiTestFixtures.Themed {
                ScoreEntryScreen(
                    uiState = state,
                    snackbarHostState = remember { SnackbarHostState() },
                    onValueCommitted = { _, _ -> },
                    onWhoWon = {
                        val empty = ScoreCalculator.calculate(session).emptyEntryCount
                        if (empty > 0) state = state.copy(emptyEntryDialog = EmptyEntryDialogState(empty))
                    },
                    onContinueWhoWon = {
                        continued++
                        state = state.copy(emptyEntryDialog = null)
                    },
                    onDismissEmptyDialog = { state = state.copy(emptyEntryDialog = null) },
                    onBack = {},
                )
            }
        }
    }

    @Test
    fun allRoundsShowOnOneScreen_withSubtotalsExceptAfterTheLast() {
        // Ada scores 3 per entry, Grace 1, over 2 categories: running subtotals after round k
        // are Ada 6k, Grace 2k.
        val session = UiTestFixtures.session(roundMode = RoundMode.ROUND_BASED, roundCount = 3) { p, _, _ ->
            if (p == 0) 3 else 1
        }
        setScreen(session)
        val (ada, grace) = session.players

        val grid = composeRule.onNodeWithTag(ScoreEntryTestTags.GRID)

        for (round in 1..3) {
            grid.performScrollToNode(hasTestTag(ScoreEntryTestTags.roundHeading(round)))
            composeRule.onNodeWithTag(ScoreEntryTestTags.roundHeading(round))
                .assertTextEquals(ScoreEntryText.roundHeading(round, 3))
            grid.performScrollToNode(hasContentDescription(A11yLabels.cell("Ada", "Birds", round)))
        }
        for (round in 1..2) {
            grid.performScrollToNode(hasTestTag(ScoreEntryTestTags.subtotalRow(round)))
            composeRule.onNodeWithTag(ScoreEntryTestTags.subtotalCell(ada.id, round))
                .assertContentDescriptionEquals(ScoreEntryText.subtotalCell("Ada", round, 6 * round))
            composeRule.onNodeWithTag(ScoreEntryTestTags.subtotalCell(grace.id, round))
                .assertContentDescriptionEquals(ScoreEntryText.subtotalCell("Grace", round, 2 * round))
        }
        // Nothing after the last round: scroll to the end and look.
        grid.performScrollToIndex(grid.fetchSemanticsNode().config[SemanticsProperties.CollectionInfo].rowCount - 1)
        composeRule.onNodeWithTag(ScoreEntryTestTags.subtotalRow(3)).assertDoesNotExist()
        composeRule.onNodeWithTag(ScoreEntryTestTags.subtotalCell(ada.id, 3)).assertDoesNotExist()
    }

    @Test
    fun singleTally_hasNoRoundHeadingOrSubtotal() {
        setScreen(UiTestFixtures.session())

        composeRule.onNodeWithTag(ScoreEntryTestTags.roundHeading(1)).assertDoesNotExist()
        composeRule.onNodeWithTag(ScoreEntryTestTags.subtotalRow(1)).assertDoesNotExist()
    }

    @Test
    fun noTotalsAreShownDuringEntry() {
        // Ada: 7 + 5 = 12, Grace: 3 + 4 = 7. Neither total may appear on screen.
        val values = listOf(listOf(7, 5), listOf(3, 4))
        setScreen(UiTestFixtures.session(score = { p, c, _ -> values[p][c] }))

        composeRule.onNode(hasText("total", substring = true, ignoreCase = true), useUnmergedTree = true)
            .assertDoesNotExist()
        composeRule.onNode(hasText("12"), useUnmergedTree = true).assertDoesNotExist()
        // "7" is one of Ada's cell values; it must appear only as that cell's text, not as a total.
        assertEquals(
            1,
            composeRule.onAllNodes(hasText("7"), useUnmergedTree = true).fetchSemanticsNodes().size,
        )
    }

    @Test
    fun whoWonButton_isPresent() {
        setScreen(UiTestFixtures.session(score = { _, _, _ -> 1 }))

        composeRule.onNodeWithTag(ScoreEntryTestTags.WHO_WON)
            .assertIsDisplayed()
            .assertHasClickAction()
        composeRule.onNodeWithText(ScoreEntryText.WHO_WON).assertExists()
    }

    @Test
    fun whoWon_withEmptyEntries_showsDialogWithCount() {
        // 2 players × 2 categories × 2 rounds = 8 entries; only Ada/Birds/round 1 is filled -> 7 empty.
        val session = UiTestFixtures.session(roundMode = RoundMode.ROUND_BASED, roundCount = 2) { p, c, r ->
            if (p == 0 && c == 0 && r == 1) 5 else null
        }
        setScreen(session)
        composeRule.onNodeWithTag(ScoreEntryTestTags.EMPTY_DIALOG).assertDoesNotExist()

        composeRule.onNodeWithTag(ScoreEntryTestTags.WHO_WON).performClick()

        composeRule.onNodeWithTag(ScoreEntryTestTags.EMPTY_DIALOG).assertExists()
        composeRule.onNodeWithText("7 scores are empty. Empty scores count as 0.").assertExists()
        composeRule.onNodeWithText(ScoreEntryText.CONTINUE).assertExists()
        composeRule.onNodeWithText(ScoreEntryText.BACK_TO_SCORES).assertExists()

        composeRule.onNodeWithTag(ScoreEntryTestTags.EMPTY_DIALOG_CONTINUE).performClick()
        assertEquals(1, continued)
        composeRule.onNodeWithTag(ScoreEntryTestTags.EMPTY_DIALOG).assertDoesNotExist()
    }

    @Test
    fun stepperButtons_areAtLeast48dp_andNameActionPlayerAndCategory() {
        setScreen(UiTestFixtures.session())

        for (player in listOf("Ada", "Grace")) {
            for (category in listOf("Birds", "Eggs")) {
                for (label in listOf(A11yLabels.increment(player, category), A11yLabels.decrement(player, category))) {
                    val node = composeRule.onNodeWithContentDescription(label)
                        .assertExists()
                        .assertHasClickAction()
                        // Later category columns start off-screen in the horizontal scroller.
                        .performScrollTo()
                        .fetchSemanticsNode()
                    // Touch bounds include the minimum interactive size enforced by Material 3.
                    val touch = node.touchBoundsInRoot
                    with(composeRule.density) {
                        assertTrue("$label touch width ${touch.width.toDp()}", touch.width.toDp() >= 48.dp)
                        assertTrue("$label touch height ${touch.height.toDp()}", touch.height.toDp() >= 48.dp)
                    }
                }
            }
        }
        // Labels carry the action word, player, and category (checked literally once).
        composeRule.onNodeWithContentDescription("Increase Ada Birds by 1").assertExists()
        composeRule.onNodeWithContentDescription("Decrease Grace Eggs by 1").assertExists()
    }
}
