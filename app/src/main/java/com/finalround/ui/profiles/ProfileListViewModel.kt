package com.finalround.ui.profiles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finalround.data.ProfileRepository
import com.finalround.domain.ProfileSummary
import com.finalround.domain.Sorting
import com.finalround.ui.common.UiEvent
import com.finalround.ui.common.appViewModelFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.Collator

/** UI state for the profile list screen. */
data class ProfileListUiState(
    /** Profiles sorted alphabetically by name (Req 2.1). */
    val profiles: List<ProfileSummary> = emptyList(),
    /** True until the first list arrives from the store. */
    val isLoading: Boolean = true,
    /** The profile awaiting delete confirmation, or null when no prompt is shown (Req 2.5). */
    val pendingDelete: ProfileSummary? = null,
)

/**
 * Backs the profile list: sorted profiles (Req 2.1) and the two-step delete flow
 * (request → confirm/cancel, Req 2.5, 2.6). A failed delete emits [UiEvent.ShowMessage].
 */
class ProfileListViewModel(
    private val profileRepository: ProfileRepository,
    private val collator: Collator = defaultCollator(),
) : ViewModel() {

    private val pendingDelete = MutableStateFlow<ProfileSummary?>(null)

    private val _events = Channel<UiEvent>(Channel.BUFFERED)

    /** One-shot events (delete failures). Each event is delivered to one collector once. */
    val events: Flow<UiEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<ProfileListUiState> =
        combine(
            profileRepository.observeProfiles().map { Sorting.profilesByName(it, collator) },
            pendingDelete.asStateFlow(),
        ) { profiles, pending ->
            ProfileListUiState(profiles = profiles, isLoading = false, pendingDelete = pending)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = ProfileListUiState(),
        )

    /** Shows the confirmation prompt for [profile]. Nothing is deleted yet (Req 2.5). */
    fun onDeleteRequested(profile: ProfileSummary) {
        pendingDelete.value = profile
    }

    /** Dismisses the confirmation prompt without deleting. */
    fun onDeleteCancelled() {
        pendingDelete.value = null
    }

    /** Deletes the pending profile (Req 2.6). No-op when no deletion was requested. */
    fun onDeleteConfirmed() {
        val profile = pendingDelete.value ?: return
        pendingDelete.value = null
        viewModelScope.launch {
            try {
                profileRepository.delete(profile.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowMessage(deleteFailedMessage(profile.name)))
            }
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        fun deleteFailedMessage(profileName: String): String = "Couldn't delete \"$profileName\"."

        /** Device-locale collator at SECONDARY strength, so "apple" sorts next to "Apple". */
        fun defaultCollator(): Collator =
            Collator.getInstance().apply { strength = Collator.SECONDARY }

        val Factory = appViewModelFactory { container ->
            ProfileListViewModel(container.profileRepository)
        }
    }
}
