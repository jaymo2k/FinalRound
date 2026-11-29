package com.finalround.domain

/**
 * How totals decide the winner. [totalComparator] orders totals from best to worst.
 * Adding a rule means adding a value and its comparator.
 */
enum class WinRule {
    /** The highest total wins (most games). */
    HIGHEST_WINS,

    /** The lowest total wins (e.g. golf, Hearts). */
    LOWEST_WINS;

    val totalComparator: Comparator<Int>
        get() = when (this) {
            HIGHEST_WINS -> reverseOrder()
            LOWEST_WINS -> naturalOrder()
        }
}
