package com.finalround

import com.finalround.domain.CategoryId
import com.finalround.domain.GameProfile
import com.finalround.domain.GameSession
import com.finalround.domain.NameRules
import com.finalround.domain.Player
import com.finalround.domain.PlayerId
import com.finalround.domain.ProfileDraft
import com.finalround.domain.ProfileId
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoreKey
import com.finalround.domain.ScoringCategory
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import com.finalround.domain.WinRule
import io.kotest.property.Arb
import io.kotest.property.RandomSource
import io.kotest.property.arbitrary.arbitrary
import java.time.Instant
import kotlin.random.Random

/*
 * Shared Kotest generators for the board-game-score-tracker property tests.
 *
 * Generators are built with `arbitrary { rs -> ... }` and draw directly from `rs.random`, so
 * every failure is reproducible from the printed Kotest seed. They do not shrink; the inputs
 * are small enough to read as they are.
 */

/** Limits from the requirements, duplicated here so the generators do not depend on validators. */
object Limits {
    const val PROFILE_NAME_MAX = 50
    const val CATEGORY_NAME_MAX = 40
    const val CATEGORIES_MAX = 30
    const val PLAYER_NAME_MAX = 30
    const val PLAYERS_MAX = 12
    const val ROUND_COUNT_MAX = 20
    const val SCORE_MIN = -9999
    const val SCORE_MAX = 9999
}

// ---------------------------------------------------------------------------------------------
// Name building blocks
// ---------------------------------------------------------------------------------------------

private const val LETTERS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
private const val DIGITS = "0123456789"

/** Supplementary-plane emoji: two UTF-16 chars but one code point each. */
private val EMOJI = listOf("😀", "🎲", "🃏", "🏆", "🧩")

private val PADDING = listOf(" ", "  ", "\t", " \t ", "\n")

/** One non-whitespace code point: mostly ASCII letters/digits, sometimes emoji or accented letters. */
private fun Random.codePointString(): String = when (nextInt(10)) {
    0 -> EMOJI.random(this)
    1 -> listOf("é", "Ü", "ñ", "Ø").random(this)
    2, 3 -> DIGITS[nextInt(DIGITS.length)].toString()
    else -> LETTERS[nextInt(LETTERS.length)].toString()
}

/**
 * A name whose trimmed code-point length is exactly [length]. The first and last code points are
 * non-whitespace; interior spaces are allowed and count toward the length.
 */
private fun Random.nameOfLength(length: Int): String {
    if (length <= 0) return ""
    val sb = StringBuilder()
    for (i in 0 until length) {
        val interior = i in 1 until length - 1
        if (interior && nextInt(8) == 0) sb.append(' ') else sb.append(codePointString())
    }
    return sb.toString()
}

/** Optionally wraps [s] in leading and/or trailing whitespace. Trimmed content is unchanged. */
private fun Random.maybePad(s: String): String {
    if (nextInt(3) != 0) return s
    val lead = if (nextBoolean()) PADDING.random(this) else ""
    val trail = if (nextBoolean()) PADDING.random(this) else ""
    return lead + s + trail
}

/** Picks a length biased to the boundaries 0, 1, [max], [max]+1, otherwise uniform in 0..max+1. */
private fun Random.boundaryLength(max: Int): Int = when (nextInt(8)) {
    0 -> 0
    1 -> 1
    2 -> max
    3 -> max + 1
    else -> nextInt(0, max + 2)
}

/** A raw (possibly invalid) name: boundary-biased trimmed length, optional padding. */
private fun Random.rawName(max: Int): String = maybePad(nameOfLength(boundaryLength(max)))

/** A different spelling of [s] with the same normalized form: random case flips plus padding. */
private fun Random.caseVariant(s: String): String {
    val varied = s.map { c -> if (nextBoolean()) c.uppercaseChar() else c.lowercaseChar() }.joinToString("")
    // uppercaseChar/lowercaseChar can map a few letters (e.g. ß) differently from lowercase(ROOT);
    // fall back to the original if the variant does not normalize to the same key.
    val candidate = if (NameRules.normalize(varied) == NameRules.normalize(s)) varied else s
    return maybePad(candidate)
}

/**
 * Raw names with sizes biased to 0, 1, [maxCount], [maxCount]+1, and with case-insensitive
 * duplicates injected about a third of the time.
 */
