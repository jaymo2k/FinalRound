package com.finalround.ui.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.finalround.domain.GameProfile
import com.finalround.domain.PlayerCountError
import com.finalround.domain.PlayerListValidator
import com.finalround.domain.PlayerNameError
import com.finalround.domain.PlayerValidationResult
import com.finalround.domain.ProfileId
import com.finalround.domain.RoundMode
import com.finalround.domain.SessionNameRules
import com.finalround.ui.common.UiEvent
import com.finalround.ui.theme.FinalRoundTheme
import kotlinx.coroutines.launch

/** Test tags for UI tests (task 11.8). */
object NewSessionTestTags {
    const val CONFIRM = "newSession_confirm"
    const val ADD_PLAYER = "newSession_addPlayer"
    const val ERROR_SUMMARY = "newSession_errorSummary"
    const val SESSION_NAME = "newSession_sessionName"
    fun nameField(index: Int) = "newSession_name_$index"
    fun removeButton(index: Int) = "newSession_remove_$index"
}

/**
 * Collects [NewSessionViewModel] state and one-shot events and renders [NewSessionScreen].
 *
 * - [UiEvent.Navigate] (ScoreEntry once the session is persisted, Req 3.6) is forwarded to
 *   [onNavigate]; the NavHost performs it.
 * - [UiEvent.SaveFailed] shows a snackbar with Retry, and [UiEvent.ShowMessage] a plain one.
 *   Snackbars are launched separately so they never delay navigation.
 */
@Composable
fun NewSessionRoute(
    onNavigate: (UiEvent.Navigate) -> Unit,
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    viewModel: NewSessionViewModel = viewModel(factory = NewSessionViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnNavigate by rememberUpdatedState(onNavigate)
    val scope = rememberCoroutineScope()

    LaunchedEffect(viewModel) {
        viewModel.uiEvents.collect { event ->
            when (event) {
                is UiEvent.Navigate -> currentOnNavigate(event)
                is UiEvent.ShowMessage -> scope.launch {
                    snackbarHostState.showSnackbar(event.message)
                }
                is UiEvent.SaveFailed -> scope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = "Retry",
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) event.retry()
                }
            }
        }
    }

    NewSessionScreen(
        uiState = uiState,
        onSessionNameChange = viewModel::onSessionNameChange,
        onPlayerNameChange = viewModel::onPlayerNameChange,
        onAddPlayer = viewModel::addPlayer,
        onRemovePlayer = viewModel::removePlayer,
        onConfirm = viewModel::confirm,
        onNavigateUp = onNavigateUp,
        modifier = modifier,
        snackbarHostState = snackbarHostState,
    )
}

