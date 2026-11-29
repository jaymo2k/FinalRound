package com.finalround.ui.score

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import com.finalround.data.AppStateRepository
import com.finalround.data.SessionRepository
import com.finalround.domain.GameSession
import com.finalround.domain.Player
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoreCalculator
import com.finalround.domain.ScoreGrid
import com.finalround.domain.ScoreKey
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import com.finalround.ui.common.UiEvent
import com.finalround.ui.common.appViewModelFactory
import com.finalround.ui.nav.Destination
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Loading state of the observed session. */
sealed interface SessionLoad {
    data object Loading : SessionLoad
    /** [session] already has the user's latest committed values applied (see [ScoreEntryViewModel]). */
    data class Loaded(val session: GameSession) : SessionLoad
    /** The session does not exist (deleted, stale back stack) or could not be read. */
    data object Missing : SessionLoad
}

/** One Score_Cell: the key it writes, its column's category name, and the value to show. */
data class ScoreCellUi(
    val key: ScoreKey,
    val categoryName: String,
    val value: Int?,
)

/** One grid row: a Player and one cell per Scoring_Category in session order (Req 4.1, 4.2, 4.5). */
data class ScoreRowUi(
    val player: Player,
    val cells: List<ScoreCellUi>,
)

/** The "N scores are empty" prompt shown by Who Won (Req 8.3). [emptyEntryCount] is always > 0. */
data class EmptyEntryDialogState(val emptyEntryCount: Int)

/**
 * One Round of the grid. Every Round is shown on the same screen, in order (Req 4.3).
 *
 * @property rows exactly `ScoreGrid.cellsFor(session, round)`, with names and values attached.
 * @property subtotals each Player's running total through this Round, i.e. Rounds 1..[round]
 *   (empty counts as 0), in player order. Null for the last Round (and for single-tally
 *   sessions), so the final Player_Totals stay hidden until Who Won (Req 4.6).
 */
data class RoundUi(
    val round: Int,
    val rows: List<ScoreRowUi>,
    val subtotals: List<Int>?,
)

data class ScoreEntryUiState(
    val load: SessionLoad = SessionLoad.Loading,
    /** Every Round in order; one entry for single-tally sessions. */
    val rounds: List<RoundUi> = emptyList(),
    /** Non-null while the empty-entry prompt is shown (Req 8.3). */
    val emptyEntryDialog: EmptyEntryDialogState? = null,
    /** True while Who Won is marking the session finished; Who Won is ignored meanwhile. */
    val isFinishing: Boolean = false,
) {
    val session: GameSession? get() = (load as? SessionLoad.Loaded)?.session
    val isRoundBased: Boolean get() = session?.roundMode == RoundMode.ROUND_BASED
    /** Number of Rounds; 1 for single-tally sessions. */
    val roundCount: Int get() = session?.rounds?.last ?: 1
    /** Every grid row across all Rounds, in display order. */
    val rows: List<ScoreRowUi> get() = rounds.flatMap { it.rows }
}

/**
 * Score entry screen (Req 4.1–4.6, 5.2–5.6, 6.1, 6.3, 6.6, 8.1–8.4).
 *
 * - Observes the session from the Session_Store and shows every Round at once, with a
 *   per-Round subtotal after each Round except the last.
 * - Marks the session as last open once it first loads (Req 6.3), and clears the marker on
 *   intentional exit: [onBack] and Who Won.
 * - [onValueCommitted] writes to the store right away with no debounce (Req 6.1). Writes to the
 *   same cell are serialized by a per-cell [Mutex] (FIFO), so fast Stepper taps land in order.
 *   On failure it emits [UiEvent.SaveFailed]; Retry re-sends the same write unless the user has
 *   committed a newer value for that cell since (re-sending would overwrite it) (Req 6.6).
 * - The latest committed value per cell is overlaid on the observed session, so the grid keeps
 *   showing what the user entered even if the write failed, and the empty count used by Who Won
 *   never lags behind an in-flight write.
 * - [onWhoWon] shows [EmptyEntryDialogState] iff the empty count is > 0 (Req 8.3); otherwise, or
 *   on [onContinueWhoWon], it sets FINISHED, clears the last-open marker, and emits
 *   `Navigate(FinalScore(id), popCurrent = true)` (Req 8.4). ScoreEntry is popped so "Edit scores"
 *   on the final screen (which pops FinalScore and pushes ScoreEntry) never stacks duplicates.
 *
 * @param logError error logger; defaults to a no-op so plain JVM tests don't hit `android.util.Log`.
 */
class ScoreEntryViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val sessionRepository: SessionRepository,
    private val appStateRepository: AppStateRepository,
    private val logError: (String, Throwable) -> Unit = { _, _ -> },
) : ViewModel() {

    private val sessionId = SessionId(
        checkNotNull(savedStateHandle.get<Long>(ARG_SESSION_ID)) { "Missing nav arg '$ARG_SESSION_ID'" },
    )

    private val storedLoad = MutableStateFlow<SessionLoad>(SessionLoad.Loading)

    /** Latest committed value per cell, overlaid on the stored session. Main-thread only. */
    private val committed = MutableStateFlow<Map<ScoreKey, Int?>>(emptyMap())

    private val _emptyEntryDialog = MutableStateFlow<EmptyEntryDialogState?>(null)

    /** The empty-entry prompt (Req 8.3): non-null exactly when Who Won found empty entries. */
    val emptyEntryDialog: StateFlow<EmptyEntryDialogState?> = _emptyEntryDialog.asStateFlow()

    private val isFinishing = MutableStateFlow(false)

    // Per-cell write serialization. Touched only on the main thread (viewModelScope's dispatcher).
    private val cellLocks = HashMap<ScoreKey, Mutex>()
    private val cellGenerations = HashMap<ScoreKey, Long>()

    private val events = Channel<UiEvent>(Channel.BUFFERED)

    /** One-shot events: save failures, navigation to FinalScore / SessionList, messages. */
    val uiEvents: Flow<UiEvent> = events.receiveAsFlow()

    private val displayedLoad: Flow<SessionLoad> = combine(storedLoad, committed) { load, overlay ->
        if (load is SessionLoad.Loaded && overlay.isNotEmpty()) {
            SessionLoad.Loaded(load.session.withOverlay(overlay))
        } else {
            load
        }
    }

    val uiState: StateFlow<ScoreEntryUiState> = combine(
        displayedLoad,
        _emptyEntryDialog,
        isFinishing,
    ) { load, dialog, finishing ->
        val session = (load as? SessionLoad.Loaded)?.session
        ScoreEntryUiState(
            load = load,
            rounds = session?.let { roundsFor(it) }.orEmpty(),
            emptyEntryDialog = dialog,
            isFinishing = finishing,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ScoreEntryUiState())

    init {
        observeSession()
    }

    /**
     * A Score_Cell committed a valid value (typed or Stepper), or `null` when cleared (Req 5.x).
     * Persists it immediately (Req 6.1). Keys not in the loaded session are ignored.
     */
    fun onValueCommitted(key: ScoreKey, value: Int?) {
        val session = currentStoredSession() ?: return
        if (key !in session.scores) return
        committed.update { it + (key to value) }
        val generation = (cellGenerations[key] ?: 0L) + 1
        cellGenerations[key] = generation
        writeScore(key, value, generation)
    }

    /**
     * Who Won (Req 8.1–8.4). Shows the empty-entry prompt iff any entry is empty; otherwise
     * finishes right away.
     */
    fun onWhoWon() {
        if (isFinishing.value || _emptyEntryDialog.value != null) return
        val session = currentSession() ?: return
        val emptyCount = ScoreCalculator.calculate(session).emptyEntryCount
        if (emptyCount > 0) {
            _emptyEntryDialog.value = EmptyEntryDialogState(emptyCount)
        } else {
            finish()
        }
    }

    /** "Continue" in the empty-entry prompt: empty entries count as 0 (Req 8.2, 8.3). */
    fun onContinueWhoWon() {
        if (_emptyEntryDialog.value == null) return
        _emptyEntryDialog.value = null
        finish()
    }

    /** "Back to scores" or dismissing the empty-entry prompt (Req 8.3). */
    fun onDismissEmptyDialog() {
        _emptyEntryDialog.value = null
    }

    /**
     * The user is leaving on purpose: clears the last-open marker (Req 6.3). The screen pops
     * itself after calling this. The write runs to completion even if the ViewModel is cleared
     * by that pop.
     */
    fun onBack() {
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            withContext(NonCancellable) {
                try {
                    appStateRepository.setLastOpenSession(null)
                } catch (e: Exception) {
                    logError("Couldn't clear last open session", e)
                }
            }
        }
    }

    private fun observeSession() {
        viewModelScope.launch {
            var markedLastOpen = false
            sessionRepository.observeSession(sessionId)
                .catch { e ->
                    logError("Couldn't observe session ${sessionId.value}", e)
                    emit(null)
                }
                .collect { session ->
                    if (session == null) {
                        // Report once, whether it never existed or was deleted while open.
                        if (storedLoad.value != SessionLoad.Missing) {
                            storedLoad.value = SessionLoad.Missing
                            events.send(UiEvent.ShowMessage(MSG_SESSION_MISSING))
                            events.send(UiEvent.Navigate(Destination.SessionList, popCurrent = true))
                        }
                        return@collect
                    }
                    storedLoad.value = SessionLoad.Loaded(session)
                    if (!markedLastOpen) {
                        markedLastOpen = true
                        markLastOpen()
                    }
                }
        }
    }

    private fun markLastOpen() {
        viewModelScope.launch {
            try {
                appStateRepository.setLastOpenSession(sessionId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Not a user change; scores still save. Only reopen-on-restart is affected.
                logError("Couldn't mark session ${sessionId.value} as last open", e)
            }
        }
    }

    private fun writeScore(key: ScoreKey, value: Int?, generation: Long) {
        val lock = cellLocks.getOrPut(key) { Mutex() }
        viewModelScope.launch {
            lock.withLock {
                try {
                    sessionRepository.setScore(sessionId, key, value)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logError("Couldn't save score $key in session ${sessionId.value}", e)
                    events.send(
                        UiEvent.SaveFailed(retry = {
                            // A newer commit for this cell supersedes this one; don't overwrite it.
                            if (cellGenerations[key] == generation) writeScore(key, value, generation)
                        }),
                    )
                }
            }
        }
    }

    private fun finish() {
        if (isFinishing.value) return
        isFinishing.value = true
        viewModelScope.launch {
            try {
                // Let queued score writes land first so FinalScore reads the latest values.
                cellLocks.values.toList().forEach { it.withLock { } }
                sessionRepository.setStatus(sessionId, SessionStatus.FINISHED)
            } catch (e: CancellationException) {
                isFinishing.value = false
                throw e
            } catch (e: Exception) {
                logError("Couldn't finish session ${sessionId.value}", e)
                isFinishing.value = false
                events.send(UiEvent.SaveFailed(retry = ::finish))
                return@launch
            }
            try {
                appStateRepository.setLastOpenSession(null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Harmless: lastOpenSessionId() ignores finished sessions and clears the marker.
                logError("Couldn't clear last open session", e)
            }
            // isFinishing stays true: we are leaving, and further Who Won taps must be ignored.
            events.send(UiEvent.Navigate(Destination.FinalScore(sessionId.value), popCurrent = true))
        }
    }

    /** The displayed session: stored values with the user's latest commits applied. */
    private fun currentSession(): GameSession? =
        currentStoredSession()?.withOverlay(committed.value)

    private fun currentStoredSession(): GameSession? =
        (storedLoad.value as? SessionLoad.Loaded)?.session

    companion object {
        /** Nav argument name; matches [Destination.ScoreEntry.sessionId]. */
        const val ARG_SESSION_ID = "sessionId"

        const val MSG_SESSION_MISSING = "This game no longer exists"

        private const val TAG = "ScoreEntryViewModel"

        /** Builds the grid rows from [ScoreGrid.cellsFor] (Req 4.1, 4.2, 4.5). */
        internal fun rowsFor(session: GameSession, round: Int): List<ScoreRowUi> {
            val categoryNames = session.categories.associate { it.id to it.name }
            return ScoreGrid.cellsFor(session, round).mapIndexed { index, keys ->
                ScoreRowUi(
                    player = session.players[index],
                    cells = keys.map { key ->
                        ScoreCellUi(key, categoryNames.getValue(key.categoryId), session.scores[key])
                    },
                )
            }
        }

        /**
         * Every Round's rows, with per-Round subtotals after each Round except the last
         * (Req 4.3, 4.6).
         */
        internal fun roundsFor(session: GameSession): List<RoundUi> {
            val last = session.rounds.last
            // Running total per player (player order) through the current round.
            val runningTotals = IntArray(session.players.size)
            return session.rounds.map { round ->
                val rows = rowsFor(session, round)
                rows.forEachIndexed { i, row -> runningTotals[i] += row.cells.sumOf { it.value ?: 0 } }
                RoundUi(
                    round = round,
                    rows = rows,
                    subtotals = if (round == last) null else runningTotals.toList(),
                )
            }
        }

        /** Applies [overlay] to keys the session has; never adds keys (keeps the grid invariant). */
        private fun GameSession.withOverlay(overlay: Map<ScoreKey, Int?>): GameSession {
            if (overlay.isEmpty()) return this
            val merged = LinkedHashMap(scores)
            for ((key, value) in overlay) if (key in merged) merged[key] = value
            return copy(scores = merged)
        }

        val Factory: ViewModelProvider.Factory = appViewModelFactory { container ->
            ScoreEntryViewModel(
                savedStateHandle = createSavedStateHandle(),
                sessionRepository = container.sessionRepository,
                appStateRepository = container.appStateRepository,
                logError = { msg, t -> Log.e(TAG, msg, t) },
            )
        }
    }
}