private fun Random.rawNameList(maxCount: Int, nameMax: Int): List<String> {
    val count = when (nextInt(8)) {
        0 -> 0
        1 -> 1
        2 -> maxCount
        3 -> maxCount + 1
        else -> nextInt(0, maxCount + 2)
    }
    val names = MutableList(count) { rawName(nameMax) }
    if (names.isNotEmpty() && nextInt(3) == 0) {
        val injections = nextInt(1, 3)
        repeat(injections) {
            val source = names.random(this)
            names.add(nextInt(names.size + 1), caseVariant(source))
        }
    }
    return names
}

/**
 * [count] names, each 1..[nameMax] trimmed code points, with pairwise distinct normalized forms.
 * Boundary lengths 1 and [nameMax] are favored. May be padded, since validators trim.
 */
private fun Random.uniqueValidNames(count: Int, nameMax: Int, pad: Boolean): List<String> {
    val seen = HashSet<String>()
    val out = ArrayList<String>(count)
    while (out.size < count) {
        val len = when (nextInt(6)) {
            0 -> 1
            1 -> nameMax
            else -> nextInt(1, nameMax + 1)
        }
        val name = nameOfLength(len)
        if (seen.add(NameRules.normalize(name))) out.add(if (pad) maybePad(name) else name)
    }
    return out
}

// ---------------------------------------------------------------------------------------------
// Profiles
// ---------------------------------------------------------------------------------------------

private fun Random.roundCountText(): String = when (nextInt(10)) {
    0 -> "0"
    1 -> "21"
    2 -> ""
    3 -> listOf(" ", "\t").random(this)
    4 -> listOf("abc", "1.5", "-3", "2e1", "１０", "999999999999").random(this)
    5 -> " ${nextInt(1, 21)} "
    6 -> listOf("1", "20").random(this)
    else -> nextInt(1, 21).toString()
}

/**
 * Raw [ProfileDraft]s for validator tests: boundary name lengths (0/1/50/51), category name
 * lengths (0/1/40/41), category counts (0/1/30/31), whitespace padding, mixed case, emoji,
 * injected case-insensitive duplicates, either [RoundMode], and Round_Count text that is valid,
 * out of range, blank, or not an integer.
 */
fun Arb.Companion.profileDraft(): Arb<ProfileDraft> = arbitrary { rs: RandomSource ->
    val r = rs.random
    ProfileDraft(
        name = r.rawName(Limits.PROFILE_NAME_MAX),
        categoryNames = r.rawNameList(Limits.CATEGORIES_MAX, Limits.CATEGORY_NAME_MAX),
        roundMode = RoundMode.entries.random(r),
        roundCountText = r.roundCountText(),
        winRule = WinRule.entries.random(r),
    )
}

/**
 * Valid [GameProfile]s: trimmed name of 1..50 code points, 1..30 categories with unique
 * normalized trimmed names of 1..40 code points and distinct [CategoryId]s, Round_Count in 1..20
 * iff ROUND_BASED, and either [WinRule]. Names are stored trimmed, as a saved profile is.
 *
 * @param withId when false, [GameProfile.id] is null (an unsaved profile).
 */
fun Arb.Companion.validProfile(withId: Boolean = true): Arb<GameProfile> = arbitrary { rs: RandomSource ->
    val r = rs.random
    val categoryCount = when (r.nextInt(6)) {
        0 -> 1
        1 -> Limits.CATEGORIES_MAX
        else -> r.nextInt(1, Limits.CATEGORIES_MAX + 1)
    }
    val categoryNames = r.uniqueValidNames(categoryCount, Limits.CATEGORY_NAME_MAX, pad = false)
    val firstCategoryId = r.nextLong(1, 1_000_000)
    val roundMode = RoundMode.entries.random(r)
    GameProfile(
        id = if (withId) ProfileId(r.nextLong(1, Long.MAX_VALUE)) else null,
        name = r.uniqueValidNames(1, Limits.PROFILE_NAME_MAX, pad = false).single(),
        categories = categoryNames.mapIndexed { i, n -> ScoringCategory(CategoryId(firstCategoryId + i), n) },
        roundMode = roundMode,
        roundCount = if (roundMode == RoundMode.ROUND_BASED) r.nextInt(1, Limits.ROUND_COUNT_MAX + 1) else null,
        winRule = WinRule.entries.random(r),
    )
}

