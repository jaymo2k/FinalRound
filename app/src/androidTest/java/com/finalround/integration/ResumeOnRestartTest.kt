package com.finalround.integration

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.finalround.FinalRoundApplication
import com.finalround.MainActivity
import com.finalround.domain.RoundMode
import com.finalround.domain.SessionId
import com.finalround.ui.score.ScoreEntryTestTags
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Reopening the last open in-progress session after the activity is recreated and after a
 * fresh launch (Req 6.3).
 *
 * Runs against the app's real [com.finalround.di.AppContainer], so the activity reads the same
 * database. Each test only adds its own session and removes it afterwards.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ResumeOnRestartTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val container =
        ApplicationProvider.getApplicationContext<FinalRoundApplication>().container
    private var createdId: SessionId? = null
    private val sessionId: SessionId get() = checkNotNull(createdId)
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp(): Unit = runBlocking {
        val profile = DurabilityFixtures.profile(GAME_NAME, 3, RoundMode.ROUND_BASED, 2)
        createdId = container.sessionRepository.create(DurabilityFixtures.newSession(profile, playerCount = 2))
        // As if the user had this session open when the app was last stopped.
        container.appStateRepository.setLastOpenSession(sessionId)
    }

    @After
    fun tearDown(): Unit = runBlocking {
        scenario?.close()
        container.appStateRepository.setLastOpenSession(null)
        createdId?.let { container.sessionRepository.delete(it) }
    }

    @Test
    fun scoreEntryIsShownAgainAfterRecreate() {
        val scenario = launch()
        assertScoreEntryShown()

        scenario.recreate()

        assertScoreEntryShown()
        assertMarkerKept()
    }

    @Test
    fun scoreEntryIsShownOnFreshLaunchAfterClose() {
        launch()
        assertScoreEntryShown()

        // Leaving the app without Back must keep the marker.
        scenario!!.close()
        scenario = null
        assertMarkerKept()

        launch()
        assertScoreEntryShown()
        assertMarkerKept()
    }

    private fun launch(): ActivityScenario<MainActivity> =
        ActivityScenario.launch(MainActivity::class.java).also { scenario = it }

    private fun assertScoreEntryShown() {
        composeRule.waitUntilAtLeastOneExists(hasTestTag(ScoreEntryTestTags.WHO_WON), TIMEOUT_MS)
        // The title shows this session's game name once it has loaded.
        composeRule.waitUntilAtLeastOneExists(hasText(GAME_NAME), TIMEOUT_MS)
        composeRule.onNodeWithTag(ScoreEntryTestTags.WHO_WON).assertIsDisplayed()
    }

    private fun assertMarkerKept() = runBlocking {
        assertEquals(sessionId, container.appStateRepository.lastOpenSessionId())
    }

    private companion object {
        const val GAME_NAME = "Resume Durability Game"
        const val TIMEOUT_MS = 10_000L
    }
}
