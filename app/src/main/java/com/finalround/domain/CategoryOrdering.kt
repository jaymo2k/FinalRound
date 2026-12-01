package com.finalround.domain

/**
 * Pure reorder helpers for the profile form's category list (Requirement 1.6).
 *
 * Each function returns a new list with the element at [index] swapped with its neighbour.
 * Moving the first element up, the last element down, or using an out-of-range index
 * returns the list unchanged.
 */
object CategoryOrdering {

    /** Swaps the element at [index] with the one before it. */
    fun <T> moveUp(list: List<T>, index: Int): List<T> =
        if (index in 1..list.lastIndex) list.swapped(index, index - 1) else list

    /** Swaps the element at [index] with the one after it. */
    fun <T> moveDown(list: List<T>, index: Int): List<T> =
        if (index in 0 until list.lastIndex) list.swapped(index, index + 1) else list

    private fun <T> List<T>.swapped(i: Int, j: Int): List<T> =
        toMutableList().apply {
            val tmp = this[i]
            this[i] = this[j]
            this[j] = tmp
        }
}