// ---------------------------------------------------------------------------------------------
// Players
// ---------------------------------------------------------------------------------------------

/**
 * Raw player name lists for validator tests: sizes biased to 0/1/12/13, name lengths to
 * 0/1/30/31, whitespace padding, mixed case, emoji, and injected case-insensitive duplicates.
 */
fun Arb.Companion.playerNames(): Arb<List<String>> = arbitrary { rs: RandomSource ->
    rs.random.rawNameList(Limits.PLAYERS_MAX, Limits.PLAYER_NAME_MAX)
}

/**
 * Valid player name lists: 1..12 names, each 1..30 trimmed code points, pairwise distinct after
 * normalization. Names may carry surrounding whitespace, which SessionFactory must trim.
 */
fun Arb.Companion.validPlayerNames(): Arb<List<String>> = arbitrary { rs: RandomSource ->
    val r = rs.random
    val count = when (r.nextInt(6)) {
        0 -> 1
        1 -> Limits.PLAYERS_MAX
        else -> r.nextInt(1, Limits.PLAYERS_MAX + 1)
    }
    r.uniqueValidNames(count, Limits.PLAYER_NAME_MAX, pad = true)
}

// ---------------------------------------------------------------------------------------------
// Sessions
// ---------------------------------------------------------------------------------------------

private fun Random.scoreValue(): Int? = when (nextInt(10)) {
    0, 1 -> null
    2 -> 0
    3 -> Limits.SCORE_MAX
    4 -> Limits.SCORE_MIN
    5, 6 -> nextInt(-20, 21)
    else -> nextInt(Limits.SCORE_MIN, Limits.SCORE_MAX + 1)
}

/**
 * [GameSession]s with 1..12 players, 1..30 categories, either Round_Mode, Round_Count 1..20
 * (null for single-tally), and a complete `scores` map for players × categories × rounds with
 * values mixing null, 0, ±9999, small values, and random values in −9999..9999.
 *
 * Sizes are biased small (most sessions have at most 6 × 6 × 5 cells) so 1000-iteration runs stay
 * fast; about one in ten sessions uses the full ranges, and the 12 × 30 × 20 maximum appears too.
 *
 * Either [WinRule].
 *
 * @param tieBiased when true, the best-placed player's entries (per the session's [WinRule]) are
 * copied to one or more other players, so at least two players share the best total (when there
 * are 2+ players).
 */
fun Arb.Companion.gameSession(tieBiased: Boolean = false): Arb<GameSession> = arbitrary { rs: RandomSource ->
    val r = rs.random
    val roundMode = RoundMode.entries.random(r)
    val (playerCount, categoryCount, roundCount) = when (r.nextInt(20)) {
        0 -> Triple(Limits.PLAYERS_MAX, Limits.CATEGORIES_MAX, Limits.ROUND_COUNT_MAX)
        1 -> Triple(1, 1, 1)
        2, 3 -> Triple(
            r.nextInt(1, Limits.PLAYERS_MAX + 1),
            r.nextInt(1, Limits.CATEGORIES_MAX + 1),
            r.nextInt(1, Limits.ROUND_COUNT_MAX + 1),
        )
        else -> Triple(r.nextInt(1, 7), r.nextInt(1, 7), r.nextInt(1, 6))
    }
    val effectiveRoundCount = if (roundMode == RoundMode.ROUND_BASED) roundCount else null
    val rounds = 1..(effectiveRoundCount ?: 1)

    val firstPlayerId = r.nextLong(1, 1_000_000)
    val players = r.uniqueValidNames(playerCount, Limits.PLAYER_NAME_MAX, pad = false)
        .mapIndexed { i, n -> Player(PlayerId(firstPlayerId + i), n) }
    val firstCategoryId = r.nextLong(1, 1_000_000)
    val categories = r.uniqueValidNames(categoryCount, Limits.CATEGORY_NAME_MAX, pad = false)
        .mapIndexed { i, n -> ScoringCategory(CategoryId(firstCategoryId + i), n) }

    val scores = LinkedHashMap<ScoreKey, Int?>()
    for (p in players) for (c in categories) for (round in rounds) {
        scores[ScoreKey(p.id, c.id, round)] = r.scoreValue()
    }

    val winRule = WinRule.entries.random(r)

    if (tieBiased && players.size >= 2) {
        val totals = players.associate { p ->
            p.id to scores.entries.filter { it.key.playerId == p.id }.sumOf { it.value ?: 0 }
        }
        // The best-placed player under this session's rule.
        val top = players.minWithOrNull(compareBy(winRule.totalComparator) { totals.getValue(it.id) })!!
        val others = players.filter { it.id != top.id }.shuffled(r)
        val copies = others.take(r.nextInt(1, others.size + 1))
        for (p in copies) for (c in categories) for (round in rounds) {
            scores[ScoreKey(p.id, c.id, round)] = scores[ScoreKey(top.id, c.id, round)]
        }
    }

    GameSession(
        id = SessionId(r.nextLong(1, Long.MAX_VALUE)),
        sourceProfileId = if (r.nextBoolean()) ProfileId(r.nextLong(1, Long.MAX_VALUE)) else null,
        gameName = r.uniqueValidNames(1, Limits.PROFILE_NAME_MAX, pad = false).single(),
        categories = categories,
        roundMode = roundMode,
        roundCount = effectiveRoundCount,
        winRule = winRule,
        players = players,
        scores = scores,
        status = SessionStatus.entries.random(r),
        // Millisecond precision, matching what Room stores (created_at_epoch_ms).
        createdAt = Instant.ofEpochMilli(r.nextLong(0, 4_102_444_800_000)),
    )
}

