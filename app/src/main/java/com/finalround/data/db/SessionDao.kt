package com.finalround.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.finalround.domain.SessionStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    /** Unsorted; the UI sorts with Sorting.sessionsNewestFirst. */
    @Transaction
    @Query("SELECT id, source_profile_id, game_name, status, created_at_epoch_ms, session_name FROM sessions")
    fun observeSummaries(): Flow<List<SessionSummaryRow>>

    @Transaction
    @Query("SELECT * FROM sessions WHERE id = :id")
    fun observeWithChildren(id: Long): Flow<SessionWithChildren?>

    @Transaction
    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun getWithChildren(id: Long): SessionWithChildren?

    @Query("SELECT status FROM sessions WHERE id = :id")
    suspend fun getStatus(id: Long): SessionStatus?

    /** Returns the new row id. */
    @Insert
    suspend fun insertSession(session: SessionEntity): Long

    /** Returns new row ids in input order. */
    @Insert
    suspend fun insertCategories(categories: List<SessionCategoryEntity>): List<Long>

    /** Returns new row ids in input order. */
    @Insert
    suspend fun insertPlayers(players: List<SessionPlayerEntity>): List<Long>

    @Insert
    suspend fun insertScoreEntries(entries: List<ScoreEntryEntity>)

    /** Single-row update. Returns the number of rows changed (0 if the entry does not exist). */
    @Query(
        "UPDATE score_entries SET value = :value " +
            "WHERE session_id = :sessionId AND player_id = :playerId " +
            "AND category_id = :categoryId AND round = :round",
    )
    suspend fun updateScore(sessionId: Long, playerId: Long, categoryId: Long, round: Int, value: Int?): Int

    @Query("UPDATE sessions SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: SessionStatus): Int

    /** Children cascade; app_state.last_open_session_id is set to NULL. */
    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteSession(id: Long): Int
}
