package com.finalround.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface AppStateDao {
    @Query("SELECT * FROM app_state WHERE id = ${AppStateEntity.SINGLETON_ID}")
    suspend fun get(): AppStateEntity?

    @Upsert
    suspend fun upsert(state: AppStateEntity)
}
