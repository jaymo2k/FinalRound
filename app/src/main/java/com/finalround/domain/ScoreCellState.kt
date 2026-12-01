package com.finalround.domain

/** Why the typed text in a Score_Cell was rejected (Requirement 5.6). */
enum class ScoreCellError { NOT_INTEGER, OUT_OF_RANGE }

/**
 * UI state of one Score_Cell.
 *
 * - [text] is what the field currently shows, which may be invalid.
 * - [storedValue] is the last valid Score_Entry value (null = empty). Invalid text never changes it.
 * - [error] is non-null exactly while [text] is invalid.
 *
 * All transitions are pure. A caller commits to storage when [shouldCommit] is true for the
 * old and new state.
 */
data class ScoreCellState(
    val text: String,
    val storedValue: Int?,
    val error: ScoreCellError? = null,
) {
    companion object {
        /** Initial state for a cell showing [storedValue] with no error. */
        fun of(storedValue: Int?): ScoreCellState = ScoreCellState(textFor(storedValue), storedValue, null)

        /**
         * Applies typed [text]. Valid text (including blank, which clears the cell) becomes the
         * stored value. Invalid text is kept on screen with an error, and the stored value stays
         * at the last valid value (5.6).
         */
        fun onTextChanged(state: ScoreCellState, text: String): ScoreCellState =
            when (val result = ScoreInput.parse(text)) {
                is ScoreInput.ParseResult.Valid -> ScoreCellState(text, result.value, null)
                ScoreInput.ParseResult.NotInteger -> state.copy(text = text, error = ScoreCellError.NOT_INTEGER)
                ScoreInput.ParseResult.OutOfRange -> state.copy(text = text, error = ScoreCellError.OUT_OF_RANGE)
            }

        /**
         * Applies raw keyboard input through [ScoreInput.mask]. An edit the mask rejects (a
         * fifth digit) leaves [state] unchanged; otherwise the masked text goes through
         * [onTextChanged]. The only invalid text left is a lone "-", which keeps the stored
         * value and reverts on focus loss.
         */
        fun onInput(state: ScoreCellState, raw: String): ScoreCellState {
            val masked = ScoreInput.mask(raw) ?: return state
            return onTextChanged(state, masked)
        }

        /**
         * Applies a Stepper result (already clamped by [ScoreInput.increment]/[ScoreInput.decrement]).
         * The text is replaced by the new value and any error is cleared.
         */
        fun onStepped(state: ScoreCellState, newValue: Int): ScoreCellState =
            ScoreCellState(textFor(newValue), newValue, null)

        /** Reverts invalid text to the stored value and clears the error. Valid state is unchanged. */
        fun onFocusLost(state: ScoreCellState): ScoreCellState =
            if (state.error == null) state else ScoreCellState(textFor(state.storedValue), state.storedValue, null)

        /** True when the transition from [old] to [new] changed the stored value and should be persisted. */
        fun shouldCommit(old: ScoreCellState, new: ScoreCellState): Boolean =
            new.error == null && new.storedValue != old.storedValue

        private fun textFor(value: Int?): String = value?.toString() ?: ""
    }
}
