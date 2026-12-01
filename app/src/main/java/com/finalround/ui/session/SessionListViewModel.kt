package com.finalround.ui.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.finalround.data.AppStateRepository
import com.finalround.data.SessionRepository
import com.finalround.domain.SessionGroup
import com.finalround.domain.SessionGrouping
import com.finalround.domain.SessionStatus
import com.finalround.domain.SessionSummary
import com.finalround.domain.Sorting
import com.finalround.ui.common.UiEvent
import com.finalround.ui.common.appViewModelFactory
import com.finalround.ui.nav.Destination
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** UI state for the session list screen. */
data class SessionListUiState(
    /** Sessions newest first (Req 7.1). */
    val sessions: List<SessionSummary> = emptyList(),
    /** True until the first list arrives from the store. */
    val isLoading: Boolean = true,
    /** The session awaiting delete confirmation, or null when no prompt is shown (Req 7.4). */
    val pendingDelete: SessionSummary? = null,
    /**
     * Expanded/collapsed choices the user made, by [SessionGroup.key]. Groups without a choice
     * use the default: open only while they contain an in-progress game.
     */
    val groupExpansion: Map<String, Boolean> = emptyMap(),
) {
    /** [sessions] grouped by game profile, groups ordered by their newest session. */
    val groups: List<SessionGroup> get() = SessionGrouping.group(sessions)

    fun isExpanded(group: SessionGroup): Boolean =
        groupExpansion[group.key] ?: (group.inProgressCount > 0)
}

/**
 * Backs the session list: sessions newest first (Req 7.1), tap routing by status
 * (Req 7.2, 7.3), and the two-step delete flow (request → confirm/cancel, Req 7.4, 7.5).
 *
 * Last-open marker on delete: [AppStateRepository] only exposes the validating
 * [AppStateRepository.lastOpenSessionId] and [AppStateRepository.setLastOpenSession], so the
 * marker is read *before* the delete (afterwards it would no longer validate) and cleared
 * once the delete succeeds if it pointed at the deleted session. A marker for a finished
 * session is already cleared by the read itself, so only in-progress matches need clearing.
 * A failure while clearing is ignored: the delete itself succeeded, and the next
 * `lastOpenSessionId()` call clears a marker whose session no longer exists.
 */
class SessionListViewModel(
    private val sessionRepository: SessionRepository,
    private val appStateRepository: AppStateRepository,
) : ViewModel() {

    private val pendingDelete = MutableStateFlow<SessionSummary?>(null)

    /** Kept for the life of the ViewModel (survives rotation and back-navigation to the list). */
    private val groupExpansion = MutableStateFlow<Map<String, Boolean>>(emptyMap())

    private val _events = Channel<UiEvent>(Channel.BUFFERED)

    /** One-shot events (navigation, delete failures). Each event is delivered to one collector once. */
    val events: Flow<UiEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<SessionListUiState> =
        combine(
            sessionRepository.observeSessions().map { Sorting.sessionsNewestFirst(it) },
            pendingDelete.asStateFlow(),
            groupExpansion.asStateFlow(),
        ) { sessions, pending, expansion ->
            SessionListUiState(
                sessions = sessions,
                isLoading = false,
                pendingDelete = pending,
                groupExpansion = expansion,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = SessionListUiState(),
        )

    /** Opens Score_Entry for an in-progress session (Req 7.2), Final_Score for a finished one (Req 7.3). */
    fun onSessionSelected(session: SessionSummary) {
        val destination = destinationFor(session)
        viewModelScope.launch { _events.send(UiEvent.Navigate(destination)) }
    }

    /** Expands a collapsed group or collapses an expanded one. */
    fun onGroupToggled(groupKey: String) {
        val state = uiState.value
        val group = state.groups.firstOrNull { it.key == groupKey } ?: return
        val expanded = state.isExpanded(group)
        // Stored as an explicit choice, so it sticks even if the group's default later changes
        // (e.g. its last in-progress game finishes).
        groupExpansion.update { it + (groupKey to !expanded) }
    }

    /** Shows the confirmation prompt for [session]. Nothing is deleted yet (Req 7.4). */
    fun onDeleteRequested(session: SessionSummary) {
        pendingDelete.value = session
    }

    /** Dismisses the confirmation prompt without deleting. */
    fun onDeleteCancelled() {
        pendingDelete.value = null
    }

    /**
     * Deletes the pending session (Req 7.5) and clears the last-open marker if it pointed at
     * it. No-op when no deletion was requested.
     */
    fun onDeleteConfirmed() {
        val session = pendingDelete.value ?: return
        pendingDelete.value = null
        viewModelScope.launch {
            // Read before deleting: lastOpenSessionId() only returns ids of existing sessions.
            val lastOpen = try {
                appStateRepository.lastOpenSessionId()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null // Self-heals on the next read once the session is gone.
            }
            try {
                sessionRepository.delete(session.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(UiEvent.ShowMessage(deleteFailedMessage(session.title)))
                return@launch
            }
            if (lastOpen == session.id) {
                try {
                    appStateRepository.setLastOpenSession(null)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Ignored: the marker now points at a missing session and is cleared on next read.
                }
            }
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        fun deleteFailedMessage(gameName: String): String = "Couldn't delete \"$gameName\"."

        /** Route for tapping [session]: by status (Req 7.2, 7.3). */
        fun destinationFor(session: SessionSummary): Destination =
            when (session.status) {
                SessionStatus.IN_PROGRESS -> Destination.ScoreEntry(session.id.value)
                SessionStatus.FINISHED -> Destination.FinalScore(session.id.value)
            }

        val Factory: ViewModelProvider.Factory = appViewModelFactory { container ->
            SessionListViewModel(
                sessionRepository = container.sessionRepository,
                appStateRepository = container.appStateRepository,
            )
        }
    }
}
