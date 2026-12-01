package com.finalround.ui.session

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.derivedStateOf
import com.finalround.ui.common.SCROLLBAR_THICKNESS
import com.finalround.ui.common.Scrollbar
import com.finalround.ui.common.metrics
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.stateDescription
import com.finalround.domain.SessionGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import com.finalround.domain.SessionSummary
import com.finalround.ui.common.UiEvent
import com.finalround.ui.theme.FinalRoundTheme
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** User-facing strings and accessibility labels for the session list. */
object SessionListText {
    const val TITLE = "Games"
    const val PROFILES = "Game profiles"
    const val NEW_GAME = "New game"
    const val EMPTY = "No games yet. Tap New game to pick a game profile and start scoring."
    const val LOADING = "Loading games"
    const val NO_PLAYERS = "No players"
    const val IN_PROGRESS = "In progress"
    const val FINISHED = "Finished"
    const val DELETE_TITLE = "Delete game?"
    const val DELETE_CONFIRM = "Delete"
    const val DELETE_CANCEL = "Cancel"
    const val RETRY = "Retry"
    const val EXPANDED = "Expanded"
    const val COLLAPSED = "Collapsed"
    const val EXPAND = "Show games"
    const val COLLAPSE = "Hide games"

    /** Group header subtitle, e.g. "3 games · 1 in progress". */
    fun groupCounts(total: Int, inProgress: Int): String {
        val games = if (total == 1) "1 game" else "$total games"
        return if (inProgress > 0) "$games · $inProgress in progress" else games
    }

    /** Text label for the status chip. Status is always conveyed by text, never color alone (7.1). */
    fun status(status: SessionStatus): String = when (status) {
        SessionStatus.IN_PROGRESS -> IN_PROGRESS
        SessionStatus.FINISHED -> FINISHED
    }

    /** Accessibility action label for tapping a row, matching where it routes (7.2, 7.3). */
    fun openAction(status: SessionStatus): String = when (status) {
        SessionStatus.IN_PROGRESS -> "Continue scoring"
        SessionStatus.FINISHED -> "View final scores"
    }

    fun players(names: List<String>): String =
        if (names.isEmpty()) NO_PLAYERS else names.joinToString(", ")

    fun delete(gameName: String): String = "Delete $gameName game"

    fun deleteBody(gameName: String, date: String): String =
        "The $gameName game from $date and all its scores will be deleted. This can't be undone."

    /**
     * Creation date in the device [locale]'s medium date style (e.g. "Mar 3, 2026" in en-US,
     * "03.03.2026" in de-DE), in [zone].
     */
    fun date(createdAt: Instant, locale: Locale, zone: ZoneId = ZoneId.systemDefault()): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            .withLocale(locale)
            .withZone(zone)
            .format(createdAt)
}

/** Test tags for Compose UI tests (task 11.8). */
object SessionListTestTags {
    const val LIST = "sessionList_list"
    const val SCROLLBAR = "sessionList_scrollbar"
    const val EMPTY = "sessionList_empty"
    const val NEW_GAME = "sessionList_newGame"
    const val PROFILES = "sessionList_profiles"
    const val DELETE_DIALOG = "sessionList_deleteDialog"
    const val DELETE_CONFIRM = "sessionList_deleteConfirm"
    const val DELETE_CANCEL = "sessionList_deleteCancel"
    fun row(id: SessionId) = "sessionList_row_${id.value}"
    fun status(id: SessionId) = "sessionList_status_${id.value}"
    fun deleteButton(id: SessionId) = "sessionList_delete_${id.value}"
    fun group(key: String) = "sessionList_group_$key"
}

/**
 * Stateful entry point: collects [viewModel] state and one-shot events, then renders the
 * stateless [SessionListScreen].
 *
 * - [UiEvent.Navigate] (ScoreEntry for in-progress, FinalScore for finished, Req 7.2, 7.3) is
 *   forwarded to [onNavigate]; the NavHost (task 12.1) performs it.
 * - [UiEvent.ShowMessage] (delete failed) and [UiEvent.SaveFailed] go to [snackbarHostState].
 *   Snackbars are launched separately so they never delay navigation.
 */
