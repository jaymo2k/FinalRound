package com.finalround.ui.common

import com.finalround.ui.nav.Destination

/**
 * One-shot events a ViewModel sends to its screen (snackbars, navigation). Screens collect
 * them once each; they are not part of the persistent UI state.
 */
sealed interface UiEvent {

    /**
     * A write to the store failed (Req 6.6). The screen shows [message] in a snackbar with a
     * Retry action that invokes [retry], which re-sends the same write.
     *
     * Not a data class: [retry] is a lambda, so structural equality would be misleading.
     */
    class SaveFailed(
        val retry: () -> Unit,
        val message: String = LATEST_CHANGE_NOT_SAVED,
    ) : UiEvent {
        override fun toString(): String = "SaveFailed(message=$message)"
    }

    /** A plain message, e.g. "Couldn't delete …" or "This game no longer exists". */
    data class ShowMessage(val message: String) : UiEvent

    /**
     * Navigate to [destination]. When [popCurrent] is true, the current destination is
     * removed from the back stack first, e.g. FinalScore → ScoreEntry on "Edit scores"
     * (Req 8.9) or NewSession → ScoreEntry after the session is created.
     */
    data class Navigate(
        val destination: Destination,
        val popCurrent: Boolean = false,
    ) : UiEvent

    companion object {
        const val LATEST_CHANGE_NOT_SAVED = "Your latest change was not saved."
    }
}
