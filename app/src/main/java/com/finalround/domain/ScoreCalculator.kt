package com.finalround.domain

/** One player's computed result. */
data class PlayerResult(
    val player: Player,
    /** Sum of the player's entries, empty counted as 0 (8.2). Max magnitude 9999 × 30 × 20 fits Int. */
    val total: Int,
    /** Subtotal per session category, summed over all rounds (8.6). Every session category is present. */
    val categorySubtotals: Map<CategoryId, Int>,
    val isWinner: Boolean,
)

/** The computed outcome of a session. */
data class SessionResult(
    /** Best to worst per the session's [WinRule]; ties keep player position order (8.5). */
    val ranked: List<PlayerResult>,
    /** All players sharing the best total (8.7, 8.8). Non-empty when the session has players. */
    val winners: Set<PlayerId>,
    /** Number of empty (null) Score_Entries (8.3). */
    val emptyEntryCount: Int,
)

/** Pure calculation of totals and winners. Never modifies the session (8.4 is a repository call). */
object ScoreCalculator {

    fun calculate(session: GameSession): SessionResult {
        // Start every player at 0 for every category so subtotals are complete even when all empty.
        val subtotals: Map<PlayerId, MutableMap<CategoryId, Int>> =
            session.players.associate { player ->
                player.id to session.categories.associateTo(LinkedHashMap()) { it.id to 0 }
            }

        var emptyEntryCount = 0
        for ((key, value) in session.scores) {
            if (value == null) {
                emptyEntryCount++
                continue
            }
            val playerSubtotals = subtotals[key.playerId] ?: continue
            playerSubtotals[key.categoryId] = (playerSubtotals[key.categoryId] ?: 0) + value
        }

        val comparator = session.winRule.totalComparator
        // Stable sort on the position-ordered list: ties keep player position order.
        val sorted = session.players
            .map { player ->
                val playerSubtotals = subtotals.getValue(player.id).toMap()
                PlayerResult(player, playerSubtotals.values.sum(), playerSubtotals, isWinner = false)
            }
            .sortedWith(compareBy(comparator) { it.total })

        val bestTotal = sorted.firstOrNull()?.total
        val winners: Set<PlayerId> = if (bestTotal == null) {
            emptySet()
        } else {
            sorted.filter { comparator.compare(it.total, bestTotal) == 0 }
                .mapTo(LinkedHashSet()) { it.player.id }
        }

        val ranked = sorted.map { it.copy(isWinner = it.player.id in winners) }

        return SessionResult(ranked = ranked, winners = winners, emptyEntryCount = emptyEntryCount)
    }
}
