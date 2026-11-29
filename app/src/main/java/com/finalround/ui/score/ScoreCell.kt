package com.finalround.ui.score

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.finalround.domain.A11yLabels
import com.finalround.domain.ScoreCellState
import com.finalround.domain.ScoreInput

/** Inline error shown while the typed text is not a valid score (5.6). */
internal const val SCORE_CELL_ERROR_TEXT = "Whole number from −9999 to 9999"

/**
 * One Score_Cell: a numeric text field plus a −/+ Stepper (Requirements 4.4, 5.1–5.7).
 *
 * Local text state is driven by the pure [ScoreCellState] reducer. Valid edits and Stepper
 * taps call [onValueCommitted] with the new stored value (null = empty). Invalid text shows an
 * inline error and is never committed; it reverts to the stored value when the field loses focus.
 *
 * When [storedValue] changes from outside (for example after a reload), the field resyncs unless
 * the user is currently typing in it, so echoes of in-flight commits never clobber keystrokes.
 *
 * Callers rendering many cells in a lazy list should key each cell by its entry id.
 */
@Composable
fun ScoreCell(
    playerName: String,
    categoryName: String,
    storedValue: Int?,
    onValueCommitted: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    round: Int? = null,
) {
    var state by remember { mutableStateOf(ScoreCellState.of(storedValue)) }
    var focused by remember { mutableStateOf(false) }
    val commit by rememberUpdatedState(onValueCommitted)

    fun apply(next: ScoreCellState) {
        val old = state
        state = next
        if (ScoreCellState.shouldCommit(old, next)) commit(next.storedValue)
    }

    // Keep local state in sync with external changes to the stored value.
    LaunchedEffect(storedValue) {
        if (!focused && storedValue != state.storedValue) {
            state = ScoreCellState.of(storedValue)
        }
    }

    val cellLabel = A11yLabels.cell(playerName, categoryName, round)
    val decrementLabel = A11yLabels.decrement(playerName, categoryName)
    val incrementLabel = A11yLabels.increment(playerName, categoryName)
    val isError = state.error != null

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = state.text,
            onValueChange = { apply(ScoreCellState.onTextChanged(state, it)) },
            modifier = Modifier
                .width(120.dp)
                .onFocusChanged { focusState ->
                    val wasFocused = focused
                    focused = focusState.isFocused
                    if (wasFocused && !focusState.isFocused) {
                        // Revert invalid text (5.6). A valid state is unchanged, so nothing commits.
                        state = ScoreCellState.onFocusLost(state)
                        // Pick up any external change that arrived while typing.
                        if (storedValue != state.storedValue) state = ScoreCellState.of(storedValue)
                    }
                }
                .semantics { contentDescription = cellLabel },
            singleLine = true,
            isError = isError,
            supportingText = if (isError) {
                { Text(SCORE_CELL_ERROR_TEXT) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
        )
        Column(verticalArrangement = Arrangement.Center) {
            StepperButton(
                glyph = "+",
                label = incrementLabel,
                onClick = { apply(ScoreCellState.onStepped(state, ScoreInput.increment(state.storedValue))) },
            )
            StepperButton(
                glyph = "−",
                label = decrementLabel,
                onClick = { apply(ScoreCellState.onStepped(state, ScoreInput.decrement(state.storedValue))) },
            )
        }
    }
}

/** A Stepper action with a ≥48dp touch target and an accessible label (5.7). */
@Composable
private fun StepperButton(glyph: String, label: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .semantics { contentDescription = label },
    ) {
        // The glyph is decorative; the button's content description names the action.
        Text(
            text = glyph,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}
