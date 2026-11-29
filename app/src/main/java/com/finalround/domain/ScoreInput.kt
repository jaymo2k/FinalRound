package com.finalround.domain

/** Score cell text parsing and Stepper arithmetic (Requirements 5.1–5.6). */
object ScoreInput {
    const val MIN = -9999
    const val MAX = 9999

    /** Largest number of significant digits a value in [MIN]..[MAX] can have. */
    private const val MAX_SIGNIFICANT_DIGITS = 4

    /** Java regex `\s`: space, \t, \n, \u000B, \u000C, \r. */
    private const val ASCII_WHITESPACE = " \t\n\u000B\u000C\r"

    sealed interface ParseResult {
        /** [value] is null when the text was blank, which clears the cell to empty. */
        data class Valid(val value: Int?) : ParseResult
        data object NotInteger : ParseResult
        data object OutOfRange : ParseResult
    }

    /**
     * Parses typed score text. Surrounding ASCII whitespace is ignored and blank text is
     * `Valid(null)`. Only an optional sign followed by ASCII digits 0-9 is an integer;
     * partial input such as "-" is [ParseResult.NotInteger]. Digit strings with more than
     * four significant digits are [ParseResult.OutOfRange] before any numeric conversion,
     * so arbitrarily long input never overflows.
     */
    fun parse(text: String): ParseResult {
        // ASCII whitespace only, matching the design pattern's `\s` ([ \t\n\x0B\f\r]).
        // Unicode spaces such as NBSP are not stripped, so "\u00A09" is NotInteger.
        val trimmed = text.trim { it in ASCII_WHITESPACE }
        if (trimmed.isEmpty()) return ParseResult.Valid(null)
        if (!ASCII_INTEGER.matches(trimmed)) return ParseResult.NotInteger

        val negative = trimmed[0] == '-'
        val digits = trimmed.trimStart('+', '-').trimStart('0')
        if (digits.length > MAX_SIGNIFICANT_DIGITS) return ParseResult.OutOfRange

        val magnitude = if (digits.isEmpty()) 0 else digits.toInt()
        val value = if (negative) -magnitude else magnitude
        return if (value in MIN..MAX) ParseResult.Valid(value) else ParseResult.OutOfRange
    }

    /**
     * Input mask for the score field. Keeps ASCII digits and one leading '-', dropping every
     * other character. Returns null (reject the edit) if the result has more than four digits,
     * so the field can never hold a value outside [MIN]..[MAX].
     */
    fun mask(text: String): String? {
        val out = StringBuilder()
        var digits = 0
        for (c in text) {
            when {
                c in '0'..'9' -> {
                    out.append(c)
                    digits++
                }
                c == '-' && out.isEmpty() -> out.append(c)
            }
        }
        return if (digits > MAX_SIGNIFICANT_DIGITS) null else out.toString()
    }

    /** Adds 1, treating an empty cell as 0, and clamps to [MIN]..[MAX] (5.2, 5.4, 5.5). */
    fun increment(current: Int?): Int = clamp((current ?: 0) + 1)

    /** Subtracts 1, treating an empty cell as 0, and clamps to [MIN]..[MAX] (5.3, 5.4, 5.5). */
    fun decrement(current: Int?): Int = clamp((current ?: 0) - 1)

    private fun clamp(v: Int): Int = v.coerceIn(MIN, MAX)
}
