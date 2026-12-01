package com.finalround.ui.finalscore

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import com.finalround.data.AppStateRepository
import com.finalround.data.SessionRepository
import com.finalround.domain.GameSession
import com.finalround.domain.ScoreCalculator
import com.finalround.domain.SessionId
import com.finalround.domain.SessionResult
import com.finalround.domain.SessionStatus
import com.finalround.ui.common.UiEvent
import com.finalround.ui.common.appViewModelFactory
import com.finalround.ui.nav.Destination
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the Final_Score_Screen renders. */
sealed interface FinalScoreUiState {
    data object Loading : FinalScoreUiState

    /**
     * [result] is recalculated from [session] on every emission and never stored, so it cannot
     * drift from the scores (8.5–8.8). [isEditing] is true while "Edit scores" is writing.
     */
    data class Loaded(
        val session: GameSession,
        val result: SessionResult,
        val isEditing: Boolean = false,
    ) : FinalScoreUiState

    /** The session was deleted or never existed. */
    data object Missing : FinalScoreUiState
}

/**
 * Final_Score_Screen state (Req 8.5–8.9).
 *
 * - Observes the session and recalculates with [ScoreCalculator] on every emission.
 * - [onEditScores] sets the session to IN_PROGRESS, marks it as last open, and navigates to
 *   [Destination.ScoreEntry] popping FinalScore (8.9). A failed write emits
 *   [UiEvent.SaveFailed] whose retry re-runs the whole action.
 * - When the session is missing, it emits [UiEvent.ShowMessage] ("This game no longer exists")
 *   followed by [UiEvent.Navigate] to [Destination.SessionList] with `popCurrent = true`, once.
 */
class FinalScoreViewModel(
    savedStateHandle: SavedStateHandle,
    private val sessionRepository: SessionRepository,
    private val appStateRepository: AppStateRepository,
) : ViewModel() {

    /** From the type-safe [Destination.FinalScore] route; the nav arg key is its property name. */
    private val sessionId = SessionId(
        checkNotNull(savedStateHandle.get<Long>(SESSION_ID_KEY)) { "Missing nav arg '$SESSION_ID_KEY'" },
    )

    private val _uiState = MutableStateFlow<FinalScoreUiState>(FinalScoreUiState.Loading)
    val uiState: StateFlow<FinalScoreUiState> = _uiState.asStateFlow()

    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events: Flow<UiEvent> = _events.receiveAsFlow()

    private var editInFlight = false
    private var missingReported = false

    init {
        viewModelScope.launch {
            sessionRepository.observeSession(sessionId).collect { session ->
                if (session == null) {
                    onSessionMissing()
                } else {
                    val isEditing = (_uiState.value as? FinalScoreUiState.Loaded)?.isEditing ?: false
                    _uiState.value = FinalScoreUiState.Loaded(
                        session = session,
                        result = ScoreCalculator.calculate(session),
                        isEditing = isEditing,
                    )
                }
            }
        }
    }

    /** "Edit scores" (8.9). Ignored while a previous attempt is still writing. */
    fun onEditScores() {
        if (editInFlight || _uiState.value !is FinalScoreUiState.Loaded) return
        editInFlight = true
        setEditing(true)
        viewModelScope.launch {
            try {
                sessionRepository.setStatus(sessionId, SessionStatus.IN_PROGRESS)
                appStateRepository.setLastOpenSession(sessionId)
                _events.send(UiEvent.Navigate(Destination.ScoreEntry(sessionId.value), popCurrent = true))
            } catch (e: CancellationException) {
                throw e
            } catch (_: NoSuchElementException) {
                // Deleted between display and tap.
                onSessionMissing()
            } catch (_: Exception) {
                _events.send(UiEvent.SaveFailed(retry = ::onEditScores))
            } finally {
                editInFlight = false
                setEditing(false)
            }
        }
    }

    private suspend fun onSessionMissing() {
        _uiState.value = FinalScoreUiState.Missing
        if (missingReported) return
        missingReported = true
        _events.send(UiEvent.ShowMessage(SESSION_MISSING_MESSAGE))
        _events.send(UiEvent.Navigate(Destination.SessionList, popCurrent = true))
    }

    private fun setEditing(editing: Boolean) {
        _uiState.update { state ->
            if (state is FinalScoreUiState.Loaded) state.copy(isEditing = editing) else state
        }
    }

    companion object {
        const val SESSION_ID_KEY = "sessionId"
        const val SESSION_MISSING_MESSAGE = "This game no longer exists"

        val Factory: ViewModelProvider.Factory = appViewModelFactory { container ->
            FinalScoreViewModel(
                savedStateHandle = createSavedStateHandle(),
                sessionRepository = container.sessionRepository,
                appStateRepository = container.appStateRepository,
            )
        }
    }
}
