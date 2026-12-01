package com.finalround.ui.profiles

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.finalround.domain.ProfileId
import com.finalround.domain.ProfileSummary
import com.finalround.ui.UiTestFixtures
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Profile deletion asks for confirmation first (Requirement 2.5). */
@RunWith(AndroidJUnit4::class)
class ProfileListScreenTest {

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

    private val azul = ProfileSummary(ProfileId(1), "Azul")
    private val wingspan = ProfileSummary(ProfileId(2), "Wingspan")
    private var confirmed = 0
    private var profiles = listOf(azul, wingspan)

    private fun setList() {
        composeRule.setContent {
            var state by remember {
                mutableStateOf(ProfileListUiState(profiles = profiles, isLoading = false))
            }
            UiTestFixtures.Themed {
                ProfileListScreen(
                    uiState = state,
                    snackbarHostState = remember { SnackbarHostState() },
                    onCreateProfile = {},
                    onEditProfile = {},
                    onStartSession = {},
                    onDeleteRequested = { state = state.copy(pendingDelete = it) },
                    onDeleteConfirmed = {
                        confirmed++
                        val target = state.pendingDelete
                        state = state.copy(
                            profiles = state.profiles.filterNot { it == target },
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
        composeRule.onNode(isDialog()).assertDoesNotExist()

        composeRule.onNodeWithContentDescription(ProfileListText.delete("Azul")).performClick()

        composeRule.onNode(isDialog()).assertExists()
        composeRule.onNodeWithText(ProfileListText.DELETE_TITLE).assertExists()
        composeRule.onNodeWithText(ProfileListText.deleteBody("Azul")).assertExists()
        assertEquals(0, confirmed)

        composeRule.onNodeWithText(ProfileListText.DELETE_CONFIRM).performClick()

        assertEquals(1, confirmed)
        composeRule.onNode(isDialog()).assertDoesNotExist()
        composeRule.onNodeWithText("Azul").assertDoesNotExist()
        composeRule.onNodeWithText("Wingspan").assertExists()
    }

    @Test
    fun delete_cancel_keepsProfile() {
        setList()

        composeRule.onNodeWithContentDescription(ProfileListText.delete("Wingspan")).performClick()
        composeRule.onNodeWithText(ProfileListText.DELETE_CANCEL).performClick()

        assertEquals(0, confirmed)
        composeRule.onNode(isDialog()).assertDoesNotExist()
        composeRule.onNodeWithText("Wingspan").assertExists()
    }
}
