package com.finalround.ui.profiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.finalround.domain.CategoryError
import com.finalround.domain.CountError
import com.finalround.domain.NameError
import com.finalround.domain.ProfileDraft
import com.finalround.domain.ProfileValidationResult
import com.finalround.domain.ProfileValidator
import com.finalround.domain.RoundCountError
import com.finalround.domain.RoundMode
import com.finalround.domain.WinRule
import androidx.compose.ui.platform.testTag
import com.finalround.ui.common.UiEvent
import com.finalround.ui.theme.FinalRoundTheme
import kotlinx.coroutines.launch

/**
 * Wires [ProfileFormViewModel] to [ProfileFormScreen]: collects UI state, shows one-shot
 * events as snackbars (with Retry for failed saves), and calls [onClose] when the view model
 * asks to close (after a successful save, or when the edited profile no longer exists).
 */
@Composable
fun ProfileFormRoute(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProfileFormViewModel = viewModel(factory = ProfileFormViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.SaveFailed -> scope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = ProfileFormText.RETRY,
                    )
                    if (result == SnackbarResult.ActionPerformed) event.retry()
                }
                is UiEvent.ShowMessage -> scope.launch {
                    snackbarHostState.showSnackbar(event.message)
                }
                is UiEvent.Navigate -> Unit // Not emitted by this view model.
            }
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.closeRequests.collect { onClose() }
    }

    ProfileFormScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onBack = onClose,
        onNameChange = viewModel::onNameChange,
        onCategoryNameChange = viewModel::onCategoryNameChange,
        onAddCategory = viewModel::onAddCategory,
        onRemoveCategory = viewModel::onRemoveCategory,
        onMoveCategoryUp = viewModel::onMoveCategoryUp,
        onMoveCategoryDown = viewModel::onMoveCategoryDown,
        onRoundModeChange = viewModel::onRoundModeChange,
        onRoundCountChange = viewModel::onRoundCountChange,
        onSave = viewModel::onSave,
        modifier = modifier,
        onWinRuleChange = viewModel::onWinRuleChange,
    )
}

