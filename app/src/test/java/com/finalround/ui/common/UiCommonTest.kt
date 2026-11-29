package com.finalround.ui.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.finalround.FinalRoundApplication
import com.finalround.data.AppStateRepository
import com.finalround.data.SessionRepository
import com.finalround.ui.nav.Destination
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlinx.serialization.json.Json
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Factory wiring against the real [FinalRoundApplication], plus [UiEvent]/[Destination] basics. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class UiCommonTest {

    private class TestViewModel(
        val sessions: SessionRepository,
        val appState: AppStateRepository,
    ) : ViewModel()

    @Test
    fun factoryBuildsViewModelFromAppContainer() {
        val app = ApplicationProvider.getApplicationContext<FinalRoundApplication>()
        val factory = appViewModelFactory { c -> TestViewModel(c.sessionRepository, c.appStateRepository) }
        val extras = MutableCreationExtras().apply { set(APPLICATION_KEY, app) }

        val vm = factory.create(TestViewModel::class.java, extras)

        vm.sessions shouldBeSameInstanceAs app.container.sessionRepository
        vm.appState shouldBeSameInstanceAs app.container.appStateRepository
    }

    @Test
    fun saveFailedRetryInvokesTheGivenWrite() {
        var retries = 0
        val event = UiEvent.SaveFailed(retry = { retries++ })
        event.retry()
        retries shouldBe 1
        event.message shouldBe "Your latest change was not saved."
    }

    @Test
    fun destinationsSerializeRoundTrip() {
        val all = listOf(
            Destination.SessionList,
            Destination.ProfileList,
            Destination.ProfileForm(null),
            Destination.ProfileForm(3),
            Destination.NewSession(4),
            Destination.ScoreEntry(5),
            Destination.FinalScore(6),
        )
        all.forEach { d ->
            Json.decodeFromString(Destination.serializer(), Json.encodeToString(Destination.serializer(), d)) shouldBe d
        }
        UiEvent.Navigate(Destination.ScoreEntry(5), popCurrent = true) shouldBe
            UiEvent.Navigate(Destination.ScoreEntry(5), popCurrent = true)
    }
}
