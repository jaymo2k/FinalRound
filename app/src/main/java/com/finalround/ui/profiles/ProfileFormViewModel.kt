package com.finalround.ui.profiles

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import com.finalround.data.ProfileRepository
import com.finalround.domain.CategoryId
import com.finalround.domain.CategoryOrdering
import com.finalround.domain.ProfileDraft
import com.finalround.domain.ProfileDraftMapper
import com.finalround.domain.ProfileId
import com.finalround.domain.ProfileValidationResult
import com.finalround.domain.ProfileValidator
import com.finalround.domain.RoundMode
import com.finalround.domain.WinRule
import com.finalround.ui.common.UiEvent
import com.finalround.ui.common.appViewModelFactory
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** UI state for the profile create/edit form (Requirements 1.1–1.10, 2.2, 2.3). */
data class ProfileFormUiState(
    /** True when editing an existing profile (nav arg `profileId` non-null). */
    val isEditing: Boolean,
    /** True while the existing profile is being loaded; Save is ignored meanwhile. */
    val isLoading: Boolean,
    /** True while a save is in flight; further Save presses are ignored. */
    val isSaving: Boolean,
    val draft: ProfileDraft,
    /**
     * Validator output to show next to each field. Null until the first Save attempt; after
     * that it is recomputed on every edit so errors clear as the user fixes them (Req 1.10).
     */
    val errors: ProfileValidationResult?,
) {
    /** Number of invalid fields, for the "Fix N errors to save" announcement. 0 when hidden. */
    val errorCount: Int get() = errors?.errorCount() ?: 0

    /** Round_Count field is shown only for round-based profiles (Req 1.7, 1.8). */
    val showRoundCount: Boolean get() = draft.roundMode == RoundMode.ROUND_BASED

    val canAddCategory: Boolean get() = draft.categoryNames.size < ProfileValidator.CATEGORIES_MAX
}

/** Counts every error reported by [ProfileValidator]: one per invalid field. */
fun ProfileValidationResult.errorCount(): Int =
    (if (nameError != null) 1 else 0) +
        (if (categoryCountError != null) 1 else 0) +
        categoryErrors.size +
        (if (roundCountError != null) 1 else 0)

/**
 * Backs ProfileFormScreen. The [ProfileDraft] lives in [SavedStateHandle] so unsaved input
 * survives process death; the store is written only on a valid Save.
 *
 * Events:
 * - [events]: [UiEvent.SaveFailed] when the repository throws on save (retry re-runs [onSave]),
 *   [UiEvent.ShowMessage] when the profile being edited cannot be loaded.
 * - [closeRequests]: emits the saved profile's id after a successful save, or once when the
 *   edited profile no longer exists. The screen pops itself off the back stack in response.
 *   A dedicated signal is used instead of [UiEvent.Navigate] because "go back" is not a
 *   destination.
 */
class ProfileFormViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val profileRepository: ProfileRepository,
) : ViewModel() {

    private val profileId: ProfileId? = readProfileId(savedStateHandle)

    /** Ids of the loaded profile's categories, by position; see [ProfileDraftMapper.toProfile]. */
    private var existingCategoryIds: List<CategoryId> = emptyList()

    private val _uiState = MutableStateFlow(
        ProfileFormUiState(
            isEditing = profileId != null,
            isLoading = profileId != null,
            isSaving = false,
            draft = restoreDraft(savedStateHandle) ?: NEW_DRAFT,
            errors = null,
        ).let { state ->
            if (savedStateHandle.get<Boolean>(KEY_SHOW_ERRORS) == true) {
                state.copy(errors = ProfileValidator.validate(state.draft))
            } else {
                state
            }
        },
    )
    val uiState: StateFlow<ProfileFormUiState> = _uiState.asStateFlow()

    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events: Flow<UiEvent> = _events.receiveAsFlow()

    private val _closeRequests = Channel<ProfileId?>(Channel.BUFFERED)
    val closeRequests: Flow<ProfileId?> = _closeRequests.receiveAsFlow()

    init {
        if (profileId != null) load(profileId)
    }

    private fun load(id: ProfileId) {
        // A restored draft (process death) holds the user's unsaved edits; only ids are re-read
        // from the store in that case (Req 2.2).
        val hasRestoredDraft = savedStateHandle.contains(KEY_NAME)
        viewModelScope.launch {
            val profile = try {
                profileRepository.get(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false) }
                _events.send(UiEvent.ShowMessage(LOAD_FAILED))
                return@launch
            }
            if (profile == null) {
                _uiState.update { it.copy(isLoading = false) }
                _events.send(UiEvent.ShowMessage(PROFILE_MISSING))
                _closeRequests.send(null)
                return@launch
            }
            existingCategoryIds = profile.categories.map { it.id }
            if (hasRestoredDraft) {
                _uiState.update { it.copy(isLoading = false) }
            } else {
                setDraft(ProfileDraftMapper.toDraft(profile))
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    // ---- Field edits -------------------------------------------------------------------

    fun onNameChange(name: String) = editDraft { it.copy(name = name) }

    fun onCategoryNameChange(index: Int, name: String) = editDraft { draft ->
        if (index !in draft.categoryNames.indices) return@editDraft draft
        draft.copy(categoryNames = draft.categoryNames.toMutableList().apply { this[index] = name })
    }

    /** Appends an empty category row. No-op at [ProfileValidator.CATEGORIES_MAX]. */
    fun onAddCategory() = editDraft { draft ->
        if (draft.categoryNames.size >= ProfileValidator.CATEGORIES_MAX) draft
        else draft.copy(categoryNames = draft.categoryNames + "")
    }

    fun onRemoveCategory(index: Int) = editDraft { draft ->
        if (index !in draft.categoryNames.indices) draft
        else draft.copy(categoryNames = draft.categoryNames.filterIndexed { i, _ -> i != index })
    }

    fun onMoveCategoryUp(index: Int) = editDraft {
        it.copy(categoryNames = CategoryOrdering.moveUp(it.categoryNames, index))
    }

    fun onMoveCategoryDown(index: Int) = editDraft {
        it.copy(categoryNames = CategoryOrdering.moveDown(it.categoryNames, index))
    }

    fun onRoundModeChange(mode: RoundMode) = editDraft { it.copy(roundMode = mode) }

    fun onRoundCountChange(text: String) = editDraft { it.copy(roundCountText = text) }

    /** "Winner is…" Highest score / Lowest score. */
    fun onWinRuleChange(rule: WinRule) = editDraft { it.copy(winRule = rule) }

    /** Replaces the whole draft. Used when pre-filling, and by tests to set arbitrary input. */
    fun setDraft(draft: ProfileDraft) = editDraft { draft }

    private inline fun editDraft(transform: (ProfileDraft) -> ProfileDraft) {
        _uiState.update { state ->
            val draft = transform(state.draft)
            state.copy(
                draft = draft,
                errors = state.errors?.let { ProfileValidator.validate(draft) },
            )
        }
        persistDraft(_uiState.value.draft)
    }

    // ---- Save --------------------------------------------------------------------------

    /**
     * Validates the current draft. When invalid, exposes every error in [uiState] and does not
     * touch the store (Req 1.10). When valid, saves (insert or replace, Req 1.9, 2.3) and emits
     * a close request; a repository exception emits [UiEvent.SaveFailed] with a retry.
     */
    fun onSave() {
        val state = _uiState.value
        if (state.isLoading || state.isSaving) return

        val draft = state.draft
        val result = ProfileValidator.validate(draft)
        savedStateHandle[KEY_SHOW_ERRORS] = true
        _uiState.update { it.copy(errors = result) }
        if (!result.isValid) return

        val profile = ProfileDraftMapper.toProfile(draft, profileId, existingCategoryIds)
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                val savedId = profileRepository.save(profile)
                _uiState.update { it.copy(isSaving = false) }
                _closeRequests.send(savedId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false) }
                _events.send(UiEvent.SaveFailed(retry = ::onSave, message = SAVE_FAILED))
            }
        }
    }

    // ---- SavedStateHandle --------------------------------------------------------------

    private fun persistDraft(draft: ProfileDraft) {
        savedStateHandle[KEY_NAME] = draft.name
        savedStateHandle[KEY_CATEGORIES] = ArrayList(draft.categoryNames)
        savedStateHandle[KEY_ROUND_MODE] = draft.roundMode.name
        savedStateHandle[KEY_ROUND_COUNT] = draft.roundCountText
        savedStateHandle[KEY_WIN_RULE] = draft.winRule.name
    }

    companion object {
        /** Nav argument name of [com.finalround.ui.nav.Destination.ProfileForm.profileId]. */
        const val KEY_PROFILE_ID = "profileId"
        private const val KEY_NAME = "profileForm.name"
        private const val KEY_CATEGORIES = "profileForm.categories"
        private const val KEY_ROUND_MODE = "profileForm.roundMode"
        private const val KEY_ROUND_COUNT = "profileForm.roundCountText"
        private const val KEY_WIN_RULE = "profileForm.winRule"
        private const val KEY_SHOW_ERRORS = "profileForm.showErrors"

        const val SAVE_FAILED = "Couldn't save the game profile."
        const val LOAD_FAILED = "Couldn't load the game profile."
        const val PROFILE_MISSING = "This game profile no longer exists."

        /** Initial draft for a new profile: one empty category row, single-tally. */
        val NEW_DRAFT = ProfileDraft(
            name = "",
            categoryNames = listOf(""),
            roundMode = RoundMode.SINGLE_TALLY,
            roundCountText = "",
        )

        val Factory: ViewModelProvider.Factory = appViewModelFactory { container ->
            ProfileFormViewModel(createSavedStateHandle(), container.profileRepository)
        }

        /**
         * Builds the initial [SavedStateHandle] contents, e.g. for tests:
         * `ProfileFormViewModel(SavedStateHandle(initialState(draft = d)), repo)`.
         */
        fun initialState(profileId: Long? = null, draft: ProfileDraft? = null): Map<String, Any?> =
            buildMap {
                if (profileId != null) put(KEY_PROFILE_ID, profileId)
                if (draft != null) {
                    put(KEY_NAME, draft.name)
                    put(KEY_CATEGORIES, ArrayList(draft.categoryNames))
                    put(KEY_ROUND_MODE, draft.roundMode.name)
                    put(KEY_ROUND_COUNT, draft.roundCountText)
                    put(KEY_WIN_RULE, draft.winRule.name)
                }
            }

        /** Accepts a Long, or a String as some nav argument encodings use. Null = create. */
        private fun readProfileId(handle: SavedStateHandle): ProfileId? =
            when (val raw = handle.get<Any?>(KEY_PROFILE_ID)) {
                is Long -> raw
                is Int -> raw.toLong()
                is String -> raw.toLongOrNull()
                else -> null
            }?.let(::ProfileId)

        private fun restoreDraft(handle: SavedStateHandle): ProfileDraft? {
            val name = handle.get<String>(KEY_NAME) ?: return null
            return ProfileDraft(
                name = name,
                categoryNames = handle.get<ArrayList<String>>(KEY_CATEGORIES)?.toList() ?: emptyList(),
                roundMode = handle.get<String>(KEY_ROUND_MODE)
                    ?.let { runCatching { RoundMode.valueOf(it) }.getOrNull() }
                    ?: RoundMode.SINGLE_TALLY,
                roundCountText = handle.get<String>(KEY_ROUND_COUNT) ?: "",
                winRule = handle.get<String>(KEY_WIN_RULE)
                    ?.let { runCatching { WinRule.valueOf(it) }.getOrNull() }
                    ?: WinRule.HIGHEST_WINS,
            )
        }
    }
}
