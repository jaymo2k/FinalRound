package com.finalround.domain

import java.time.Instant

/** Builds an unsaved [NewSession] from a [GameProfile] snapshot (Req 3.1, 3.5). */
object SessionFactory {

    /**
     * Copies the profile's name, ordered categories, Round_Mode, Round_Count, and win rule,
     * trims [playerNames], and creates one empty (`null`) Score_Entry per
     * player × category × round. Single-tally sessions use one implicit round, number 1.
     *
     * [sessionName] is trimmed; blank becomes null (no name).
     *
     * Callers are expected to validate [playerNames] with `PlayerListValidator` and
     * [sessionName] with [SessionNameRules] first.
     */
    fun create(
        profile: GameProfile,
        playerNames: List<String>,
        createdAt: Instant,
        sessionName: String? = null,
    ): NewSession {
        val trimmedNames = playerNames.map { it.trim() }
        val categoryNames = profile.categories.map { it.name }
        val rounds = 1..(profile.roundCount ?: 1)

        val scores = LinkedHashMap<NewScoreKey, Int?>()
        for (playerIndex in trimmedNames.indices) {
            for (categoryIndex in categoryNames.indices) {
                for (round in rounds) {
                    scores[NewScoreKey(playerIndex, categoryIndex, round)] = null
                }
            }
        }

        return NewSession(
            sourceProfileId = profile.id,
            gameName = profile.name,
            categoryNames = categoryNames,
            roundMode = profile.roundMode,
            roundCount = profile.roundCount,
            winRule = profile.winRule,
            playerNames = trimmedNames,
            scores = scores,
            status = SessionStatus.IN_PROGRESS,
            createdAt = createdAt,
            sessionName = SessionNameRules.normalize(sessionName),
        )
    }
}
