package com.finalround.domain

/** Numeric text accepted from the user: an optional sign followed by ASCII digits 0-9 only. */
internal val ASCII_INTEGER = Regex("[+-]?[0-9]+")

/**
 * Parses already-trimmed user text as an integer using ASCII digits only.
 *
 * Returns null for anything else, including other Unicode decimal digits (for example
 * fullwidth "１０"), which [String.toIntOrNull] would otherwise accept. Also returns null
 * when the value does not fit in an [Int].
 */
internal fun parseAsciiInt(text: String): Int? =
    if (ASCII_INTEGER.matches(text)) text.toIntOrNull() else null
