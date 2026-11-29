package com.finalround.ui.score

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.finalround.domain.A11yLabels
import com.finalround.domain.ScoreCellState
import com.finalround.domain.ScoreInput

/** Width of the numeric field; fits "-9999" in bodyLarge with the tight content padding below. */
internal val SCORE_FIELD_WIDTH: Dp = 60.dp

/** Width of the −/+ Stepper column (Material's 48dp minimum touch target). */
internal val SCORE_STEPPER_WIDTH: Dp = 48.dp

/**
 * One Score_Cell: a numeric text field plus a −/+ Stepper (Requirements 4.4, 5.1–5.7).
 *
 * Local text state is driven by the pure [ScoreCellState] reducer. Valid edits and Stepper
 * taps call [onValueCommitted] with the new stored value (null = empty). Typing is masked by
 * [ScoreInput.mask] (digits and a leading '-', at most four digits), so no error is ever shown.
 * A lone "-" is never committed and reverts to the stored value when the field loses focus.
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

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        ScoreField(
            text = state.text,
            cellLabel = cellLabel,
            onTextChange = { apply(ScoreCellState.onInput(state, it)) },
            onFocusChange = { isFocused ->
                val wasFocused = focused
                focused = isFocused
                if (wasFocused && !isFocused) {
                    // A lone "-" never commits; revert it to the stored value.
                    state = ScoreCellState.onFocusLost(state)
                    // Pick up any external change that arrived while typing.
                    if (storedValue != state.storedValue) state = ScoreCellState.of(storedValue)
                }
            },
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

/**
 * A compact outlined numeric field. Built from [BasicTextField] plus Material's outlined
 * decoration because a stock OutlinedTextField's 16dp side padding leaves no room for "-9999"
 * at [SCORE_FIELD_WIDTH].
 */
@Composable
private fun ScoreField(
    text: String,
    cellLabel: String,
    onTextChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val colors = OutlinedTextFieldDefaults.colors()
    val scheme = MaterialTheme.colorScheme

    BasicTextField(
        value = text,
        onValueChange = onTextChange,
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
        ),
        cursorBrush = SolidColor(scheme.primary),
        interactionSource = interactionSource,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done,
        ),
        modifier = Modifier
            .width(SCORE_FIELD_WIDTH)
            .heightIn(min = 48.dp)
            .onFocusChanged { onFocusChange(it.isFocused) }
            .semantics { contentDescription = cellLabel },
        decorationBox = { innerTextField ->
            OutlinedTextFieldDefaults.DecorationBox(
                value = text,
                innerTextField = innerTextField,
                enabled = true,
                singleLine = true,
                visualTransformation = VisualTransformation.None,
                interactionSource = interactionSource,
                isError = false,
                colors = colors,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                container = {
                    OutlinedTextFieldDefaults.Container(
                        enabled = true,
                        isError = false,
                        interactionSource = interactionSource,
                        colors = colors,
                    )
                },
            )
        },
    )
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
