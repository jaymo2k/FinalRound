package com.finalround.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.finalround.FinalRoundApplication
import com.finalround.di.AppContainer
import com.finalround.domain.CategoryId
import com.finalround.domain.GameProfile
import com.finalround.domain.ProfileId
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoringCategory
import com.finalround.domain.SessionFactory
import com.finalround.domain.SessionGrouping
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import com.finalround.domain.SessionSummary
import com.finalround.ui.nav.Destination
import com.finalround.ui.nav.FinalRoundNavHost
import com.finalround.ui.profiles.ProfileListText
import com.finalround.ui.score.ScoreEntryTestTags
import com.finalround.ui.session.NewSessionTestTags
import com.finalround.ui.session.SessionListTestTags
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import kotlin.reflect.KClass

/**
 * End-to-end navigation through the real [FinalRoundNavHost], ViewModels, and the app's Room
 * database (task 12.4, Requirements 3.6, 7.2, 7.3, 8.9).
 *
 * The NavHost's ViewModels read the process-wide [AppContainer], so these tests seed and wipe
 * the app's own database. They must not run on a device whose FinalRound data matters.
 */
@RunWith(AndroidJUnit4::class)
class NavigationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val container: AppContainer
        get() = ApplicationProvider.getApplicationContext<FinalRoundApplication>().container

    private lateinit var navController: NavHostController

    @Before
    fun setUp() {
        // Runs on the instrumentation thread, so Room's main-thread check is not hit.
        container.database.clearAllTables()
        composeRule.enableAccessibilityChecks()
    }

    /** Checks only run after actions; also check the final state of each test. */
    @After
    fun tearDown() {
        composeRule.onRoot().tryPerformAccessibilityChecks()
        container.database.clearAllTables()
    }

    // ---------------------------------------------------------------------------------------
    // Tests
    // ---------------------------------------------------------------------------------------

    /** Req 7.2: tapping an in-progress session opens the Score_Entry_Screen for that session. */
    @Test
    fun inProgressSession_opensScoreEntry() {
        val sessionId = seedSession(SessionStatus.IN_PROGRESS)
        setNavHost()

        composeRule.onNodeWithTag(SessionListTestTags.row(sessionId)).performClick()

        val entry = waitForTop(Destination.ScoreEntry::class)
        assertEquals(sessionId.value, entry.toRoute<Destination.ScoreEntry>().sessionId)
        assertPreviousIs(Destination.SessionList::class)
        composeRule.onNodeWithTag(ScoreEntryTestTags.WHO_WON).assertExists()
    }

    /** Req 7.3: tapping a finished session opens the Final_Score_Screen for that session. */
    @Test
    fun finishedSession_opensFinalScore() {
        val sessionId = seedSession(SessionStatus.FINISHED)
        setNavHost()

        expandGroupOf(sessionId)
        composeRule.onNodeWithTag(SessionListTestTags.row(sessionId)).performClick()

        val entry = waitForTop(Destination.FinalScore::class)
        assertEquals(sessionId.value, entry.toRoute<Destination.FinalScore>().sessionId)
        assertPreviousIs(Destination.SessionList::class)
        composeRule.waitUntil(TIMEOUT_MS) { exists(hasText(EDIT_SCORES)) }
    }

    /**
     * Req 3.6: confirming the player list on a new session persists the session and lands on
     * its Score_Entry_Screen; the player entry screen is not left on the back stack.
     */
    @Test
    fun newSessionConfirm_landsOnScoreEntry() {
        val profileId = seedProfile()
        setNavHost()

        composeRule.onNodeWithTag(SessionListTestTags.PROFILES).performClick()
        waitForTop(Destination.ProfileList::class)
        composeRule.waitUntil(TIMEOUT_MS) {
            exists(hasContentDescription(ProfileListText.startSession(PROFILE_NAME)))
        }
        composeRule.onNodeWithContentDescription(ProfileListText.startSession(PROFILE_NAME))
            .performClick()

        val newSession = waitForTop(Destination.NewSession::class)
        assertEquals(profileId.value, newSession.toRoute<Destination.NewSession>().profileId)
        composeRule.waitUntil(TIMEOUT_MS) { exists(NewSessionTestTags.nameField(0)) }
        composeRule.onNodeWithTag(NewSessionTestTags.nameField(0)).performTextInput("Ada")
        composeRule.onNodeWithTag(NewSessionTestTags.CONFIRM).performClick()

        val entry = waitForTop(Destination.ScoreEntry::class)
        val sessionId = SessionId(entry.toRoute<Destination.ScoreEntry>().sessionId)
        // NewSession is popped (popCurrent), so Back from score entry returns to the profiles.
        assertPreviousIs(Destination.ProfileList::class)

        val session = runBlocking { container.sessionRepository.get(sessionId) }
        assertNotNull("session $sessionId should be persisted", session)
        assertEquals(PROFILE_NAME, session!!.gameName)
        assertEquals(listOf("Ada"), session.players.map { it.name })
        assertEquals(SessionStatus.IN_PROGRESS, session.status)
        composeRule.onNodeWithTag(ScoreEntryTestTags.WHO_WON).assertExists()
    }

    /**
     * Req 8.9: "Edit scores" on the Final_Score_Screen returns to the Score_Entry_Screen for the
     * same session, pops the final screen, and makes the session in progress again.
     */
    @Test
    fun editScores_returnsToScoreEntry() {
        val sessionId = seedSession(SessionStatus.FINISHED)
        setNavHost()

        expandGroupOf(sessionId)
        composeRule.onNodeWithTag(SessionListTestTags.row(sessionId)).performClick()
        waitForTop(Destination.FinalScore::class)
        composeRule.waitUntil(TIMEOUT_MS) { exists(hasText(EDIT_SCORES)) }
        composeRule.onNodeWithText(EDIT_SCORES).performClick()

        val entry = waitForTop(Destination.ScoreEntry::class)
        assertEquals(sessionId.value, entry.toRoute<Destination.ScoreEntry>().sessionId)
        // FinalScore was replaced, not stacked under the score screen.
        assertPreviousIs(Destination.SessionList::class)
        assertFalse(
            "FinalScore should be popped",
            composeRule.runOnUiThread {
                navController.previousBackStackEntry?.destination?.hasRoute(Destination.FinalScore::class)
            } == true,
        )

        val status = runBlocking {
            container.sessionRepository.observeSession(sessionId).first { it?.status == SessionStatus.IN_PROGRESS }
        }?.status
        assertEquals(SessionStatus.IN_PROGRESS, status)
        composeRule.onNodeWithTag(ScoreEntryTestTags.WHO_WON).assertExists()
    }

    // ---------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------

    private fun setNavHost() {
        composeRule.setContent {
            navController = rememberNavController()
            UiTestFixtures.Themed {
                FinalRoundNavHost(navController = navController)
            }
        }
    }

    private fun profile(): GameProfile = GameProfile(
        id = null,
        name = PROFILE_NAME,
        categories = listOf(
            ScoringCategory(CategoryId(0), "Birds"),
            ScoringCategory(CategoryId(0), "Eggs"),
        ),
        roundMode = RoundMode.SINGLE_TALLY,
        roundCount = null,
    )

    private fun seedProfile(): ProfileId = runBlocking { container.profileRepository.save(profile()) }

    /** Finished-only groups start collapsed on the session list, so open the group first. */
    private fun expandGroupOf(sessionId: SessionId) {
        val key = SessionGrouping.keyFor(
            SessionSummary(sessionId, PROFILE_NAME, emptyList(), Instant.EPOCH, SessionStatus.FINISHED),
        )
        composeRule.onNodeWithTag(SessionListTestTags.group(key)).performClick()
    }

    private fun seedSession(status: SessionStatus): SessionId = runBlocking {
        val newSession = SessionFactory.create(
            profile = profile(),
            playerNames = listOf("Ada", "Grace"),
            createdAt = Instant.parse("2026-03-04T19:30:00Z"),
        )
        val id = container.sessionRepository.create(newSession)
        if (status != SessionStatus.IN_PROGRESS) container.sessionRepository.setStatus(id, status)
        id
    }

    /** Waits until the top back stack entry is [route] and returns that entry. */
    private fun waitForTop(route: KClass<out Destination>): NavBackStackEntry {
        composeRule.waitUntil(TIMEOUT_MS) {
            composeRule.runOnUiThread {
                navController.currentBackStackEntry?.destination?.hasRoute(route) == true
            }
        }
        composeRule.waitForIdle()
        return composeRule.runOnUiThread { navController.currentBackStackEntry!! }
    }

    private fun assertPreviousIs(route: KClass<out Destination>) {
        val previous = composeRule.runOnUiThread { navController.previousBackStackEntry?.destination }
        assertTrue(
            "expected previous entry ${route.simpleName}, was ${previous?.route}",
            previous?.hasRoute(route) == true,
        )
    }

    private fun exists(tag: String): Boolean = exists(hasTestTag(tag))

    private fun exists(matcher: SemanticsMatcher): Boolean =
        composeRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    private companion object {
        const val TIMEOUT_MS = 5_000L
        const val PROFILE_NAME = "Wingspan"
        const val EDIT_SCORES = "Edit scores"
    }
}
