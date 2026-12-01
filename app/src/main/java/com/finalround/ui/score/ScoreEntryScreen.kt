package com.finalround.ui.score

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.derivedStateOf
import com.finalround.ui.common.SCROLLBAR_THICKNESS
import com.finalround.ui.common.Scrollbar
import com.finalround.ui.common.metrics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.finalround.domain.CategoryId
import com.finalround.domain.GameSession
import com.finalround.domain.Player
import com.finalround.domain.PlayerId
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoreKey
import com.finalround.domain.ScoringCategory
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import com.finalround.domain.WinRule
import com.finalround.ui.common.UiEvent
import com.finalround.ui.theme.FinalRoundTheme
import kotlinx.coroutines.launch
import java.time.Instant

/** User-facing strings and accessibility labels for score entry. Never includes totals (4.6). */
object ScoreEntryText {
    const val DEFAULT_TITLE = "Scores"
    const val NAVIGATE_BACK = "Navigate back"
    const val LOADING = "Loading scores"
    const val CATEGORY_COLUMN = "Category"
    const val WHO_WON = "Who Won"
    const val EMPTY_DIALOG_TITLE = "Some scores are empty"
    const val CONTINUE = "Continue"
    const val BACK_TO_SCORES = "Back to scores"
    const val RETRY = "Retry"

    /** Heading above each round's rows, "Round k of N" (4.3). */
    fun roundHeading(round: Int, roundCount: Int): String = "Round $round of $roundCount"

    /** Label of the subtotal row after a round: the running total through that round. */
    fun subtotalRow(round: Int): String = "Round $round subtotal"

    /** Screen-reader label of one subtotal cell. */
    fun subtotalCell(playerName: String, round: Int, subtotal: Int): String =
        "$playerName, round $round subtotal $subtotal"

    /** "N scores are empty. Empty scores count as 0." (8.3). */
    fun emptyEntries(count: Int): String =
        if (count == 1) {
            "1 score is empty. Empty scores count as 0."
        } else {
            "$count scores are empty. Empty scores count as 0."
        }
}

/** Test tags for Compose UI tests (task 11.8). */
object ScoreEntryTestTags {
    const val GRID = "scoreEntry_grid"
    const val VERTICAL_SCROLLBAR = "scoreEntry_verticalScrollbar"
    const val HORIZONTAL_SCROLLBAR = "scoreEntry_horizontalScrollbar"
    const val LOADING = "scoreEntry_loading"
    const val WHO_WON = "scoreEntry_whoWon"
    const val EMPTY_DIALOG = "scoreEntry_emptyDialog"
    const val EMPTY_DIALOG_CONTINUE = "scoreEntry_emptyDialogContinue"
    const val EMPTY_DIALOG_BACK = "scoreEntry_emptyDialogBack"
    fun roundHeading(round: Int) = "scoreEntry_roundHeading_$round"
    fun subtotalRow(round: Int) = "scoreEntry_subtotal_$round"
    fun subtotalCell(playerId: PlayerId, round: Int) = "scoreEntry_subtotal_${playerId.value}_$round"
    fun categoryRow(categoryId: CategoryId, round: Int) = "scoreEntry_row_${categoryId.value}_$round"
    fun cell(key: ScoreKey) =
        "scoreEntry_cell_${key.playerId.value}_${key.categoryId.value}_${key.round}"
}

/** Width of the sticky player-name column. */
private val NAME_COLUMN_WIDTH = 120.dp

/** Width of one player column: the score field plus the Stepper, with 4dp padding each side. */
private val CELL_COLUMN_WIDTH = SCORE_FIELD_WIDTH + SCORE_STEPPER_WIDTH + 8.dp

// ---------------------------------------------------------------------------------------------
// Route: binds the ViewModel to the stateless screen
// ---------------------------------------------------------------------------------------------

/**
 * Collects [ScoreEntryViewModel] state and one-shot events and renders [ScoreEntryScreen].
 *
 * - [UiEvent.Navigate] (FinalScore after Who Won, SessionList if the session is missing) is
 *   forwarded to [onNavigate]; the NavHost (task 12.1) performs it.
 * - [UiEvent.SaveFailed] shows "Your latest change was not saved." with Retry (6.6), and
 *   [UiEvent.ShowMessage] shows a plain snackbar. Pass an app-level [snackbarHostState] so
 *   messages survive the navigation that follows them.
 * - The top-bar back arrow and system back both call [ScoreEntryViewModel.onBack] (clears the
 *   last-open marker, Req 6.3) and then [onBack], which pops the screen.
 */
