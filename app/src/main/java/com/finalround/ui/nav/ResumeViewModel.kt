package com.finalround.ui.nav

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.finalround.data.AppStateRepository
import com.finalround.ui.common.appViewModelFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Outcome of the launch-time "reopen the last open session" lookup (Req 6.3). */
sealed interface ResumeState {
    /** The lookup is still running. The UI shows a blank screen so the list does not flash. */
    data object Pending : ResumeState

    /** The lookup is done. [sessionId] is the session to reopen, or null for none. */
    data class Ready(val sessionId: Long?) : ResumeState
}

/**
 * Activity-scoped ViewModel that reads [AppStateRepository.lastOpenSessionId] once per fresh
 * launch (Req 6.3).
 *
 * - [freshLaunch] is only honored when the ViewModel is first created. On a configuration
 *   change the same instance is reused, so the lookup is not repeated, and a resume that has
 *   not yet been applied is still delivered to the new activity.
 * - After process death with saved state the activity passes `freshLaunch = false`; Navigation
 *   restores the back stack itself, so no lookup happens.
 * - The NavHost calls [onResumeHandled] after pushing `ScoreEntry`, which turns the state into
 *   `Ready(null)` so the push never happens twice.
 */
class ResumeViewModel(
    private val appStateRepository: AppStateRepository,
    freshLaunch: Boolean,
    private val logError: (String, Throwable) -> Unit = { _, _ -> },
) : ViewModel() {

    private val _state = MutableStateFlow<ResumeState>(
        if (freshLaunch) ResumeState.Pending else ResumeState.Ready(null),
    )
    val state: StateFlow<ResumeState> = _state.asStateFlow()

    init {
        if (freshLaunch) {
            viewModelScope.launch {
                val id = try {
                    appStateRepository.lastOpenSessionId()?.value
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // A failed read must not block the app: fall back to the session list.
                    logError("Could not read the last open session", e)
                    null
                }
                // Only resolve if nothing else has (onResumeHandled cannot run while Pending,
                // but keep the transition one-way regardless).
                if (_state.value == ResumeState.Pending) _state.value = ResumeState.Ready(id)
            }
        }
    }

    /** Marks the pending resume as applied, so later compositions never push it again. */
    fun onResumeHandled() {
        if (_state.value is ResumeState.Ready) _state.value = ResumeState.Ready(null)
    }

    companion object {
        private const val TAG = "ResumeViewModel"

        /** [freshLaunch] should be `savedInstanceState == null` in the activity's `onCreate`. */
        fun factory(freshLaunch: Boolean): ViewModelProvider.Factory = appViewModelFactory { container ->
            ResumeViewModel(
                appStateRepository = container.appStateRepository,
                freshLaunch = freshLaunch,
                logError = { msg, t -> Log.e(TAG, msg, t) },
            )
        }
    }
}
