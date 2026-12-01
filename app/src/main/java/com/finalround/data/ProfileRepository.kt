package com.finalround.data

import androidx.room.withTransaction
import com.finalround.data.db.FinalRoundDatabase
import com.finalround.data.mapper.toCategoryEntities
import com.finalround.data.mapper.toDomain
import com.finalround.data.mapper.toEntity
import com.finalround.domain.GameProfile
import com.finalround.domain.ProfileId
import com.finalround.domain.ProfileSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Profile_Store. Functions throw on SQLite failure; ViewModels catch and surface the error.
 */
interface ProfileRepository {
    /** Unsorted summaries; callers sort with Sorting.profilesByName (Req 2.1). */
    fun observeProfiles(): Flow<List<ProfileSummary>>

    suspend fun get(id: ProfileId): GameProfile?

    /**
     * Inserts the profile (null id) or replaces it (non-null id), including its ordered
     * categories, in one transaction (Req 1.9, 2.3). Returns the profile's id.
     */
    suspend fun save(profile: GameProfile): ProfileId

    /** Deletes the profile and its categories. Sessions are untouched (Req 2.6, 2.7). */
    suspend fun delete(id: ProfileId)
}

class RoomProfileRepository(private val db: FinalRoundDatabase) : ProfileRepository {
    private val dao = db.profileDao()

    override fun observeProfiles(): Flow<List<ProfileSummary>> =
        dao.observeSummaries().map { rows -> rows.map { it.toDomain() } }

    override suspend fun get(id: ProfileId): GameProfile? =
        dao.getWithCategories(id.value)?.toDomain()

    override suspend fun save(profile: GameProfile): ProfileId = db.withTransaction {
        val entity = profile.toEntity()
        val profileId = if (profile.id == null) {
            dao.insertProfile(entity)
        } else {
            // Upsert: if the row was deleted meanwhile, recreate it under the same id.
            if (dao.updateProfile(entity) == 0) dao.insertProfile(entity)
            entity.id
        }
        // Delete first: the (profile_id, position) unique index would reject overlapping rows.
        // Sessions reference session_categories, never profile_categories, so this cannot
        // affect existing sessions (Req 2.4).
        dao.deleteCategories(profileId)
        dao.insertCategories(profile.toCategoryEntities(profileId))
        ProfileId(profileId)
    }

    override suspend fun delete(id: ProfileId) {
        dao.deleteProfile(id.value)
    }
}