// ---------------------------------------------------------------------------------------------
// Score text
// ---------------------------------------------------------------------------------------------

private fun Random.validScoreText(): String {
    val v = when (nextInt(6)) {
        0 -> Limits.SCORE_MAX
        1 -> Limits.SCORE_MIN
        2 -> 0
        else -> nextInt(Limits.SCORE_MIN, Limits.SCORE_MAX + 1)
    }
    val sign = when {
        v < 0 -> "-"
        nextInt(4) == 0 -> "+"
        v == 0 && nextInt(6) == 0 -> "-" // "-0" is a valid integer
        else -> ""
    }
    val zeros = "0".repeat(if (nextInt(4) == 0) nextInt(1, 5) else 0)
    return maybePad(sign + zeros + kotlin.math.abs(v).toString())
}

private fun Random.outOfRangeScoreText(): String {
    val sign = listOf("", "-", "+").random(this)
    val digits = when (nextInt(4)) {
        0 -> (Limits.SCORE_MAX + 1 + nextInt(0, 90_000)).toString() // 10000..99999
        1 -> nextLong(100_000, Long.MAX_VALUE).toString()
        else -> {
            // Very long digit strings, well past Int and Long range.
            val len = nextInt(5, 41)
            (1..9).random(this).toString() + (1 until len).map { DIGITS[nextInt(10)] }.joinToString("")
        }
    }
    val zeros = if (nextInt(4) == 0) "000" else ""
    return maybePad(sign + zeros + digits)
}

private val PARTIAL_SCORE_TEXT = listOf("-", "+", "+-", "-+", "--1", "++1", "- 1", "+ ")
private val BLANK_SCORE_TEXT = listOf("", " ", "  ", "\t", "\n", " \t ")
private val JUNK_SCORE_TEXT = listOf(
    "1.5", "-0.0", "abc", "1e3", "12a", "a12", "1 2", "0x10", "1,000", "−5", "١٢", "１２", "NaN",
    "∞", "🎲", "5-", "3+",
)

/**
 * Strings for `ScoreInput.parse`: valid integers in −9999..9999 (optional whitespace, leading
 * zeros, leading '+'), out-of-range integers including very long digit strings, partial input
 * such as "-" or "+", blanks, and non-integer junk.
 */
fun Arb.Companion.scoreText(): Arb<String> = arbitrary { rs: RandomSource ->
    val r = rs.random
    when (r.nextInt(10)) {
        0, 1, 2, 3 -> r.validScoreText()
        4, 5 -> r.outOfRangeScoreText()
        6 -> PARTIAL_SCORE_TEXT.random(r)
        7 -> BLANK_SCORE_TEXT.random(r)
        else -> JUNK_SCORE_TEXT.random(r)
    }
}
