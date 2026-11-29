package com.finalround.domain

/**
 * How totals decide the winner. [totalComparator] orders totals from best to worst.
 * Adding a rule (for example LOWEST_WINS) means adding a value and its comparator.
 */
enum class WinRule {
    HIGHEST_WINS;

    val totalComparator: Comparator<Int>
        get() = when (this) {
            HIGHEST_WINS -> reverseOrder()
        }
}
