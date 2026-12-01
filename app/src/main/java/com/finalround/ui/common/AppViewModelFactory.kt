package com.finalround.ui.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.finalround.FinalRoundApplication
import com.finalround.di.AppContainer

/** The process-wide [AppContainer], read from the [FinalRoundApplication] in these extras. */
fun CreationExtras.appContainer(): AppContainer {
    val app = checkNotNull(this[APPLICATION_KEY]) { "CreationExtras has no APPLICATION_KEY" }
    check(app is FinalRoundApplication) { "Application is ${app::class.java.name}, not FinalRoundApplication" }
    return app.container
}

/**
 * Builds a [ViewModelProvider.Factory] for [VM] from the app's [AppContainer].
 *
 * [create] runs with the [CreationExtras] as receiver, so ViewModels that need a
 * `SavedStateHandle` call `createSavedStateHandle()` inside it:
 *
 * ```
 * val factory = appViewModelFactory { container ->
 *     ScoreEntryViewModel(createSavedStateHandle(), container.sessionRepository, container.appStateRepository)
 * }
 * val vm: ScoreEntryViewModel = viewModel(factory = factory)
 * ```
 */
inline fun <reified VM : ViewModel> appViewModelFactory(
    crossinline create: CreationExtras.(AppContainer) -> VM,
): ViewModelProvider.Factory = viewModelFactory {
    initializer { create(appContainer()) }
}
