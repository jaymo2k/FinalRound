package com.finalround.domain

/**
 * Rules for the optional Game_Session name (e.g. "Friday night rematch").
 *
 * Blank means "no name". A non-blank name is trimmed and may be at most [NAME_MAX] code points.
 */
object SessionNameRules {
    /** Matches the game profile name limit. */
    const val NAME_MAX = 50

    /** True if the trimmed name exceeds [NAME_MAX] code points. Blank is never too long. */
    fun isTooLong(name: String): Boolean = NameRules.trimmedLength(name) > NAME_MAX

    /** Trimmed name, or null if blank. */
    fun normalize(name: String?): String? = name?.trim()?.takeIf { it.isNotEmpty() }
}