/**
 * Stateless create/edit form for a Game_Profile (Requirements 1.1, 1.5–1.8, 1.10, 2.2).
 *
 * After each Save that leaves errors, focus moves to the first invalid field and a polite
 * live region announces "Fix N errors to save".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileFormScreen(
    uiState: ProfileFormUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onNameChange: (String) -> Unit,
    onCategoryNameChange: (index: Int, name: String) -> Unit,
    onAddCategory: () -> Unit,
    onRemoveCategory: (index: Int) -> Unit,
    onMoveCategoryUp: (index: Int) -> Unit,
    onMoveCategoryDown: (index: Int) -> Unit,
    onRoundModeChange: (RoundMode) -> Unit,
    onRoundCountChange: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    onWinRuleChange: (WinRule) -> Unit = {},
) {
    val draft = uiState.draft
    val errors = uiState.errors

    val nameFocus = remember { FocusRequester() }
    val addCategoryFocus = remember { FocusRequester() }
    val roundCountFocus = remember { FocusRequester() }
    val categoryFocus = remember(draft.categoryNames.size) {
        List(draft.categoryNames.size) { FocusRequester() }
    }

    // Save presses vs. handled presses. The view model validates synchronously, but the new
    // errors reach this composable on a later recomposition, so the effect below waits for
    // them before moving focus and announcing.
    var saveRequests by remember { mutableIntStateOf(0) }
    var handledSaveRequests by remember { mutableIntStateOf(0) }
    var announcement by remember { mutableStateOf("") }

    LaunchedEffect(saveRequests, errors) {
        if (saveRequests == handledSaveRequests || errors == null) return@LaunchedEffect
        handledSaveRequests = saveRequests
        if (errors.isValid) {
            announcement = ""
            return@LaunchedEffect
        }
        val target = when (val field = ProfileFormText.firstInvalidField(errors)) {
            ProfileFormField.Name -> nameFocus
            ProfileFormField.AddCategory -> addCategoryFocus
            is ProfileFormField.Category -> categoryFocus.getOrNull(field.index)
            ProfileFormField.RoundCount -> roundCountFocus
            null -> null
        }
        try {
            target?.requestFocus()
        } catch (_: IllegalStateException) {
            // Field not attached (e.g. list changed mid-frame); the announcement still runs.
        }
        // Clear first so a repeated identical message is still a content change and gets
        // announced again.
        announcement = ""
        withFrameNanos { }
        announcement = ProfileFormText.errorAnnouncement(uiState.errorCount)
    }

    val saveEnabled = !uiState.isLoading && !uiState.isSaving

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (uiState.isEditing) ProfileFormText.TITLE_EDIT else ProfileFormText.TITLE_NEW,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = ProfileFormText.BACK)
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            saveRequests++
                            onSave()
                        },
                        enabled = saveEnabled,
                    ) { Text(ProfileFormText.SAVE) }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (uiState.isLoading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Polite live region for the error summary. Always composed so that a change of
            // its text is announced; empty text takes no space.
            Text(
                text = announcement,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )

            OutlinedTextField(
                value = draft.name,
                onValueChange = onNameChange,
                label = { Text(ProfileFormText.NAME_LABEL) },
                singleLine = true,
                isError = errors?.nameError != null,
                supportingText = errors?.nameError?.let { { Text(ProfileFormText.nameError(it)) } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().focusRequester(nameFocus),
            )

            Text(
                text = ProfileFormText.CATEGORIES_HEADING,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            errors?.categoryCountError?.let { countError ->
                Text(
                    text = ProfileFormText.categoryCountError(countError),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            draft.categoryNames.forEachIndexed { index, name ->
                CategoryRow(
                    index = index,
                    name = name,
                    isFirst = index == 0,
                    isLast = index == draft.categoryNames.lastIndex,
                    error = errors?.categoryErrors?.get(index),
                    focusRequester = categoryFocus[index],
                    onNameChange = { onCategoryNameChange(index, it) },
                    onMoveUp = { onMoveCategoryUp(index) },
                    onMoveDown = { onMoveCategoryDown(index) },
                    onRemove = { onRemoveCategory(index) },
                )
            }

            OutlinedButton(
                onClick = onAddCategory,
                enabled = uiState.canAddCategory,
                modifier = Modifier.focusRequester(addCategoryFocus),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text(ProfileFormText.ADD_CATEGORY, modifier = Modifier.padding(start = 8.dp))
            }

            Text(
                text = ProfileFormText.ROUND_MODE_HEADING,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            val modes = RoundMode.entries
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                modes.forEachIndexed { i, mode ->
                    SegmentedButton(
                        selected = draft.roundMode == mode,
                        onClick = { onRoundModeChange(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index = i, count = modes.size),
                        label = { Text(ProfileFormText.roundModeLabel(mode)) },
                    )
                }
            }

            if (uiState.showRoundCount) {
                val roundCountError = errors?.roundCountError
                OutlinedTextField(
                    value = draft.roundCountText,
                    onValueChange = onRoundCountChange,
                    label = { Text(ProfileFormText.ROUND_COUNT_LABEL) },
                    singleLine = true,
                    isError = roundCountError != null,
                    supportingText = {
                        Text(
                            roundCountError?.let(ProfileFormText::roundCountError)
                                ?: ProfileFormText.ROUND_COUNT_HINT,
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier.fillMaxWidth().focusRequester(roundCountFocus),
                )
            }

            Text(
                text = ProfileFormText.WIN_RULE_HEADING,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            val rules = WinRule.entries
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                rules.forEachIndexed { i, rule ->
                    SegmentedButton(
                        selected = draft.winRule == rule,
                        onClick = { onWinRuleChange(rule) },
                        shape = SegmentedButtonDefaults.itemShape(index = i, count = rules.size),
                        label = { Text(ProfileFormText.winRuleLabel(rule)) },
                        modifier = Modifier.testTag(ProfileFormText.winRuleTag(rule)),
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(
    index: Int,
    name: String,
    isFirst: Boolean,
    isLast: Boolean,
    error: CategoryError?,
    focusRequester: FocusRequester,
    onNameChange: (String) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val spoken = ProfileFormText.categorySpokenName(index, name)
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            label = { Text(ProfileFormText.categoryLabel(index)) },
            singleLine = true,
            isError = error != null,
            supportingText = error?.let { { Text(ProfileFormText.categoryError(it)) } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.weight(1f).focusRequester(focusRequester),
        )
        IconButton(onClick = onMoveUp, enabled = !isFirst, modifier = Modifier.padding(top = 4.dp)) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = ProfileFormText.moveUp(spoken))
        }
        IconButton(onClick = onMoveDown, enabled = !isLast, modifier = Modifier.padding(top = 4.dp)) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = ProfileFormText.moveDown(spoken))
        }
        IconButton(onClick = onRemove, modifier = Modifier.padding(top = 4.dp)) {
            Icon(Icons.Filled.Delete, contentDescription = ProfileFormText.remove(spoken))
        }
    }
}

/** Form field that receives focus after a failed save. */
sealed interface ProfileFormField {
    data object Name : ProfileFormField
    /** No categories at all: focus the "Add category" button. */
    data object AddCategory : ProfileFormField
    data class Category(val index: Int) : ProfileFormField
    data object RoundCount : ProfileFormField
}

