package com.finalround.ui.finalscore

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.finalround.domain.GameSession
import com.finalround.domain.SessionResult
import com.finalround.ui.common.UiEvent
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------------------------
// Display model (pure, JVM-testable)
// ---------------------------------------------------------------------------------------------

/** Text badge shown next to winners. Text, not color alone (8.7, 8.8). */
enum class WinnerBadge(val label: String) {
    WINNER("Winner"),
    TIED_WINNER("Tied winner"),
}

/** One category subtotal, in session category order (8.6). */
data class SubtotalLine(val categoryName: String, val subtotal: Int)

/** One ranked row on the Final_Score_Screen. */
data class FinalScoreRow(
    /** Competition rank ("1, 1, 3"): 1 + number of players with a strictly better total. */
    val rank: Int,
    val playerName: String,
    val total: Int,
    val subtotals: List<SubtotalLine>,
    /** Null for non-winners. */
    val badge: WinnerBadge?,
) {
    /** Single screen-reader sentence for the row, e.g. "Rank 1, Ada, Winner, 21 points". */
    val accessibilityLabel: String
        get() = buildString {
            append("Rank ").append(rank).append(", ").append(playerName)
            if (badge != null) append(", ").append(badge.label)
            append(", ").append(total).append(pointsSuffix(total))
            subtotals.forEach { append(", ").append(it.categoryName).append(' ').append(it.subtotal) }
        }
}

private fun pointsSuffix(total: Int): String = if (total == 1 || total == -1) " point" else " points"

/**
 * Maps a computed [SessionResult] to display rows. Keeps [SessionResult.ranked] order (8.5),
 * lists every session category in session order (8.6), and badges every winner, using
 * "Tied winner" when more than one player shares the best total (8.7, 8.8).
 */
fun finalScoreRows(session: GameSession, result: SessionResult): List<FinalScoreRow> {
    val comparator = session.winRule.totalComparator
    val tied = result.winners.size > 1
    return result.ranked.map { playerResult ->
        val better = result.ranked.count { comparator.compare(it.total, playerResult.total) < 0 }
        FinalScoreRow(
            rank = better + 1,
            playerName = playerResult.player.name,
            total = playerResult.total,
            subtotals = session.categories.map { category ->
                SubtotalLine(category.name, playerResult.categorySubtotals[category.id] ?: 0)
            },
            badge = when {
                !playerResult.isWinner -> null
                tied -> WinnerBadge.TIED_WINNER
                else -> WinnerBadge.WINNER
            },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Route: binds the ViewModel to the stateless screen
// ---------------------------------------------------------------------------------------------

/**
 * Collects [FinalScoreViewModel] state and one-shot events and renders [FinalScoreScreen].
 *
 * - [UiEvent.Navigate] is forwarded to [onNavigate] (Edit scores → ScoreEntry, or SessionList
 *   when the session no longer exists).
 * - [UiEvent.ShowMessage] ("This game no longer exists") and [UiEvent.SaveFailed] are shown in
 *   [snackbarHostState]. Pass an app-level host so the message survives the navigation that
 *   follows it. Snackbars are launched separately so they never delay navigation.
 */
@Composable
fun FinalScoreRoute(
    onNavigate: (UiEvent.Navigate) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    viewModel: FinalScoreViewModel = viewModel(factory = FinalScoreViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnNavigate by rememberUpdatedState(onNavigate)
    val scope = rememberCoroutineScope()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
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

    FinalScoreScreen(
        uiState = uiState,
        onEditScores = viewModel::onEditScores,
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

// ---------------------------------------------------------------------------------------------
// Stateless screen
// ---------------------------------------------------------------------------------------------

/**
 * Final_Score_Screen (Req 8.5–8.9): ranked players with totals, per-category subtotals,
 * Winner / Tied winner text badges, and an "Edit scores" action.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinalScoreScreen(
    uiState: FinalScoreUiState,
    onEditScores: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val title = (uiState as? FinalScoreUiState.Loaded)?.session?.title ?: "Final scores"
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = {
            if (uiState is FinalScoreUiState.Loaded) {
                Surface(tonalElevation = 3.dp) {
                    Button(
                        onClick = onEditScores,
                        enabled = !uiState.isEditing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(16.dp),
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Edit scores")
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        when (uiState) {
            FinalScoreUiState.Loading -> CenteredBox(innerPadding) {
                CircularProgressIndicator(
                    modifier = Modifier.semantics { contentDescription = "Loading scores" },
                )
            }
            FinalScoreUiState.Missing -> CenteredBox(innerPadding) {
                Text(FinalScoreViewModel.SESSION_MISSING_MESSAGE)
            }
            is FinalScoreUiState.Loaded -> {
                val rows = remember(uiState.session, uiState.result) {
                    finalScoreRows(uiState.session, uiState.result)
                }
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = innerPadding.calculateTopPadding() + 8.dp,
                        bottom = innerPadding.calculateBottomPadding() + 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item {
                        Text(
                            text = "Final scores",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                    items(rows, key = { "${it.rank}:${it.playerName}" }) { row ->
                        PlayerResultCard(row)
                    }
                }
            }
        }
    }
}

@Composable
private fun CenteredBox(innerPadding: PaddingValues, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun PlayerResultCard(row: FinalScoreRow) {
    val isWinner = row.badge != null
    Card(
        colors = if (isWinner) {
            // Emphasis color for the winner.
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        } else {
            CardDefaults.cardColors()
        },
        // Border gives a non-color cue in addition to the text badge.
        border = if (isWinner) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            // One coherent announcement per player instead of many fragments.
            .clearAndSetSemantics { contentDescription = row.accessibilityLabel },
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "#${row.rank}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.width(40.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = row.playerName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    row.badge?.let { WinnerBadgeChip(it) }
                }
                Text(
                    text = row.total.toString(),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (row.subtotals.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                row.subtotals.forEach { line ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 40.dp, top = 2.dp, bottom = 2.dp),
                    ) {
                        Text(
                            text = line.categoryName,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = line.subtotal.toString(),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WinnerBadgeChip(badge: WinnerBadge) {
    Surface(
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.padding(top = 4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
            Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(badge.label, style = MaterialTheme.typography.labelMedium)
        }
    }
}
