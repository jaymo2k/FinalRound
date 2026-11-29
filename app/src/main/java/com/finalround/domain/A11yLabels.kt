package com.finalround.domain

/**
 * Screen reader strings for the score grid (Requirements 4.4, 5.7).
 */
object A11yLabels {

    /** "Score for {player}, {category}", plus ", round {k}" when [round] is given. */
    fun cell(player: String, category: String, round: Int? = null): String =
        buildString {
            append("Score for ").append(player).append(", ").append(category)
            if (round != null) append(", round ").append(round)
        }

    /** "Increase {player} {category} by 1". */
    fun increment(player: String, category: String): String =
        "Increase $player $category by 1"

    /** "Decrease {player} {category} by 1". */
    fun decrement(player: String, category: String): String =
        "Decrease $player $category by 1"
}
