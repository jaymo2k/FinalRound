package com.finalround.ui.nav

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.finalround.ui.common.UiEvent
import com.finalround.ui.finalscore.FinalScoreRoute
import com.finalround.ui.profiles.ProfileFormRoute
import com.finalround.ui.profiles.ProfileListRoute
import com.finalround.ui.profiles.ProfileListViewModel
import com.finalround.ui.score.ScoreEntryRoute
import com.finalround.ui.session.NewSessionRoute
import com.finalround.ui.session.SessionListRoute

/**
 * The app's single NavHost. Start destination is [Destination.SessionList].
 *
 * Each destination's ViewModel is created by its `*Route` composable through the
 * AppContainer-backed factory. Type-safe route arguments (`profileId`, `sessionId`) land in the
 * entry's `SavedStateHandle` under their property names, which is where the ViewModels read them.
 *
 * [snackbarHostState] is shared by the screens whose messages are followed by navigation
 * (e.g. "This game no longer exists" → SessionList), so the message survives the transition.
 *
 * Launch resume (Req 6.3): when [resumeSessionId] is non-null, `ScoreEntry(resumeSessionId)` is
 * pushed on top of SessionList once, without a transition and behind an opaque cover so the
 * list does not flash; [onResumeHandled] is then called so the caller can drop the id.
 * Tests can pass their own [navController] and [resumeSessionId] to check this directly.
 */
@Composable
fun FinalRoundNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    resumeSessionId: Long? = null,
    onResumeHandled: () -> Unit = {},
) {
    // Back stack entry id of the ScoreEntry pushed by the launch resume. Transitions into it
    // are skipped so the list does not visibly fade into the score screen on launch.
    var resumeEntryId by remember { mutableStateOf<String?>(null) }
    // Covers the first frame(s), where SessionList is composed before the resume push lands.
    var resumePending by remember(resumeSessionId) { mutableStateOf(resumeSessionId != null) }

    Box(modifier = modifier) {
        NavHost(
            navController = navController,
            startDestination = Destination.SessionList,
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                if (targetState.id == resumeEntryId) EnterTransition.None else fadeIn(tween(FADE_MS))
            },
            exitTransition = {
                if (targetState.id == resumeEntryId) ExitTransition.None else fadeOut(tween(FADE_MS))
            },
        ) {
            graph(navController, snackbarHostState)
        }
        if (resumePending) {
            // Opaque, input-blocking blank screen in the theme's surface color.
            Surface(modifier = Modifier.fillMaxSize()) {}
        }
    }

    // Req 6.3: on a fresh launch with an in-progress last open session, push ScoreEntry on top
    // of SessionList (so Back returns to the list). Runs after NavHost has set its graph.
    LaunchedEffect(resumeSessionId) {
        val id = resumeSessionId ?: return@LaunchedEffect
        navController.navigate(Destination.ScoreEntry(id)) { launchSingleTop = true }
        resumeEntryId = navController.currentBackStackEntry?.id
        resumePending = false
        onResumeHandled()
    }
}

/** Navigation Compose's default fade duration, kept for every other transition. */
private const val FADE_MS = 700

private fun NavGraphBuilder.graph(
    navController: NavHostController,
    snackbarHostState: SnackbarHostState,
) {
    composable<Destination.SessionList> { entry ->
        SessionListRoute(
            onNavigate = { navController.handle(it, from = entry) },
            onOpenProfiles = { navController.navigateFrom(entry, Destination.ProfileList) },
            snackbarHostState = snackbarHostState,
        )
    }

    composable<Destination.ProfileList> { entry ->
        ProfileListRoute(
            viewModel = viewModel(factory = ProfileListViewModel.Factory),
            onCreateProfile = { navController.navigateFrom(entry, Destination.ProfileForm(null)) },
            onEditProfile = { id -> navController.navigateFrom(entry, Destination.ProfileForm(id.value)) },
            onStartSession = { id -> navController.navigateFrom(entry, Destination.NewSession(id.value)) },
            onNavigateBack = { navController.popFrom(entry) },
        )
    }

    composable<Destination.ProfileForm> { entry ->
        ProfileFormRoute(onClose = { navController.popFrom(entry) })
    }

    composable<Destination.NewSession> { entry ->
        NewSessionRoute(
            onNavigate = { navController.handle(it, from = entry) },
            onNavigateUp = { navController.popFrom(entry) },
            snackbarHostState = snackbarHostState,
        )
    }

    composable<Destination.ScoreEntry> { entry ->
        ScoreEntryRoute(
            onNavigate = { navController.handle(it, from = entry) },
            onBack = { navController.popFrom(entry) },
            snackbarHostState = snackbarHostState,
        )
    }

    composable<Destination.FinalScore> { entry ->
        FinalScoreRoute(
            onNavigate = { navController.handle(it, from = entry) },
            onBack = { navController.popFrom(entry) },
            snackbarHostState = snackbarHostState,
        )
    }
}

/**
 * Performs a ViewModel [UiEvent.Navigate] emitted by the screen at [from].
 *
 * - Ignored unless [from] is still the top entry, so a late event from a screen the user has
 *   already left (or that is animating out) cannot push a second screen.
 * - [Destination.SessionList] is the root: it is reached by popping back to it, never by
 *   pushing a duplicate. If it is somehow not on the stack, the stack is reset to it.
 * - Otherwise [UiEvent.Navigate.popCurrent] removes [from] before pushing the destination
 *   (Who Won: ScoreEntry → FinalScore; Edit scores: FinalScore → ScoreEntry, Req 8.4, 8.9;
 *   NewSession → ScoreEntry, Req 3.6).
 */
internal fun NavHostController.handle(event: UiEvent.Navigate, from: NavBackStackEntry) {
    if (!from.isTopOf(this)) return
    when (val destination = event.destination) {
        Destination.SessionList -> {
            if (!popBackStack<Destination.SessionList>(inclusive = false)) {
                navigate(Destination.SessionList) {
                    popUpTo(graph.id) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
        else -> navigate(destination) {
            if (event.popCurrent) popUpTo(from.destination.id) { inclusive = true }
            launchSingleTop = true
        }
    }
}

/** Pushes [destination] from a user action on [from]; drops repeat taps during transitions. */
private fun NavHostController.navigateFrom(from: NavBackStackEntry, destination: Destination) {
    if (!from.isResumed()) return
    navigate(destination) { launchSingleTop = true }
}

/** Pops [from] if it is still the top entry, so double back taps cannot pop two screens. */
private fun NavHostController.popFrom(from: NavBackStackEntry) {
    if (from.isTopOf(this)) popBackStack()
}

private fun NavBackStackEntry.isTopOf(navController: NavHostController): Boolean =
    navController.currentBackStackEntry?.id == id

private fun NavBackStackEntry.isResumed(): Boolean =
    lifecycle.currentState == Lifecycle.State.RESUMED
