package com.finalround.ui.profiles

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.finalround.domain.CategoryError
import com.finalround.domain.NameError
import com.finalround.domain.ProfileDraft
import com.finalround.domain.ProfileValidator
import com.finalround.domain.RoundCountError
import com.finalround.domain.RoundMode
import com.finalround.domain.WinRule
import com.finalround.ui.UiTestFixtures
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Profile form UI tests (Requirements 1.1, 1.8, 1.10). */
@RunWith(AndroidJUnit4::class)
class ProfileFormScreenTest {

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

    private val isErrorField = SemanticsMatcher.keyIsDefined(SemanticsProperties.Error)

    /** Renders the stateless screen around a local state holder that behaves like the ViewModel. */
    private fun setForm(initial: ProfileDraft) {
        composeRule.setContent {
            var state by remember {
                mutableStateOf(
                    ProfileFormUiState(
                        isEditing = false,
                        isLoading = false,
                        isSaving = false,
                        draft = initial,
                        errors = null,
                    ),
                )
            }
            fun edit(draft: ProfileDraft) {
                state = state.copy(draft = draft, errors = state.errors?.let { ProfileValidator.validate(draft) })
            }
            UiTestFixtures.Themed {
                ProfileFormScreen(
                    uiState = state,
                    snackbarHostState = remember { SnackbarHostState() },
                    onBack = {},
                    onNameChange = { edit(state.draft.copy(name = it)) },
                    onCategoryNameChange = { i, name ->
                        edit(state.draft.copy(categoryNames = state.draft.categoryNames.toMutableList().also { it[i] = name }))
                    },
                    onAddCategory = { edit(state.draft.copy(categoryNames = state.draft.categoryNames + "")) },
                    onRemoveCategory = { i ->
                        edit(state.draft.copy(categoryNames = state.draft.categoryNames.filterIndexed { j, _ -> j != i }))
                    },
                    onMoveCategoryUp = {},
                    onMoveCategoryDown = {},
                    onRoundModeChange = { edit(state.draft.copy(roundMode = it)) },
                    onRoundCountChange = { edit(state.draft.copy(roundCountText = it)) },
                    onSave = { state = state.copy(errors = ProfileValidator.validate(state.draft)) },
                    onWinRuleChange = { edit(state.draft.copy(winRule = it)) },
                )
            }
        }
    }

    private fun field(label: String) = composeRule.onNode(hasSetTextAction() and hasText(label))

    @Test
    fun form_showsNameCategoriesRoundModeAndRoundCount() {
        setForm(ProfileDraft("Wingspan", listOf("Birds"), RoundMode.ROUND_BASED, "4"))

        field(ProfileFormText.NAME_LABEL).assertExists()
        composeRule.onNodeWithText(ProfileFormText.CATEGORIES_HEADING).assertExists()
        field(ProfileFormText.categoryLabel(0)).assertExists()
        composeRule.onNodeWithText(ProfileFormText.ADD_CATEGORY).assertExists()
        composeRule.onNodeWithText(ProfileFormText.ROUND_MODE_HEADING).assertExists()
        composeRule.onNodeWithText(ProfileFormText.roundModeLabel(RoundMode.SINGLE_TALLY)).assertExists()
        composeRule.onNodeWithText(ProfileFormText.roundModeLabel(RoundMode.ROUND_BASED))
            .assertExists()
            .assertIsSelected()
        field(ProfileFormText.ROUND_COUNT_LABEL).performScrollTo().assertExists()
    }

    @Test
    fun winnerIs_defaultsToHighest_andSwitchesToLowest() {
        setForm(ProfileDraft("Golf", listOf("Strokes"), RoundMode.SINGLE_TALLY, ""))

        composeRule.onNodeWithText(ProfileFormText.WIN_RULE_HEADING).performScrollTo().assertExists()
        val highest = composeRule.onNodeWithTag(ProfileFormText.winRuleTag(WinRule.HIGHEST_WINS))
        val lowest = composeRule.onNodeWithTag(ProfileFormText.winRuleTag(WinRule.LOWEST_WINS))
        highest.assertIsSelected()
        lowest.assertIsNotSelected()

        lowest.performClick()

        lowest.assertIsSelected()
        highest.assertIsNotSelected()
    }

    @Test
    fun roundCount_isHiddenInSingleTally_andShownAgainForRoundBased() {
        setForm(ProfileDraft("Azul", listOf("Tiles"), RoundMode.SINGLE_TALLY, ""))

        field(ProfileFormText.ROUND_COUNT_LABEL).assertDoesNotExist()

        composeRule.onNodeWithText(ProfileFormText.roundModeLabel(RoundMode.ROUND_BASED)).performClick()
        field(ProfileFormText.ROUND_COUNT_LABEL).assertExists()

        composeRule.onNodeWithText(ProfileFormText.roundModeLabel(RoundMode.SINGLE_TALLY)).performClick()
        field(ProfileFormText.ROUND_COUNT_LABEL).assertDoesNotExist()
    }

    @Test
    fun save_withInvalidFields_showsErrorOnEachInvalidField() {
        // Empty name, duplicate categories, and an out-of-range Round_Count.
        setForm(ProfileDraft("  ", listOf("Birds", " birds"), RoundMode.ROUND_BASED, "25"))

        // No errors before the first save attempt.
        composeRule.onNodeWithText(ProfileFormText.nameError(NameError.EMPTY), useUnmergedTree = true)
            .assertDoesNotExist()

        composeRule.onNodeWithText(ProfileFormText.SAVE).performClick()
        composeRule.waitForIdle()

        val duplicate = ProfileFormText.categoryError(CategoryError.DUPLICATE)
        val roundCount = ProfileFormText.roundCountError(RoundCountError.OUT_OF_RANGE)

        field(ProfileFormText.NAME_LABEL).assert(isErrorField)
        composeRule.onNodeWithText(ProfileFormText.nameError(NameError.EMPTY), useUnmergedTree = true)
            .assertExists()

        field(ProfileFormText.categoryLabel(0)).assert(isErrorField)
        field(ProfileFormText.categoryLabel(1)).assert(isErrorField)
        composeRule.onAllNodes(hasText(duplicate), useUnmergedTree = true)
            .fetchSemanticsNodes().size.let { check(it == 2) { "expected 2 duplicate errors, got $it" } }

        field(ProfileFormText.ROUND_COUNT_LABEL).performScrollTo().assert(isErrorField)
        composeRule.onNodeWithText(roundCount, useUnmergedTree = true).assertExists()

        // Polite live-region summary.
        composeRule.onNodeWithText(ProfileFormText.errorAnnouncement(4), useUnmergedTree = true).assertExists()
    }
}
