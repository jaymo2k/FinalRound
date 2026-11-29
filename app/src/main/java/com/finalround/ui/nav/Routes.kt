package com.finalround.ui.nav

import kotlinx.serialization.Serializable

/**
 * Navigation targets for the app. Each subtype is a `@Serializable` type-safe Navigation
 * Compose route, so ViewModels can emit them in [com.finalround.ui.common.UiEvent.Navigate]
 * and the NavHost can pass them straight to `navController.navigate(...)`.
 *
 * Ids are raw `Long`s (not the domain value classes) so the route arguments serialize as
 * plain nav arguments.
 */
@Serializable
sealed interface Destination {
    /** Start destination. */
    @Serializable
    data object SessionList : Destination

    @Serializable
    data object ProfileList : Destination

    /** [profileId] null = create a new profile. */
    @Serializable
    data class ProfileForm(val profileId: Long? = null) : Destination

    @Serializable
    data class NewSession(val profileId: Long) : Destination

    @Serializable
    data class ScoreEntry(val sessionId: Long) : Destination

    @Serializable
    data class FinalScore(val sessionId: Long) : Destination
}