@Composable
fun ScoreEntryRoute(
    onNavigate: (UiEvent.Navigate) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    viewModel: ScoreEntryViewModel = viewModel(factory = ScoreEntryViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnNavigate by rememberUpdatedState(onNavigate)
    val currentOnBack by rememberUpdatedState(onBack)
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
                        actionLabel = ScoreEntryText.RETRY,
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) event.retry()
                }
            }
        }
    }

    val handleBack: () -> Unit = {
        viewModel.onBack()
        currentOnBack()
    }
    BackHandler(onBack = handleBack)

    ScoreEntryScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onValueCommitted = viewModel::onValueCommitted,
        onWhoWon = viewModel::onWhoWon,
        onContinueWhoWon = viewModel::onContinueWhoWon,
        onDismissEmptyDialog = viewModel::onDismissEmptyDialog,
        onBack = handleBack,
        modifier = modifier,
    )
}

// ---------------------------------------------------------------------------------------------
// Stateless screen
// ---------------------------------------------------------------------------------------------

/**
 * Score_Entry_Screen (Req 4.1–4.6, 6.6, 8.1, 8.3).
 *
 * Renders every Round of [ScoreEntryUiState.rounds] on one scrolling grid of Scoring_Category
 * rows × Player columns. The category-name column stays put while the player columns scroll
 * horizontally together; rows scroll vertically. Round-based sessions label each Round
 * "Round k of N" and follow every Round except the last with a per-Round subtotal row. The
 * final Player_Totals are never shown here (4.6).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScoreEntryScreen(
    uiState: ScoreEntryUiState,
    snackbarHostState: SnackbarHostState,
    onValueCommitted: (ScoreKey, Int?) -> Unit,
    onWhoWon: () -> Unit,
    onContinueWhoWon: () -> Unit,
    onDismissEmptyDialog: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val session = uiState.session
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = session?.title ?: ScoreEntryText.DEFAULT_TITLE,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = ScoreEntryText.NAVIGATE_BACK,
                        )
                    }
                },
            )
        },
        bottomBar = {
            if (session != null) {
                Surface(tonalElevation = 3.dp) {
                    Button(
                        onClick = onWhoWon,
                        enabled = !uiState.isFinishing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(16.dp)
                            .testTag(ScoreEntryTestTags.WHO_WON),
                    ) {
                        Text(ScoreEntryText.WHO_WON)
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (uiState.load) {
                SessionLoad.Loading -> CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .testTag(ScoreEntryTestTags.LOADING)
                        .semantics { contentDescription = ScoreEntryText.LOADING },
                )
                // The ViewModel shows a message and navigates away; nothing to render meanwhile.
                SessionLoad.Missing -> Unit
                is SessionLoad.Loaded -> ScoreGridTable(
                    session = uiState.load.session,
                    rounds = uiState.rounds,
                    onValueCommitted = onValueCommitted,
                )
            }
        }
    }

    uiState.emptyEntryDialog?.let { dialog ->
        EmptyEntryDialog(
            emptyEntryCount = dialog.emptyEntryCount,
            onContinue = onContinueWhoWon,
            onDismiss = onDismissEmptyDialog,
        )
    }
}

/** One displayed grid row: a Scoring_Category in one Round, with one cell per Player in player order. */
private data class CategoryRowUi(
    val round: Int,
    val category: ScoringCategory,
    val cells: List<Pair<Player, ScoreCellUi>>,
)

/**
 * Transposes the player-major [rows] of one Round into category rows (categories down, players
 * across). Categories keep session order (4.5); players keep session order.
 */
private fun categoryRows(
    round: Int,
    categories: List<ScoringCategory>,
    rows: List<ScoreRowUi>,
): List<CategoryRowUi> =
    categories.mapIndexed { index, category ->
        CategoryRowUi(
            round = round,
            category = category,
            cells = rows.map { row -> row.player to row.cells[index] },
        )
    }