@Composable
fun SessionListRoute(
    onNavigate: (UiEvent.Navigate) -> Unit,
    onOpenProfiles: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    viewModel: SessionListViewModel = viewModel(factory = SessionListViewModel.Factory),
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
                        actionLabel = SessionListText.RETRY,
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) event.retry()
                }
            }
        }
    }

    SessionListScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onSessionSelected = viewModel::onSessionSelected,
        onOpenProfiles = onOpenProfiles,
        onDeleteRequested = viewModel::onDeleteRequested,
        onDeleteConfirmed = viewModel::onDeleteConfirmed,
        onDeleteCancelled = viewModel::onDeleteCancelled,
        modifier = modifier,
        onGroupToggled = viewModel::onGroupToggled,
    )
}

/**
 * Stateless session list (Req 7.1): sessions in the order given by [uiState] (already newest
 * first), each showing game name, player names, creation date in the device locale, and an
 * In progress / Finished text chip. Tapping a row calls [onSessionSelected] (Req 7.2, 7.3).
 * The delete button opens a confirmation dialog while [SessionListUiState.pendingDelete] is
 * set (Req 7.4); confirming calls [onDeleteConfirmed] (Req 7.5). The top-bar action and the
 * "New game" button both open the profile list via [onOpenProfiles].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionListScreen(
    uiState: SessionListUiState,
    snackbarHostState: SnackbarHostState,
    onSessionSelected: (SessionSummary) -> Unit,
    onOpenProfiles: () -> Unit,
    onDeleteRequested: (SessionSummary) -> Unit,
    onDeleteConfirmed: () -> Unit,
    onDeleteCancelled: () -> Unit,
    modifier: Modifier = Modifier,
    onGroupToggled: (groupKey: String) -> Unit = {},
) {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val zone = remember { ZoneId.systemDefault() }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(SessionListText.TITLE, modifier = Modifier.semantics { heading() })
                },
                actions = {
                    // Material 3 IconButton enforces a 48dp minimum touch target.
                    IconButton(
                        onClick = onOpenProfiles,
                        modifier = Modifier.testTag(SessionListTestTags.PROFILES),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.List,
                            contentDescription = SessionListText.PROFILES,
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onOpenProfiles,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(SessionListText.NEW_GAME) },
                modifier = Modifier.testTag(SessionListTestTags.NEW_GAME),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when {
                uiState.isLoading -> CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .semantics { contentDescription = SessionListText.LOADING },
                )

                uiState.sessions.isEmpty() -> Text(
                    text = SessionListText.EMPTY,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                        .testTag(SessionListTestTags.EMPTY),
                )

                else -> SessionGroupList(
                    uiState = uiState,
                    locale = locale,
                    zone = zone,
                    onSessionSelected = onSessionSelected,
                    onDeleteRequested = onDeleteRequested,
                    onGroupToggled = onGroupToggled,
                )
            }
        }
    }

    uiState.pendingDelete?.let { session ->
        DeleteSessionDialog(
            gameName = session.title,
            dateText = SessionListText.date(session.createdAt, locale, zone),
            onConfirm = onDeleteConfirmed,
            onDismiss = onDeleteCancelled,
        )
    }
}

@Composable
private fun SessionRow(
    session: SessionSummary,
    dateText: String,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The tappable area merges its texts into one announcement; the delete button stays
        // a separate focus target.
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 72.dp)
                .clickable(
                    onClickLabel = SessionListText.openAction(session.status),
                    role = Role.Button,
                    onClick = onClick,
                )
                .testTag(SessionListTestTags.row(session.id))
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // The group header names the game, so rows only add the session's own name.
            Text(
                text = session.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = SessionListText.players(session.playerNames),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StatusChip(
                    status = session.status,
                    modifier = Modifier.testTag(SessionListTestTags.status(session.id)),
                )
            }
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier.testTag(SessionListTestTags.deleteButton(session.id)),
        ) {
            Icon(Icons.Filled.Delete, contentDescription = SessionListText.delete(session.title))
        }
    }
}

/** The grouped session list with a draggable vertical scrollbar beside it. */
@Composable
private fun SessionGroupList(
    uiState: SessionListUiState,
    locale: Locale,
    zone: ZoneId,
    onSessionSelected: (SessionSummary) -> Unit,
    onDeleteRequested: (SessionSummary) -> Unit,
    onGroupToggled: (String) -> Unit,
) {
    val listState = rememberLazyListState()
    val metrics by remember(listState) { derivedStateOf { listState.metrics() } }

    Row(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .testTag(SessionListTestTags.LIST),
            // Leave room so the FAB never covers the last row's delete button.
            contentPadding = PaddingValues(bottom = 88.dp),
        ) {
            uiState.groups.forEach { group ->
                val expanded = uiState.isExpanded(group)
                // Sticky so the game name stays visible while scrolling its sessions.
                stickyHeader(key = group.key) {
                    GroupHeader(
                        group = group,
                        expanded = expanded,
                        onToggle = { onGroupToggled(group.key) },
                    )
                }
                if (expanded) {
                    items(group.sessions, key = { it.id.value }) { session ->
                        SessionRow(
                            session = session,
                            dateText = SessionListText.date(session.createdAt, locale, zone),
                            onClick = { onSessionSelected(session) },
                            onDelete = { onDeleteRequested(session) },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
        // Beside the list rather than over it, so it never covers the delete buttons. It draws
        // nothing until the list is longer than the screen.
        Scrollbar(
            metrics = metrics,
            orientation = Orientation.Vertical,
            onScrollBy = { listState.dispatchRawDelta(it) },
            modifier = Modifier
                .fillMaxHeight()
                .width(SCROLLBAR_THICKNESS)
                .testTag(SessionListTestTags.SCROLLBAR),
        )
    }
}

/**
 * A profile group's header: game name, session counts, and an expand/collapse chevron. The
 * whole header is one button; screen readers hear its name, counts, and expanded state.
 */
@Composable
private fun GroupHeader(
    group: SessionGroup,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    val stateText = if (expanded) SessionListText.EXPANDED else SessionListText.COLLAPSED
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(
                    onClickLabel = if (expanded) SessionListText.COLLAPSE else SessionListText.EXPAND,
                    role = Role.Button,
                    onClick = onToggle,
                )
                .semantics(mergeDescendants = true) {
                    heading()
                    stateDescription = stateText
                }
                .testTag(SessionListTestTags.group(group.key))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = group.gameName,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = SessionListText.groupCounts(group.sessions.size, group.inProgressCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = null, // The header's state description says it.
                modifier = Modifier.rotate(rotation),
            )
        }
    }
}

/** Status chip: icon plus text label, so status never relies on color alone. */
@Composable
private fun StatusChip(status: SessionStatus, modifier: Modifier = Modifier) {
    val inProgress = status == SessionStatus.IN_PROGRESS
    Surface(
        color = if (inProgress) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.tertiaryContainer
        },
        contentColor = if (inProgress) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onTertiaryContainer
        },
        shape = MaterialTheme.shapes.small,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
            Icon(
                imageVector = if (inProgress) Icons.Filled.PlayArrow else Icons.Filled.Check,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(SessionListText.status(status), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun DeleteSessionDialog(
    gameName: String,
    dateText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(SessionListTestTags.DELETE_DIALOG),
        title = { Text(SessionListText.DELETE_TITLE) },
        text = { Text(SessionListText.deleteBody(gameName, dateText)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag(SessionListTestTags.DELETE_CONFIRM),
            ) {
                Text(SessionListText.DELETE_CONFIRM, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag(SessionListTestTags.DELETE_CANCEL),
            ) { Text(SessionListText.DELETE_CANCEL) }
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun SessionListScreenPreview() {
    FinalRoundTheme(dynamicColor = false) {
        SessionListScreen(
            uiState = SessionListUiState(
                sessions = listOf(
                    SessionSummary(
                        id = SessionId(2),
                        gameName = "Wingspan",
                        playerNames = listOf("Ada", "Grace", "Linus"),
                        createdAt = Instant.parse("2026-03-04T19:30:00Z"),
                        status = SessionStatus.IN_PROGRESS,
                        sessionName = "Friday night rematch",
                    ),
                    SessionSummary(
                        id = SessionId(1),
                        gameName = "Azul",
                        playerNames = listOf("Ada", "Grace"),
                        createdAt = Instant.parse("2026-03-01T18:00:00Z"),
                        status = SessionStatus.FINISHED,
                    ),
                ),
                isLoading = false,
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onSessionSelected = {},
            onOpenProfiles = {},
            onDeleteRequested = {},
            onDeleteConfirmed = {},
            onDeleteCancelled = {},
        )
    }
}
