package com.finalround.data

import androidx.room.withTransaction
import com.finalround.data.db.AppStateEntity
import com.finalround.data.db.FinalRoundDatabase
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus

/**
 * Persists the "last open session" marker so the Score_Entry_Screen can be reopened
 * after force-stop, removal from recents, or reboot (Req 6.3).
 */
interface AppStateRepository {
    /**
     * Returns the last open session id only if that session still exists and is
     * [SessionStatus.IN_PROGRESS]. Otherwise clears the marker and returns null.
     */
    suspend fun lastOpenSessionId(): SessionId?

    /** Sets the marker, or clears it when [id] is null. */
    suspend fun setLastOpenSession(id: SessionId?)
}

class RoomAppStateRepository(
    private val db: FinalRoundDatabase,
) : AppStateRepository {
    private val appStateDao = db.appStateDao()
    private val sessionDao = db.sessionDao()

    override suspend fun lastOpenSessionId(): SessionId? =
        // Read, check, and clear in one transaction so a concurrent write cannot slip in between.
        db.withTransaction {
            val storedId = appStateDao.get()?.lastOpenSessionId ?: return@withTransaction null
            if (sessionDao.getStatus(storedId) == SessionStatus.IN_PROGRESS) {
                SessionId(storedId)
            } else {
                // Missing or finished session: clear the stale marker.
                appStateDao.upsert(AppStateEntity(lastOpenSessionId = null))
                null
            }
        }

    override suspend fun setLastOpenSession(id: SessionId?) {
        appStateDao.upsert(AppStateEntity(lastOpenSessionId = id?.value))
    }
}