/**
 * The grid: every Round stacked vertically under one sticky player header. Each row is a sticky
 * category name plus a horizontally scrollable strip of player cells; all strips (header,
 * category rows, subtotal rows) share one [ScrollState], so the player columns stay aligned.
 */
@Composable
private fun ScoreGridTable(
    session: GameSession,
    rounds: List<RoundUi>,
    onValueCommitted: (ScoreKey, Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val horizontalScroll = rememberScrollState()
    val roundBased = session.roundMode == RoundMode.ROUND_BASED
    val roundCount = rounds.size
    val players = session.players
    val categoryRowsByRound = remember(session.categories, rounds) {
        rounds.map { categoryRows(it.round, session.categories, it.rows) }
    }
    val listState = rememberLazyListState()
    val verticalMetrics by remember(listState) { derivedStateOf { listState.metrics() } }
    val horizontalMetrics by remember(horizontalScroll) { derivedStateOf { horizontalScroll.metrics() } }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.weight(1f)) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag(ScoreEntryTestTags.GRID),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                stickyHeader(key = "header") {
                    PlayerHeader(players, horizontalScroll)
                }
                rounds.forEachIndexed { index, round ->
                    if (roundBased) {
                        item(key = "heading_${round.round}") {
                            RoundHeading(round.round, roundCount)
                        }
                    }
                    // Keyed by category and round so each cell keeps its own state.
                    items(categoryRowsByRound[index], key = { "${it.category.id.value}_${it.round}" }) { row ->
                        CategoryRow(
                            row = row,
                            // Round is only part of the a11y label for round-based sessions (4.4).
                            labelRound = if (roundBased) row.round else null,
                            horizontalScroll = horizontalScroll,
                            onValueCommitted = onValueCommitted,
                        )
                        HorizontalDivider()
                    }
                    round.subtotals?.let { subtotals ->
                        item(key = "subtotal_${round.round}") {
                            SubtotalRow(round.round, players, subtotals, horizontalScroll)
                        }
                    }
                }
            }
            // Beside the grid rather than over it, so it never covers the last column's Stepper.
            Scrollbar(
                metrics = verticalMetrics,
                orientation = Orientation.Vertical,
                onScrollBy = { listState.dispatchRawDelta(it) },
                modifier = Modifier
                    .fillMaxHeight()
                    .width(SCROLLBAR_THICKNESS)
                    .testTag(ScoreEntryTestTags.VERTICAL_SCROLLBAR),
            )
        }
        // Spans only the scrolling player columns: starts after the sticky category column and
        // stops before the vertical scrollbar.
        Scrollbar(
            metrics = horizontalMetrics,
            orientation = Orientation.Horizontal,
            onScrollBy = { horizontalScroll.dispatchRawDelta(it) },
            modifier = Modifier
                .padding(start = NAME_COLUMN_WIDTH, end = SCROLLBAR_THICKNESS)
                .fillMaxWidth()
                .height(SCROLLBAR_THICKNESS)
                .testTag(ScoreEntryTestTags.HORIZONTAL_SCROLLBAR),
        )
    }
}

@Composable
private fun PlayerHeader(players: List<Player>, horizontalScroll: ScrollState) {
    Surface(tonalElevation = 2.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeaderText(ScoreEntryText.CATEGORY_COLUMN, Modifier.width(NAME_COLUMN_WIDTH))
            Row(Modifier.horizontalScroll(horizontalScroll)) {
                players.forEach { player ->
                    HeaderText(player.name, Modifier.width(CELL_COLUMN_WIDTH))
                }
            }
        }
    }
}

/** "Round k of N" above each Round's rows (4.3). */
@Composable
private fun RoundHeading(round: Int, roundCount: Int) {
    Text(
        text = ScoreEntryText.roundHeading(round, roundCount),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 4.dp)
            .semantics { heading() }
            .testTag(ScoreEntryTestTags.roundHeading(round)),
    )
}

/**
 * Each Player's running total through one Round, aligned under their column. Shown after every Round except
 * the last, so the final totals stay hidden until Who Won (4.6).
 */
