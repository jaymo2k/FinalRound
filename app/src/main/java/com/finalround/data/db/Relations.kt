package com.finalround.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Relation

/** Projection for the profile list. */
data class ProfileSummaryRow(
    val id: Long,
    val name: String,
)

/** A profile with its categories. Mappers sort [categories] by position. */
data class ProfileWithCategories(
    @Embedded val profile: ProfileEntity,
    @Relation(parentColumn = "id", entityColumn = "profile_id")
    val categories: List<ProfileCategoryEntity>,
)

/** A session with all children. Mappers sort categories and players by position. */
data class SessionWithChildren(
    @Embedded val session: SessionEntity,
    @Relation(parentColumn = "id", entityColumn = "session_id")
    val categories: List<SessionCategoryEntity>,
    @Relation(parentColumn = "id", entityColumn = "session_id")
    val players: List<SessionPlayerEntity>,
    @Relation(parentColumn = "id", entityColumn = "session_id")
    val scores: List<ScoreEntryEntity>,
)

/** Projection for the session list: session row plus players. */
data class SessionSummaryRow(
    val id: Long,
    @ColumnInfo(name = "source_profile_id") val sourceProfileId: Long?,
    @ColumnInfo(name = "game_name") val gameName: String,
    val status: com.finalround.domain.SessionStatus,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
    @ColumnInfo(name = "session_name") val sessionName: String?,
    @Relation(parentColumn = "id", entityColumn = "session_id")
    val players: List<SessionPlayerEntity>,
)
