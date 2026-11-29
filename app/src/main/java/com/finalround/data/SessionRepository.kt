package com.finalround.data

import androidx.room.withTransaction
import com.finalround.data.db.FinalRoundDatabase
import com.finalround.data.mapper.toCategoryEntities
import com.finalround.data.mapper.toDomain
import com.finalround.data.mapper.toPlayerEntities
import com.finalround.data.mapper.toScoreEntryEntities
import com.finalround.data.mapper.toSessionEntity
import com.finalround.domain.GameSession
import com.finalround.domain.NewSession
import com.finalround.domain.ScoreKey
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import com.finalround.domain.SessionSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Session_Store. Functions throw on SQLite failure; ViewModels catch and surface the error (Req 6.6).
 */
interface SessionRepository {
    /** Unsorted; the UI sorts with Sorting.sessionsNewestFirst (Req 7.1). */
    fun observeSessions(): Flow<List<SessionSummary>>

    /** Emits null when the session does not exist (or was deleted). */
    fun observeSession(id: SessionId): Flow<GameSession?>

    suspend fun get(id: SessionId): GameSession?

    /** Inserts the session, its categories, players, and every empty entry in one transaction (Req 3.5). */
    suspend fun create(session: NewSession): SessionId

    /**
     * Single-row UPDATE of one Score_Entry (Req 6.1). `null` clears the entry.
     * @throws NoSuchElementException if the session or score key does not exist.
     */
    suspend fun setScore(id: SessionId, key: ScoreKey, value: Int?)

    /**
     * Sets the session status (Req 8.4, 8.9).
     * @throws NoSuchElementException if the session does not exist.
     */
    suspend fun setStatus(id: SessionId, status: SessionStatus)

    /** Deletes the session; its children cascade (Req 7.5). Deleting a missing session is a no-op. */
    suspend fun delete(id: SessionId)
}

class RoomSessionRepository(private val db: FinalRoundDatabase) : SessionRepository {
    private val dao = db.sessionDao()

    override fun observeSessions(): Flow<List<SessionSummary>> =
        dao.observeSummaries().map { rows -> rows.map { it.toDomain() } }

    override fun observeSession(id: SessionId): Flow<GameSession?> =
        dao.observeWithChildren(id.value).map { it?.toDomain() }

    override suspend fun get(id: SessionId): GameSession? = dao.getWithChildren(id.value)?.toDomain()

    override suspend fun create(session: NewSession): SessionId = db.withTransaction {
        val sessionId = dao.insertSession(session.toSessionEntity())
        val categoryIds = dao.insertCategories(session.toCategoryEntities(sessionId))
        val playerIds = dao.insertPlayers(session.toPlayerEntities(sessionId))
        dao.insertScoreEntries(session.toScoreEntryEntities(sessionId, playerIds, categoryIds))
        SessionId(sessionId)
    }

    override suspend fun setScore(id: SessionId, key: ScoreKey, value: Int?) {
        val changed = dao.updateScore(
            sessionId = id.value,
            playerId = key.playerId.value,
            categoryId = key.categoryId.value,
            round = key.round,
            value = value,
        )
        if (changed == 0) throw NoSuchElementException("No score entry $key in session ${id.value}")
    }

    override suspend fun setStatus(id: SessionId, status: SessionStatus) {
        val changed = dao.updateStatus(id.value, status)
        if (changed == 0) throw NoSuchElementException("No session ${id.value}")
    }

    override suspend fun delete(id: SessionId) {
        dao.deleteSession(id.value)
    }
}
