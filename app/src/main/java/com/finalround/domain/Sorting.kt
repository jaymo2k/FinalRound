package com.finalround.domain

import java.text.Collator

/** Pure list orderings for the profile and session lists. */
object Sorting {

    /**
     * Sorts profiles alphabetically by name using [collator] (callers configure locale and
     * strength, e.g. SECONDARY so "apple" sorts next to "Apple"). Ties break on id ascending.
     * Requirement 2.1.
     */
    fun profilesByName(profiles: List<ProfileSummary>, collator: Collator): List<ProfileSummary> =
        profiles.sortedWith(
            Comparator<ProfileSummary> { a, b -> collator.compare(a.name, b.name) }
                .thenBy { it.id.value },
        )

    /**
     * Sorts sessions newest first by createdAt, with ties broken by id descending.
     * Requirement 7.1.
     */
    fun sessionsNewestFirst(sessions: List<SessionSummary>): List<SessionSummary> =
        sessions.sortedWith(
            compareByDescending<SessionSummary> { it.createdAt }
                .thenByDescending { it.id.value },
        )
}
