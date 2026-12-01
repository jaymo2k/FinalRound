package com.finalround.domain

import java.util.Locale

/** Shared name rules for profile, category, and player names. */
object NameRules {

    /** Key used for case-insensitive duplicate checks. */
    fun normalize(s: String): String = s.trim().lowercase(Locale.ROOT)

    /** Length in Unicode code points, so an emoji counts as one character. */
    fun length(s: String): Int = s.codePointCount(0, s.length)

    /** Code-point length after trimming leading and trailing whitespace. */
    fun trimmedLength(s: String): Int = length(s.trim())
}
