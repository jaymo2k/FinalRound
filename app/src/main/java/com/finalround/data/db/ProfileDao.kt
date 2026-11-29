package com.finalround.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    /** Unsorted; the UI sorts with a locale Collator (Sorting.profilesByName). */
    @Query("SELECT id, name FROM profiles")
    fun observeSummaries(): Flow<List<ProfileSummaryRow>>

    @Transaction
    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun getWithCategories(id: Long): ProfileWithCategories?

    @Query("SELECT * FROM profile_categories WHERE profile_id = :profileId ORDER BY position")
    suspend fun getCategories(profileId: Long): List<ProfileCategoryEntity>

    /** Returns the new row id. */
    @Insert
    suspend fun insertProfile(profile: ProfileEntity): Long

    /** Returns the number of rows updated (0 if the profile no longer exists). */
    @Update
    suspend fun updateProfile(profile: ProfileEntity): Int

    @Insert
    suspend fun insertCategories(categories: List<ProfileCategoryEntity>): List<Long>

    @Query("DELETE FROM profile_categories WHERE profile_id = :profileId")
    suspend fun deleteCategories(profileId: Long): Int

    /** Categories cascade; sessions keep their snapshot with source_profile_id set to NULL. */
    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun deleteProfile(id: Long): Int
}
