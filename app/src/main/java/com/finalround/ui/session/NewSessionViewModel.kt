package com.finalround.ui.session

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import com.finalround.data.ProfileRepository
import com.finalround.data.SessionRepository
import com.finalround.domain.GameProfile
import com.finalround.domain.PlayerListValidator
import com.finalround.domain.PlayerValidationResult
import com.finalround.domain.ProfileId
import com.finalround.domain.SessionFactory
import com.finalround.domain.SessionNameRules
import com.finalround.ui.common.UiEvent
import com.finalround.ui.common.appViewModelFactory
import com.finalround.ui.nav.Destination
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant

/** Loading state of the profile the new session is started from. */
sealed interface ProfileLoad {
    data object Loading : ProfileLoad
    data class Loaded(val profile: GameProfile) : ProfileLoad
    /** The profile id from the nav args no longer exists (deleted, stale back stack). */
    data object Missing : ProfileLoad
    /** Reading the profile threw. */
    data object Failed : ProfileLoad
}

data class NewSessionUiState(
    val profile: ProfileLoad = ProfileLoad.Loading,
    val playerNames: List<String> = listOf(""),
    /**
     * Validation errors for [playerNames]. Empty-valid until the user first presses confirm;
     * after that it tracks every edit live, so errors clear as the user fixes them.
     */
    val validation: PlayerValidationResult = NO_ERRORS,
    /** True while `SessionRepository.create` is running; confirm is ignored meanwhile. */
    val isCreating: Boolean = false,
    /** Optional session name as typed. Blank means no name. */
    val sessionName: String = "",
    /** True once confirm was attempted and [sessionName] is over [SessionNameRules.NAME_MAX]. */
    val sessionNameTooLong: Boolean = false,
) {
    val canAddPlayer: Boolean get() = playerNames.size < PlayerListValidator.PLAYER_COUNT_RANGE.last
    val canRemovePlayer: Boolean get() = playerNames.size > PlayerListValidator.PLAYER_COUNT_RANGE.first
    val canConfirm: Boolean get() = profile is ProfileLoad.Loaded && !isCreating

    /** Count of errors for the "Fix N errors" live-region announcement. */
    val errorCount: Int
        get() = validation.nameErrors.size +
            (if (validation.countError != null) 1 else 0) +
            (if (sessionNameTooLong) 1 else 0)

    companion object {
        val NO_ERRORS = PlayerValidationResult(countError = null, nameErrors = emptyMap())
    }
}

/**
 * New-session screen (Req 3.1–3.6).
 *
 * The player name list and the "confirm was attempted" flag live in [SavedStateHandle], so
 * typed names survive process death. On [confirm] the list is validated with
 * [PlayerListValidator]; only a valid list goes through [SessionFactory.create] and
 * [SessionRepository.create]. On success it emits
 * `Navigate(ScoreEntry(sessionId), popCurrent = true)`: NewSession is popped so Back from the
 * score grid returns to where the user came from, not to an already-used player form that
 * would start a duplicate session. On failure it emits [UiEvent.SaveFailed] whose retry
 * re-runs [confirm].
 *
 * @param clock source of the session's creation timestamp; injectable for deterministic tests.
 * @param logError error logger; defaults to a no-op so plain JVM tests don't hit `android.util.Log`.
 */
class NewSessionViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val profileRepository: ProfileRepository,
    private val sessionRepository: SessionRepository,
    private val clock: () -> Instant = Instant::now,
    private val logError: (String, Throwable) -> Unit = { _, _ -> },
) : ViewModel() {

    private val profileId = ProfileId(
        checkNotNull(savedStateHandle.get<Long>(ARG_PROFILE_ID)) { "Missing nav arg '$ARG_PROFILE_ID'" },
    )

    private val profileLoad = MutableStateFlow<ProfileLoad>(ProfileLoad.Loading)
    private val isCreating = MutableStateFlow(false)

    private val events = Channel<UiEvent>(Channel.BUFFERED)

    /** One-shot events: navigation to ScoreEntry, save failures, "game no longer exists". */
    val uiEvents: Flow<UiEvent> = events.receiveAsFlow()

    val uiState: StateFlow<NewSessionUiState> = combine(
        profileLoad,
        savedStateHandle.getStateFlow(KEY_PLAYER_NAMES, arrayListOf("")),
        savedStateHandle.getStateFlow(KEY_SHOW_ERRORS, false),
        isCreating,
        savedStateHandle.getStateFlow(KEY_SESSION_NAME, ""),
    ) { profile, names, showErrors, creating, sessionName ->
        NewSessionUiState(
            profile = profile,
            playerNames = names,
            validation = if (showErrors) PlayerListValidator.validate(names) else NewSessionUiState.NO_ERRORS,
            isCreating = creating,
            sessionName = sessionName,
            sessionNameTooLong = showErrors && SessionNameRules.isTooLong(sessionName),
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, NewSessionUiState())

    init {
        loadProfile()
    }

    /** A fresh copy each read: mutating the stored instance would make getStateFlow skip the emission. */
    private val names: ArrayList<String>
        get() = ArrayList(savedStateHandle.get<ArrayList<String>>(KEY_PLAYER_NAMES) ?: listOf(""))

    private fun setNames(value: List<String>) {
        savedStateHandle[KEY_PLAYER_NAMES] = ArrayList(value)
    }

    fun onSessionNameChange(name: String) {
        savedStateHandle[KEY_SESSION_NAME] = name
    }

    fun onPlayerNameChange(index: Int, name: String) {
        val current = names
        if (index !in current.indices) return
        current[index] = name
        setNames(current)
    }

    /** Appends an empty name row. No-op at the 12-player maximum (Req 3.2). */
    fun addPlayer() {
        val current = names
        if (current.size >= PlayerListValidator.PLAYER_COUNT_RANGE.last) return
        setNames(current + "")
    }

    /** Removes the row at [index]. No-op if it would drop below 1 row (Req 3.2). */
    fun removePlayer(index: Int) {
        val current = names
        if (index !in current.indices || current.size <= PlayerListValidator.PLAYER_COUNT_RANGE.first) return
        current.removeAt(index)
        setNames(current)
    }

    /**
     * Validates and, when valid, creates and persists the session (Req 3.2–3.6). An invalid
     * list shows errors and creates nothing.
     */
    fun confirm() {
        val profile = (profileLoad.value as? ProfileLoad.Loaded)?.profile ?: return
        if (isCreating.value) return

        savedStateHandle[KEY_SHOW_ERRORS] = true
        val playerNames = names.toList()
        val sessionName = savedStateHandle.get<String>(KEY_SESSION_NAME).orEmpty()
        if (!PlayerListValidator.validate(playerNames).isValid) return
        if (SessionNameRules.isTooLong(sessionName)) return

        isCreating.value = true
        viewModelScope.launch {
            try {
                val session = SessionFactory.create(profile, playerNames, clock(), sessionName)
                val sessionId = sessionRepository.create(session)
                events.send(UiEvent.Navigate(Destination.ScoreEntry(sessionId.value), popCurrent = true))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logError("Couldn't create session for profile ${profileId.value}", e)
                events.send(UiEvent.SaveFailed(retry = ::confirm, message = MSG_CREATE_FAILED))
            } finally {
                isCreating.value = false
            }
        }
    }

    private fun loadProfile() {
        viewModelScope.launch {
            val result = try {
                profileRepository.get(profileId)?.let { ProfileLoad.Loaded(it) } ?: ProfileLoad.Missing
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logError("Couldn't load profile ${profileId.value}", e)
                ProfileLoad.Failed
            }
            profileLoad.value = result
            when (result) {
                ProfileLoad.Missing -> events.send(UiEvent.ShowMessage(MSG_PROFILE_MISSING))
                ProfileLoad.Failed -> events.send(UiEvent.ShowMessage(MSG_PROFILE_LOAD_FAILED))
                else -> Unit
            }
        }
    }

    companion object {
        /** Nav argument name; matches [Destination.NewSession.profileId]. */
        const val ARG_PROFILE_ID = "profileId"
        internal const val KEY_PLAYER_NAMES = "playerNames"
        internal const val KEY_SHOW_ERRORS = "showErrors"
        internal const val KEY_SESSION_NAME = "sessionName"

        const val MSG_CREATE_FAILED = "Couldn't start the game."
        const val MSG_PROFILE_MISSING = "This game no longer exists"
        const val MSG_PROFILE_LOAD_FAILED = "Couldn't load the game profile."

        private const val TAG = "NewSessionViewModel"

        val Factory: ViewModelProvider.Factory = appViewModelFactory { container ->
            NewSessionViewModel(
                savedStateHandle = createSavedStateHandle(),
                profileRepository = container.profileRepository,
                sessionRepository = container.sessionRepository,
                logError = { msg, t -> Log.e(TAG, msg, t) },
            )
        }
    }
}
