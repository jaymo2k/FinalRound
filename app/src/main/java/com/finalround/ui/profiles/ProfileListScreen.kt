package com.finalround.ui.profiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.finalround.domain.ProfileId
import com.finalround.domain.ProfileSummary
import com.finalround.ui.common.UiEvent
import com.finalround.ui.theme.FinalRoundTheme

/** User-facing strings and accessibility labels for the profile list. */
object ProfileListText {
    const val TITLE = "Game profiles"
    const val CREATE = "New profile"
    const val NAVIGATE_BACK = "Navigate back"
    const val EMPTY = "No game profiles yet. Create one to start tracking scores."
    const val DELETE_TITLE = "Delete game profile?"
    const val DELETE_CONFIRM = "Delete"
    const val DELETE_CANCEL = "Cancel"
    const val RETRY = "Retry"

    fun deleteBody(name: String): String =
        "\"$name\" will be deleted. Game sessions already played with it are kept."

    fun startSession(name: String): String = "Start a game of $name"
    fun edit(name: String): String = "Edit $name"
    fun delete(name: String): String = "Delete $name"
}

/**
 * Stateful entry point: collects [viewModel] state and one-shot events, then renders the
 * stateless [ProfileListScreen]. Navigation targets are supplied by the caller (task 12.1).
 */
@Composable
fun ProfileListRoute(
    viewModel: ProfileListViewModel,
    onCreateProfile: () -> Unit,
    onEditProfile: (ProfileId) -> Unit,
    onStartSession: (ProfileId) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateBack: (() -> Unit)? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is UiEvent.SaveFailed -> {
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = ProfileListText.RETRY,
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) event.retry()
                }
                // This ViewModel does not navigate; navigation is driven by the callbacks.
                is UiEvent.Navigate -> Unit
            }
        }
    }

    ProfileListScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onCreateProfile = onCreateProfile,
        onEditProfile = onEditProfile,
        onStartSession = onStartSession,
        onDeleteRequested = viewModel::onDeleteRequested,
        onDeleteConfirmed = viewModel::onDeleteConfirmed,
        onDeleteCancelled = viewModel::onDeleteCancelled,
        onNavigateBack = onNavigateBack,
        modifier = modifier,
    )
}

/**
 * Stateless profile list (Req 2.1): profiles in the order given by [uiState] (already sorted
 * by the ViewModel), each with start-session, edit, and delete actions. Delete opens a
 * confirmation dialog while [ProfileListUiState.pendingDelete] is set (Req 2.5); confirming
 * calls [onDeleteConfirmed] (Req 2.6). Errors are shown through [snackbarHostState].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileListScreen(
    uiState: ProfileListUiState,
    snackbarHostState: SnackbarHostState,
    onCreateProfile: () -> Unit,
    onEditProfile: (ProfileId) -> Unit,
    onStartSession: (ProfileId) -> Unit,
    onDeleteRequested: (ProfileSummary) -> Unit,
    onDeleteConfirmed: () -> Unit,
    onDeleteCancelled: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateBack: (() -> Unit)? = null,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(ProfileListText.TITLE, modifier = Modifier.semantics { heading() })
                },
                navigationIcon = {
                    if (onNavigateBack != null) {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = ProfileListText.NAVIGATE_BACK,
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreateProfile,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(ProfileListText.CREATE) },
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
                uiState.isLoading -> CircularProgressIndicator(Modifier.align(Alignment.Center))

                uiState.profiles.isEmpty() -> Text(
                    text = ProfileListText.EMPTY,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    // Leave room so the FAB never covers the last row's actions.
                    contentPadding = PaddingValues(bottom = 88.dp),
                ) {
                    items(uiState.profiles, key = { it.id.value }) { profile ->
                        ProfileRow(
                            profile = profile,
                            onStartSession = { onStartSession(profile.id) },
                            onEdit = { onEditProfile(profile.id) },
                            onDelete = { onDeleteRequested(profile) },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    uiState.pendingDelete?.let { profile ->
        DeleteProfileDialog(
            profileName = profile.name,
            onConfirm = onDeleteConfirmed,
            onDismiss = onDeleteCancelled,
        )
    }
}

@Composable
private fun ProfileRow(
    profile: ProfileSummary,
    onStartSession: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = profile.name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        // Material 3 IconButton enforces a 48dp minimum touch target.
        IconButton(onClick = onStartSession) {
            Icon(Icons.Filled.PlayArrow, contentDescription = ProfileListText.startSession(profile.name))
        }
        IconButton(onClick = onEdit) {
            Icon(Icons.Filled.Edit, contentDescription = ProfileListText.edit(profile.name))
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Delete, contentDescription = ProfileListText.delete(profile.name))
        }
    }
}

@Composable
private fun DeleteProfileDialog(
    profileName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(ProfileListText.DELETE_TITLE) },
        text = { Text(ProfileListText.deleteBody(profileName)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(ProfileListText.DELETE_CONFIRM, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(ProfileListText.DELETE_CANCEL) }
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun ProfileListScreenPreview() {
    FinalRoundTheme(dynamicColor = false) {
        ProfileListScreen(
            uiState = ProfileListUiState(
                profiles = listOf(
                    ProfileSummary(ProfileId(1), "Azul"),
                    ProfileSummary(ProfileId(2), "Wingspan"),
                ),
                isLoading = false,
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onCreateProfile = {},
            onEditProfile = {},
            onStartSession = {},
            onDeleteRequested = {},
            onDeleteConfirmed = {},
            onDeleteCancelled = {},
            onNavigateBack = {},
        )
    }
}
