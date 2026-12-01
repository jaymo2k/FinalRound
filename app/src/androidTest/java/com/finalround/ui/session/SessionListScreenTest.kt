package com.finalround.ui.session

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.finalround.domain.SessionGrouping
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import com.finalround.domain.SessionSummary
import com.finalround.ui.UiTestFixtures
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/** Session deletion asks for confirmation first (Requirement 7.4). */
@RunWith(AndroidJUnit4::class)
class SessionListScreenTest {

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

    private val wingspan = SessionSummary(
        id = SessionId(2),
        gameName = "Wingspan",
        playerNames = listOf("Ada", "Grace"),
        createdAt = Instant.parse("2026-03-04T19:30:00Z"),
        status = SessionStatus.IN_PROGRESS,
    )
    private val azul = SessionSummary(
        id = SessionId(1),
        gameName = "Azul",
        playerNames = listOf("Ada"),
        createdAt = Instant.parse("2026-03-01T18:00:00Z"),
        status = SessionStatus.FINISHED,
    )
    private var confirmed = 0

    private fun setList() {
        composeRule.setContent {
            var state by remember {
                mutableStateOf(
                    SessionListUiState(
                        sessions = listOf(wingspan, azul),
                        isLoading = false,
                        // Finished-only groups start collapsed; open both so every row is shown.
                        groupExpansion = listOf(wingspan, azul)
                            .associate { SessionGrouping.keyFor(it) to true },
                    ),
                )
            }
            UiTestFixtures.Themed {
                SessionListScreen(
                    uiState = state,
                    snackbarHostState = remember { SnackbarHostState() },
                    onSessionSelected = {},
                    onOpenProfiles = {},
                    onDeleteRequested = { state = state.copy(pendingDelete = it) },
                    onDeleteConfirmed = {
                        confirmed++
                        val target = state.pendingDelete
                        state = state.copy(
                            sessions = state.sessions.filterNot { it == target },
                            pendingDelete = null,
                        )
                    },
                    onDeleteCancelled = { state = state.copy(pendingDelete = null) },
                )
            }
        }
    }

    @Test
    fun delete_showsConfirmation_andDeletesOnlyAfterConfirm() {
        setList()
        composeRule.onNodeWithTag(SessionListTestTags.DELETE_DIALOG).assertDoesNotExist()

        composeRule.onNodeWithTag(SessionListTestTags.deleteButton(wingspan.id)).performClick()

        composeRule.onNodeWithTag(SessionListTestTags.DELETE_DIALOG).assertExists()
        composeRule.onNodeWithText(SessionListText.DELETE_TITLE).assertExists()
        assertEquals(0, confirmed)

        composeRule.onNodeWithTag(SessionListTestTags.DELETE_CONFIRM).performClick()

        assertEquals(1, confirmed)
        composeRule.onNodeWithTag(SessionListTestTags.DELETE_DIALOG).assertDoesNotExist()
        composeRule.onNodeWithTag(SessionListTestTags.row(wingspan.id)).assertDoesNotExist()
        composeRule.onNodeWithTag(SessionListTestTags.row(azul.id)).assertExists()
    }

    @Test
    fun delete_cancel_keepsSession() {
        setList()

        composeRule.onNodeWithTag(SessionListTestTags.deleteButton(azul.id)).performClick()
        composeRule.onNodeWithTag(SessionListTestTags.DELETE_CANCEL).performClick()

        assertEquals(0, confirmed)
        composeRule.onNodeWithTag(SessionListTestTags.DELETE_DIALOG).assertDoesNotExist()
        composeRule.onNodeWithTag(SessionListTestTags.row(azul.id)).assertExists()
    }
}
