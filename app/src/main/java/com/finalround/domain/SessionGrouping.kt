package com.finalround.domain

/** Sessions of one game profile on the session list. */
data class SessionGroup(
    /** Stable id for expand/collapse state and list keys. */
    val key: String,
    /** Header label: the game name of the group's newest session. */
    val gameName: String,
    /** Newest first. */
    val sessions: List<SessionSummary>,
) {
    val inProgressCount: Int get() = sessions.count { it.status == SessionStatus.IN_PROGRESS }
}

/** Groups the session list by the game profile each session was started from. */
object SessionGrouping {

    /**
     * Groups [sessionsNewestFirst] by [SessionSummary.sourceProfileId]. Sessions whose profile
     * was deleted have no id, so they are grouped by their game-name snapshot instead
     * (case-insensitive, trimmed).
     *
     * Groups are ordered by their newest session, and sessions keep their input order, so a
     * newest-first input gives newest-first groups and sessions. The header uses the newest
     * session's game name, so a renamed profile shows its current name once it is played again.
     */
    fun group(sessionsNewestFirst: List<SessionSummary>): List<SessionGroup> =
        sessionsNewestFirst
            .groupBy(::keyFor) // LinkedHashMap: groups in order of first (newest) appearance.
            .map { (key, sessions) -> SessionGroup(key, sessions.first().gameName, sessions) }

    fun keyFor(session: SessionSummary): String =
        session.sourceProfileId?.let { "profile_${it.value}" }
            ?: "game_${NameRules.normalize(session.gameName)}"
}
