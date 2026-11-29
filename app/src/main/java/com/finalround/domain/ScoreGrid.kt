package com.finalround.domain

/**
 * The score grid model the Score Entry screen renders (Requirements 4.1, 4.2, 4.5).
 */
object ScoreGrid {

    /**
     * Returns one row per Player in [GameSession.players] order. Each row holds one [ScoreKey]
     * per Scoring_Category in [GameSession.categories] order, all for [round].
     */
    fun cellsFor(session: GameSession, round: Int): List<List<ScoreKey>> =
        session.players.map { player ->
            session.categories.map { category -> ScoreKey(player.id, category.id, round) }
        }
}
