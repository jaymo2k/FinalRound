package com.finalround.fakes

import com.finalround.data.AppStateRepository
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus

/**
 * In-memory [AppStateRepository].
 *
 * When [sessions] is given, [lastOpenSessionId] follows the Room contract: it returns the
 * marker only if that session exists and is IN_PROGRESS, and otherwise clears it. Without
 * [sessions], it returns the raw marker.
 */
class FakeAppStateRepository(
    initialMarker: SessionId? = null,
    private val sessions: FakeSessionRepository? = null,
) : AppStateRepository {

    /** Raw stored marker, bypassing the check-and-clear logic. */
    @Volatile var marker: SessionId? = initialMarker
        private set

    private val _setCalls = mutableListOf<SessionId?>()
    private var _lastOpenReads = 0

    /** Arguments of every [setLastOpenSession] call, in order (null = cleared). */
    val setCalls: List<SessionId?> get() = synchronized(this) { _setCalls.toList() }

    /** Number of [lastOpenSessionId] calls. */
    val lastOpenReads: Int get() = synchronized(this) { _lastOpenReads }

    override suspend fun lastOpenSessionId(): SessionId? = synchronized(this) {
        _lastOpenReads++
        val id = marker ?: return null
        if (sessions == null) return id
        if (sessions.sessions[id]?.status == SessionStatus.IN_PROGRESS) {
            id
        } else {
            marker = null
            null
        }
    }

    override suspend fun setLastOpenSession(id: SessionId?) = synchronized(this) {
        _setCalls += id
        marker = id
    }
}