/** User-visible and screen reader strings for the profile form, plus focus-order logic. */
object ProfileFormText {
    const val TITLE_NEW = "New game profile"
    const val TITLE_EDIT = "Edit game profile"
    const val BACK = "Back"
    const val SAVE = "Save"
    const val RETRY = "Retry"
    const val NAME_LABEL = "Game name"
    const val CATEGORIES_HEADING = "Scoring categories"
    const val ADD_CATEGORY = "Add category"
    const val ROUND_MODE_HEADING = "Rounds"
    const val ROUND_COUNT_LABEL = "Number of rounds"
    val ROUND_COUNT_HINT =
        "${ProfileValidator.ROUND_COUNT_RANGE.first} to ${ProfileValidator.ROUND_COUNT_RANGE.last}"

    fun roundModeLabel(mode: RoundMode): String = when (mode) {
        RoundMode.SINGLE_TALLY -> "Single tally"
        RoundMode.ROUND_BASED -> "Round-based"
    }

    const val WIN_RULE_HEADING = "Winner is…"

    fun winRuleLabel(rule: WinRule): String = when (rule) {
        WinRule.HIGHEST_WINS -> "Highest score"
        WinRule.LOWEST_WINS -> "Lowest score"
    }

    fun winRuleTag(rule: WinRule): String = "profileForm_winRule_${rule.name}"

    fun categoryLabel(index: Int): String = "Category ${index + 1}"

    /** Category name for screen reader labels; falls back to "category N" while blank. */
    fun categorySpokenName(index: Int, name: String): String =
        name.trim().ifEmpty { "category ${index + 1}" }

    fun moveUp(category: String): String = "Move $category up"
    fun moveDown(category: String): String = "Move $category down"
    fun remove(category: String): String = "Remove $category"

    fun nameError(error: NameError): String = when (error) {
        NameError.EMPTY -> "Enter a name."
        NameError.TOO_LONG -> "Use ${ProfileValidator.NAME_MAX} characters or fewer."
    }

    fun categoryCountError(error: CountError): String = when (error) {
        CountError.TOO_FEW -> "Add at least ${ProfileValidator.CATEGORIES_MIN} category."
        CountError.TOO_MANY -> "Use at most ${ProfileValidator.CATEGORIES_MAX} categories."
    }

    fun categoryError(error: CategoryError): String = when (error) {
        CategoryError.EMPTY -> "Enter a category name."
        CategoryError.TOO_LONG -> "Use ${ProfileValidator.CATEGORY_NAME_MAX} characters or fewer."
        CategoryError.DUPLICATE -> "Another category has this name."
    }

    fun roundCountError(error: RoundCountError): String {
        val range = ProfileValidator.ROUND_COUNT_RANGE
        return when (error) {
            RoundCountError.MISSING -> "Enter the number of rounds."
            RoundCountError.OUT_OF_RANGE -> "Enter a whole number from ${range.first} to ${range.last}."
        }
    }

    /** "Fix N errors to save" ("Fix 1 error to save" for one). */
    fun errorAnnouncement(count: Int): String =
        if (count == 1) "Fix 1 error to save" else "Fix $count errors to save"

    /** First invalid field in on-screen order, or null when [errors] is valid. */
    fun firstInvalidField(errors: ProfileValidationResult): ProfileFormField? = when {
        errors.nameError != null -> ProfileFormField.Name
        errors.categoryCountError == CountError.TOO_FEW -> ProfileFormField.AddCategory
        errors.categoryCountError == CountError.TOO_MANY -> ProfileFormField.Category(0)
        errors.categoryErrors.isNotEmpty() -> ProfileFormField.Category(errors.categoryErrors.keys.min())
        errors.roundCountError != null -> ProfileFormField.RoundCount
        else -> null
    }
}

@Preview(showBackground = true)
@Composable
private fun ProfileFormScreenPreview() {
    val draft = ProfileDraft(
        name = "",
        categoryNames = listOf("Green Card points", "green card points "),
        roundMode = RoundMode.ROUND_BASED,
        roundCountText = "",
    )
    FinalRoundTheme {
        ProfileFormScreen(
            uiState = ProfileFormUiState(
                isEditing = false,
                isLoading = false,
                isSaving = false,
                draft = draft,
                errors = ProfileValidator.validate(draft),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onBack = {},
            onNameChange = {},
            onCategoryNameChange = { _, _ -> },
            onAddCategory = {},
            onRemoveCategory = {},
            onMoveCategoryUp = {},
            onMoveCategoryDown = {},
            onRoundModeChange = {},
            onRoundCountChange = {},
            onSave = {},
        )
    }
}