@Composable
private fun SubtotalRow(
    round: Int,
    players: List<Player>,
    subtotals: List<Int>,
    horizontalScroll: ScrollState,
) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag(ScoreEntryTestTags.subtotalRow(round)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = ScoreEntryText.subtotalRow(round),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .width(NAME_COLUMN_WIDTH)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    // Each cell announces its own label, so this is decorative for screen readers.
                    .clearAndSetSemantics { },
            )
            Row(Modifier.horizontalScroll(horizontalScroll)) {
                players.forEachIndexed { index, player ->
                    val subtotal = subtotals[index]
                    Text(
                        text = subtotal.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            // Centered under the score field, not the Stepper.
                            .width(CELL_COLUMN_WIDTH)
                            .padding(start = 4.dp, end = SCORE_STEPPER_WIDTH + 4.dp)
                            .clearAndSetSemantics {
                                contentDescription = ScoreEntryText.subtotalCell(player.name, round, subtotal)
                            }
                            .testTag(ScoreEntryTestTags.subtotalCell(player.id, round)),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderText(text: String, modifier: Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun CategoryRow(
    row: CategoryRowUi,
    labelRound: Int?,
    horizontalScroll: ScrollState,
    onValueCommitted: (ScoreKey, Int?) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ScoreEntryTestTags.categoryRow(row.category.id, row.round)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(modifier = Modifier.width(NAME_COLUMN_WIDTH)) {
            Text(
                text = row.category.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            )
        }
        Row(
            modifier = Modifier.horizontalScroll(horizontalScroll),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            row.cells.forEach { (player, cell) ->
                // ScoreCell keeps local state with plain remember; key it by its entry.
                key(cell.key) {
                    ScoreCell(
                        playerName = player.name,
                        categoryName = cell.categoryName,
                        storedValue = cell.value,
                        onValueCommitted = { value -> onValueCommitted(cell.key, value) },
                        round = labelRound,
                        modifier = Modifier
                            .width(CELL_COLUMN_WIDTH)
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag(ScoreEntryTestTags.cell(cell.key)),
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyEntryDialog(
    emptyEntryCount: Int,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(ScoreEntryTestTags.EMPTY_DIALOG),
        title = { Text(ScoreEntryText.EMPTY_DIALOG_TITLE) },
        text = { Text(ScoreEntryText.emptyEntries(emptyEntryCount)) },
        confirmButton = {
            TextButton(
                onClick = onContinue,
                modifier = Modifier.testTag(ScoreEntryTestTags.EMPTY_DIALOG_CONTINUE),
            ) { Text(ScoreEntryText.CONTINUE) }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag(ScoreEntryTestTags.EMPTY_DIALOG_BACK),
            ) { Text(ScoreEntryText.BACK_TO_SCORES) }
        },
    )
}

// ---------------------------------------------------------------------------------------------
// Preview
// ---------------------------------------------------------------------------------------------

private fun previewSession(): GameSession {
    val categories = listOf(
        ScoringCategory(CategoryId(1), "Birds"),
        ScoringCategory(CategoryId(2), "Bonus cards"),
        ScoringCategory(CategoryId(3), "Eggs"),
    )
    val players = listOf(Player(PlayerId(1), "Ada"), Player(PlayerId(2), "Grace"))
    val roundCount = 3
    val scores = buildMap<ScoreKey, Int?> {
        for (p in players) for (c in categories) for (r in 1..roundCount) {
            put(ScoreKey(p.id, c.id, r), if (r == 1 && c.id.value == 1L) 12 else null)
        }
    }
    return GameSession(
        id = SessionId(1),
        sourceProfileId = null,
        gameName = "Wingspan",
        categories = categories,
        roundMode = RoundMode.ROUND_BASED,
        roundCount = roundCount,
        winRule = WinRule.HIGHEST_WINS,
        players = players,
        scores = scores,
        status = SessionStatus.IN_PROGRESS,
        createdAt = Instant.EPOCH,
    )
}

@Preview(showBackground = true, widthDp = 400, heightDp = 640)
@Composable
private fun ScoreEntryScreenPreview() {
    val session = previewSession()
    FinalRoundTheme(dynamicColor = false) {
        ScoreEntryScreen(
            uiState = ScoreEntryUiState(
                load = SessionLoad.Loaded(session),
                rounds = ScoreEntryViewModel.roundsFor(session),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onValueCommitted = { _, _ -> },
            onWhoWon = {},
            onContinueWhoWon = {},
            onDismissEmptyDialog = {},
            onBack = {},
        )
    }
}
