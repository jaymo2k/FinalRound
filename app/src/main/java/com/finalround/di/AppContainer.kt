package com.finalround.di

import android.content.Context
import com.finalround.data.AppStateRepository
import com.finalround.data.ProfileRepository
import com.finalround.data.RoomAppStateRepository
import com.finalround.data.RoomProfileRepository
import com.finalround.data.RoomSessionRepository
import com.finalround.data.SessionRepository
import com.finalround.data.db.FinalRoundDatabase

/**
 * Manual dependency container. Holds the single [FinalRoundDatabase] and the repositories
 * built on top of it. Everything is created lazily on first use, so constructing the
 * container is cheap and does not open the database on the main thread.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: FinalRoundDatabase by lazy { FinalRoundDatabase.create(appContext) }

    val profileRepository: ProfileRepository by lazy { RoomProfileRepository(database) }
    val sessionRepository: SessionRepository by lazy { RoomSessionRepository(database) }
    val appStateRepository: AppStateRepository by lazy { RoomAppStateRepository(database) }
}
