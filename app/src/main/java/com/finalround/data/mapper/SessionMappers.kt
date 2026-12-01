package com.finalround.data.mapper

import com.finalround.data.db.ScoreEntryEntity
import com.finalround.data.db.SessionCategoryEntity
import com.finalround.data.db.SessionEntity
import com.finalround.data.db.SessionPlayerEntity
import com.finalround.data.db.SessionSummaryRow
import com.finalround.data.db.SessionWithChildren
import com.finalround.domain.CategoryId
import com.finalround.domain.GameSession
import com.finalround.domain.NewSession
import com.finalround.domain.Player
import com.finalround.domain.PlayerId
import com.finalround.domain.ProfileId
import com.finalround.domain.ScoreKey
import com.finalround.domain.ScoringCategory
import com.finalround.domain.SessionId
import com.finalround.domain.SessionSummary
import java.time.Instant

// ---- Entity -> domain ----

/**
 * Maps a session with all children. Categories and players are ordered by `position`
 * (Room relations are unordered). Every score row becomes one entry of the score map.
 */
fun SessionWithChildren.toDomain(): GameSession = GameSession(
    id = SessionId(session.id),
    sourceProfileId = session.sourceProfileId?.let(::ProfileId),
    gameName = session.gameName,
    categories = categories
        .sortedBy { it.position }
        .map { ScoringCategory(id = CategoryId(it.id), name = it.name) },
    roundMode = session.roundMode,
    roundCount = session.roundCount,
    winRule = session.winRule,
    players = players
        .sortedBy { it.position }
        .map { Player(id = PlayerId(it.id), name = it.name) },
    scores = scores.associate { ScoreKey(PlayerId(it.playerId), CategoryId(it.categoryId), it.round) to it.value },
    status = session.status,
    createdAt = Instant.ofEpochMilli(session.createdAtEpochMs),
    sessionName = session.sessionName,
)

/** Maps a session list row. Player names are ordered by `position`. */
fun SessionSummaryRow.toDomain(): SessionSummary = SessionSummary(
    id = SessionId(id),
    gameName = gameName,
    playerNames = players.sortedBy { it.position }.map { it.name },
    createdAt = Instant.ofEpochMilli(createdAtEpochMs),
    status = status,
    sessionName = sessionName,
    sourceProfileId = sourceProfileId?.let(::ProfileId),
)

// ---- Domain -> entity (insert path for SessionRepository.create) ----
//
// Insert order: session row, then categories and players (using the new session id), then
// score entries (using the ids Room returned for categories and players, in list order).

/** The session row with id 0 so Room assigns one. `createdAt` is stored at millisecond precision. */
fun NewSession.toSessionEntity(): SessionEntity = SessionEntity(
    sourceProfileId = sourceProfileId?.value,
    gameName = gameName,
    roundMode = roundMode,
    roundCount = roundCount,
    winRule = winRule,
    status = status,
    createdAtEpochMs = createdAt.toEpochMilli(),
    sessionName = sessionName,
)

/** Category rows with `position` from list order. */
fun NewSession.toCategoryEntities(sessionId: Long): List<SessionCategoryEntity> =
    categoryNames.mapIndexed { position, name ->
        SessionCategoryEntity(sessionId = sessionId, position = position, name = name)
    }

/** Player rows with `position` from list order. */
fun NewSession.toPlayerEntities(sessionId: Long): List<SessionPlayerEntity> =
    playerNames.mapIndexed { position, name ->
        SessionPlayerEntity(sessionId = sessionId, position = position, name = name)
    }

/**
 * Score rows, resolving each NewScoreKey's indices through the inserted row ids.
 *
 * @param playerIds ids of the inserted players, in [NewSession.playerNames] order.
 * @param categoryIds ids of the inserted categories, in [NewSession.categoryNames] order.
 */
fun NewSession.toScoreEntryEntities(
    sessionId: Long,
    playerIds: List<Long>,
    categoryIds: List<Long>,
): List<ScoreEntryEntity> {
    require(playerIds.size == playerNames.size) {
        "Expected ${playerNames.size} player ids, got ${playerIds.size}"
    }
    require(categoryIds.size == categoryNames.size) {
        "Expected ${categoryNames.size} category ids, got ${categoryIds.size}"
    }
    return scores.map { (key, value) ->
        ScoreEntryEntity(
            sessionId = sessionId,
            playerId = playerIds[key.playerIndex],
            categoryId = categoryIds[key.categoryIndex],
            round = key.round,
            value = value,
        )
    }
}
