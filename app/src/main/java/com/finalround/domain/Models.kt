package com.finalround.domain

import java.time.Instant

@JvmInline value class ProfileId(val value: Long)

@JvmInline value class SessionId(val value: Long)

@JvmInline value class CategoryId(val value: Long)

@JvmInline value class PlayerId(val value: Long)

enum class RoundMode { SINGLE_TALLY, ROUND_BASED }

enum class SessionStatus { IN_PROGRESS, FINISHED }

/** A named source of points. List order is display order. */
data class ScoringCategory(val id: CategoryId, val name: String)

/** A reusable game template. */
data class GameProfile(
    /** Null before the first save. */
    val id: ProfileId?,
    val name: String,
    /** Ordered. */
    val categories: List<ScoringCategory>,
    val roundMode: RoundMode,
    /** Non-null iff [roundMode] is [RoundMode.ROUND_BASED]. */
    val roundCount: Int?,
    val winRule: WinRule = WinRule.HIGHEST_WINS,
)

/** Raw profile form input. May be invalid. */
data class ProfileDraft(
    val name: String,
    val categoryNames: List<String>,
    val roundMode: RoundMode,
    val roundCountText: String,
    val winRule: WinRule = WinRule.HIGHEST_WINS,
)

/** A participant. List order is entry order. */
data class Player(val id: PlayerId, val name: String)

/** Identifies one Score_Entry. Single-tally sessions use round 1. */
data class ScoreKey(val playerId: PlayerId, val categoryId: CategoryId, val round: Int)

/**
 * A persisted Game_Session.
 *
 * Invariant: [scores] keys equal players × categories × [rounds] exactly. A null value means empty.
 */
data class GameSession(
    val id: SessionId,
    /** Informational; null if the source profile was deleted. */
    val sourceProfileId: ProfileId?,
    val gameName: String,
    /** Snapshot, ordered, session-scoped ids. */
    val categories: List<ScoringCategory>,
    val roundMode: RoundMode,
    val roundCount: Int?,
    val winRule: WinRule,
    /** Ordered. */
    val players: List<Player>,
    val scores: Map<ScoreKey, Int?>,
    val status: SessionStatus,
    val createdAt: Instant,
    /** Optional user-given name for this play-through, trimmed; null when not named. */
    val sessionName: String? = null,
) {
    val rounds: IntRange get() = 1..(roundCount ?: 1)

    /** What to show as this session's title: its own name, else the game name. */
    val title: String get() = sessionName ?: gameName
}

/**
 * Identifies one Score_Entry of a [NewSession] by position, since players and categories
 * have no database ids yet.
 */
data class NewScoreKey(val playerIndex: Int, val categoryIndex: Int, val round: Int)

/**
 * An unsaved Game_Session produced by SessionFactory and passed to SessionRepository.create,
 * which assigns ids and maps [NewScoreKey] indices to the created player and category rows.
 *
 * Invariant: [scores] keys equal playerNames.indices × categoryNames.indices × [rounds] exactly.
 */
data class NewSession(
    val sourceProfileId: ProfileId?,
    val gameName: String,
    /** Ordered. */
    val categoryNames: List<String>,
    val roundMode: RoundMode,
    val roundCount: Int?,
    val winRule: WinRule,
    /** Ordered, trimmed. */
    val playerNames: List<String>,
    val scores: Map<NewScoreKey, Int?>,
    val status: SessionStatus = SessionStatus.IN_PROGRESS,
    val createdAt: Instant,
    /** Optional user-given name, trimmed; null when not named. */
    val sessionName: String? = null,
) {
    val rounds: IntRange get() = 1..(roundCount ?: 1)
}

/** Row data for the profile list. */
data class ProfileSummary(
    val id: ProfileId,
    val name: String,
)

/** Row data for the session list. */
data class SessionSummary(
    val id: SessionId,
    val gameName: String,
    /** Ordered. */
    val playerNames: List<String>,
    val createdAt: Instant,
    val status: SessionStatus,
    /** Optional user-given name; null when not named. */
    val sessionName: String? = null,
    /** Profile the session was started from; null if that profile was deleted. */
    val sourceProfileId: ProfileId? = null,
) {
    /** What to show as this session's title: its own name, else the game name. */
    val title: String get() = sessionName ?: gameName
}
