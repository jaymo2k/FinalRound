package com.finalround.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.finalround.domain.RoundMode
import com.finalround.domain.SessionStatus
import com.finalround.domain.WinRule

/** A saved Game_Profile. Categories live in [ProfileCategoryEntity]. */
@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "round_mode") val roundMode: RoundMode,
    /** Non-null iff [roundMode] is ROUND_BASED. */
    @ColumnInfo(name = "round_count") val roundCount: Int?,
    @ColumnInfo(name = "win_rule") val winRule: WinRule,
)

/** One Scoring_Category of a profile. [position] is the 0-based display order. */
@Entity(
    tableName = "profile_categories",
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profile_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["profile_id", "position"], unique = true)],
)
data class ProfileCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "profile_id") val profileId: Long,
    val position: Int,
    val name: String,
)

/**
 * A Game_Session. Name, Round_Mode, Round_Count, and win rule are snapshots of the profile.
 * [sourceProfileId] is set to null when the profile is deleted (Req 2.7).
 */
@Entity(
    tableName = "sessions",
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["source_profile_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["source_profile_id"]),
        Index(value = ["created_at_epoch_ms"]),
    ],
)
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "source_profile_id") val sourceProfileId: Long?,
    @ColumnInfo(name = "game_name") val gameName: String,
    @ColumnInfo(name = "round_mode") val roundMode: RoundMode,
    @ColumnInfo(name = "round_count") val roundCount: Int?,
    @ColumnInfo(name = "win_rule") val winRule: WinRule,
    val status: SessionStatus,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
    /** Optional user-given session name (added in schema v2). */
    @ColumnInfo(name = "session_name") val sessionName: String? = null,
)

/** Snapshot of one Scoring_Category for a session. Session-scoped id. */
@Entity(
    tableName = "session_categories",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["session_id", "position"], unique = true)],
)
data class SessionCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "session_id") val sessionId: Long,
    val position: Int,
    val name: String,
)

/** One Player of a session. [position] is the 0-based entry order. */
@Entity(
    tableName = "session_players",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["session_id", "position"], unique = true)],
)
data class SessionPlayerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "session_id") val sessionId: Long,
    val position: Int,
    val name: String,
)

/** One Score_Entry. [value] null means empty. Single-tally sessions use round 1. */
@Entity(
    tableName = "score_entries",
    primaryKeys = ["player_id", "category_id", "round"],
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = SessionPlayerEntity::class,
            parentColumns = ["id"],
            childColumns = ["player_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = SessionCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["session_id"]),
        Index(value = ["player_id"]),
        Index(value = ["category_id"]),
    ],
)
data class ScoreEntryEntity(
    @ColumnInfo(name = "session_id") val sessionId: Long,
    @ColumnInfo(name = "player_id") val playerId: Long,
    @ColumnInfo(name = "category_id") val categoryId: Long,
    val round: Int,
    val value: Int?,
)

/** Single-row app state (id is always [SINGLETON_ID]). */
@Entity(
    tableName = "app_state",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["last_open_session_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index(value = ["last_open_session_id"])],
)
data class AppStateEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    @ColumnInfo(name = "last_open_session_id") val lastOpenSessionId: Long?,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