/**
 * Player entry for a new session (Req 3.2–3.4, 3.6). Stateless: render [uiState] and report
 * user intent through the lambdas. Wire them to [NewSessionViewModel]; navigation and
 * snackbars for its `uiEvents` are handled by the caller (task 12.1) via [snackbarHostState].
 *
 * On confirm with an invalid list, focus moves to the first invalid field and a polite live
 * region announces "Fix N errors to start". The ViewModel does the authoritative validation;
 * the screen re-runs the same pure [PlayerListValidator] only to pick the field to focus.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewSessionScreen(
    uiState: NewSessionUiState,
    onPlayerNameChange: (index: Int, name: String) -> Unit,
    onAddPlayer: () -> Unit,
    onRemovePlayer: (index: Int) -> Unit,
    onConfirm: () -> Unit,
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onSessionNameChange: (String) -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = (uiState.profile as? ProfileLoad.Loaded)
                            ?.let { "New ${it.profile.name} game" } ?: "New game",
                        modifier = Modifier.semantics { heading() },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateUp) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
        ) {
            when (uiState.profile) {
                ProfileLoad.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                ProfileLoad.Missing -> CenteredMessage(NewSessionViewModel.MSG_PROFILE_MISSING)
                ProfileLoad.Failed -> CenteredMessage(NewSessionViewModel.MSG_PROFILE_LOAD_FAILED)
                is ProfileLoad.Loaded -> PlayerForm(
                    uiState = uiState,
                    onSessionNameChange = onSessionNameChange,
                    onPlayerNameChange = onPlayerNameChange,
                    onAddPlayer = onAddPlayer,
                    onRemovePlayer = onRemovePlayer,
                    onConfirm = onConfirm,
                )
            }
        }
    }
}

@Composable
private fun CenteredMessage(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun PlayerForm(
    uiState: NewSessionUiState,
    onSessionNameChange: (String) -> Unit,
    onPlayerNameChange: (Int, String) -> Unit,
    onAddPlayer: () -> Unit,
    onRemovePlayer: (Int) -> Unit,
    onConfirm: () -> Unit,
) {
    val names = uiState.playerNames
    val focusManager = LocalFocusManager.current
    // At most 12 rows, so a plain scrolling Column keeps every field composed and focusable.
    val focusRequesters = remember(names.size) { List(names.size) { FocusRequester() } }
    val sessionNameFocus = remember { FocusRequester() }
    // Player row index to focus, or SESSION_NAME_FOCUS for the session name field.
    var pendingFocus by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(pendingFocus, focusRequesters) {
        val index = pendingFocus ?: return@LaunchedEffect
        // A newly added row may not be in uiState yet; keep the request until it is.
        val requester = if (index == SESSION_NAME_FOCUS) {
            sessionNameFocus
        } else {
            focusRequesters.getOrNull(index) ?: return@LaunchedEffect
        }
        requester.requestFocus()
        pendingFocus = null
    }

    val confirm = {
        // The session name field sits above the players, so it is focused first.
        val firstInvalid = if (SessionNameRules.isTooLong(uiState.sessionName)) {
            SESSION_NAME_FOCUS
        } else {
            PlayerListValidator.validate(names).nameErrors.keys.minOrNull()
        }
        if (firstInvalid != null) pendingFocus = firstInvalid else focusManager.clearFocus()
        onConfirm()
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = uiState.sessionName,
                onValueChange = onSessionNameChange,
                label = { Text(SESSION_NAME_LABEL) },
                placeholder = { Text(SESSION_NAME_PLACEHOLDER) },
                singleLine = true,
                isError = uiState.sessionNameTooLong,
                supportingText = if (uiState.sessionNameTooLong) {
                    { Text(sessionNameErrorMessage()) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(sessionNameFocus)
                    .testTag(NewSessionTestTags.SESSION_NAME),
            )

            Text(
                text = "Players",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )

            names.forEachIndexed { index, name ->
                PlayerRow(
                    index = index,
                    name = name,
                    error = uiState.validation.nameErrors[index],
                    isLast = index == names.lastIndex,
                    canRemove = uiState.canRemovePlayer,
                    focusRequester = focusRequesters[index],
                    onNameChange = { onPlayerNameChange(index, it) },
                    onRemove = { onRemovePlayer(index) },
                    onDone = confirm,
                )
            }

            OutlinedButton(
                onClick = {
                    pendingFocus = names.size
                    onAddPlayer()
                },
                enabled = uiState.canAddPlayer,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .testTag(NewSessionTestTags.ADD_PLAYER),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (uiState.canAddPlayer) "Add player"
                    else "Add player (max ${PlayerListValidator.PLAYER_COUNT_RANGE.last})",
                )
            }

            uiState.validation.countError?.let { countError ->
                Text(
                    text = countErrorMessage(countError),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.semantics { error(countErrorMessage(countError)) },
                )
            }
        }

        Surface(tonalElevation = 3.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val errorCount = uiState.errorCount
                // Always composed so the live region exists before its text changes.
                Text(
                    text = if (errorCount > 0) errorSummary(errorCount) else "",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .testTag(NewSessionTestTags.ERROR_SUMMARY),
                )
                Button(
                    onClick = confirm,
                    enabled = uiState.canConfirm,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(NewSessionTestTags.CONFIRM),
                ) {
                    if (uiState.isCreating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Starting…")
                    } else {
                        Text("Start game")
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerRow(
    index: Int,
    name: String,
    error: PlayerNameError?,
    isLast: Boolean,
    canRemove: Boolean,
    focusRequester: FocusRequester,
    onNameChange: (String) -> Unit,
    onRemove: () -> Unit,
    onDone: () -> Unit,
) {
    val label = "Player ${index + 1}"
    val focusManager = LocalFocusManager.current
    Row(verticalAlignment = Alignment.Top) {
        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            label = { Text("$label name") },
            singleLine = true,
            isError = error != null,
            supportingText = error?.let { { Text(nameErrorMessage(it)) } },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = if (isLast) ImeAction.Done else ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                onDone = { onDone() },
            ),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .testTag(NewSessionTestTags.nameField(index)),
        )
        // IconButton is 48dp by default, meeting the minimum touch target.
        IconButton(
            onClick = onRemove,
            enabled = canRemove,
            modifier = Modifier
                .padding(top = 4.dp)
                .testTag(NewSessionTestTags.removeButton(index)),
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = if (name.isBlank()) "Remove $label" else "Remove $label, ${name.trim()}",
            )
        }
    }
}

internal fun nameErrorMessage(error: PlayerNameError): String = when (error) {
    PlayerNameError.EMPTY -> "Enter a name"
    PlayerNameError.TOO_LONG -> "Use ${PlayerListValidator.NAME_MAX} characters or fewer"
    PlayerNameError.DUPLICATE -> "Another player has this name"
}

internal fun countErrorMessage(error: PlayerCountError): String = when (error) {
    PlayerCountError.TOO_FEW -> "Add at least ${PlayerListValidator.PLAYER_COUNT_RANGE.first} player"
    PlayerCountError.TOO_MANY -> "Use at most ${PlayerListValidator.PLAYER_COUNT_RANGE.last} players"
}

/** Sentinel for [PlayerForm]'s pending focus: the session name field rather than a player row. */
private const val SESSION_NAME_FOCUS = -1

internal const val SESSION_NAME_LABEL = "Session name (optional)"
internal const val SESSION_NAME_PLACEHOLDER = "e.g. Friday night rematch"

internal fun sessionNameErrorMessage(): String =
    "Use ${SessionNameRules.NAME_MAX} characters or fewer"

internal fun errorSummary(count: Int): String =
    if (count == 1) "Fix 1 error to start" else "Fix $count errors to start"

@Preview(showBackground = true)
@Composable
private fun NewSessionScreenPreview() {
    FinalRoundTheme {
        NewSessionScreen(
            uiState = NewSessionUiState(
                profile = ProfileLoad.Loaded(
                    GameProfile(
                        id = ProfileId(1),
                        name = "Wingspan",
                        categories = emptyList(),
                        roundMode = RoundMode.SINGLE_TALLY,
                        roundCount = null,
                    ),
                ),
                playerNames = listOf("Ana", "ana", ""),
                validation = PlayerValidationResult(
                    countError = null,
                    nameErrors = mapOf(
                        0 to PlayerNameError.DUPLICATE,
                        1 to PlayerNameError.DUPLICATE,
                        2 to PlayerNameError.EMPTY,
                    ),
                ),
            ),
            onPlayerNameChange = { _, _ -> },
            onAddPlayer = {},
            onRemovePlayer = {},
            onConfirm = {},
            onNavigateUp = {},
        )
    }
}
