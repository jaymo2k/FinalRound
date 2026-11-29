package com.finalround.fakes

import com.finalround.data.SessionRepository
import com.finalround.domain.CategoryId
import com.finalround.domain.GameSession
import com.finalround.domain.NewSession
import com.finalround.domain.Player
import com.finalround.domain.PlayerId
import com.finalround.domain.ScoreKey
import com.finalround.domain.ScoringCategory
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import com.finalround.domain.SessionSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * In-memory [SessionRepository] (Session_Store). Mirrors the Room contract: `create` assigns
 * session, player, and category ids and maps every [NewSession] entry to a [ScoreKey];
 * `setScore`/`setStatus` throw [NoSuchElementException] for a missing session or key;
 * `delete` of a missing session is a no-op.
 *
 * Every write call is recorded *before* [failWrites] is checked, so tests can assert that a
 * write was attempted immediately and that Retry re-sends it (Req 6.1, 6.6).
 */
class FakeSessionRepository(initial: List<GameSession> = emptyList()) : SessionRepository {

    data class SetScoreCall(val id: SessionId, val key: ScoreKey, val value: Int?)
    data class SetStatusCall(val id: SessionId, val status: SessionStatus)

    /** When true, every write (create, setScore, setStatus, delete) throws [FakeStoreException]. */
    @Volatile var failWrites: Boolean = false

    private val state = MutableStateFlow<Map<SessionId, GameSession>>(emptyMap())
    private var nextSessionId = 1L
    private var nextChildId = 1L

    private val _createCalls = mutableListOf<NewSession>()
    private val _setScoreCalls = mutableListOf<SetScoreCall>()
    private val _setStatusCalls = mutableListOf<SetStatusCall>()
    private val _deleteCalls = mutableListOf<SessionId>()

    val createCalls: List<NewSession> get() = synchronized(this) { _createCalls.toList() }
    val setScoreCalls: List<SetScoreCall> get() = synchronized(this) { _setScoreCalls.toList() }
    val setStatusCalls: List<SetStatusCall> get() = synchronized(this) { _setStatusCalls.toList() }
    val deleteCalls: List<SessionId> get() = synchronized(this) { _deleteCalls.toList() }

    /** Current stored sessions, keyed by id. */
    val sessions: Map<SessionId, GameSession> get() = state.value

    init {
        initial.forEach { seed(it) }
    }

    /** Stores a fully built session directly (not recorded as a call). */
    fun seed(session: GameSession): GameSession = synchronized(this) {
        nextSessionId = maxOf(nextSessionId, session.id.value + 1)
        val maxChild = (session.players.map { it.id.value } + session.categories.map { it.id.value }).maxOrNull() ?: 0L
        nextChildId = maxOf(nextChildId, maxChild + 1)
        state.update { it + (session.id to session) }
        session
    }

    override fun observeSessions(): Flow<List<SessionSummary>> = state.map { map ->
        map.values.map { s ->
            SessionSummary(
                id = s.id,
                gameName = s.gameName,
                sessionName = s.sessionName,
                sourceProfileId = s.sourceProfileId,
                playerNames = s.players.map { it.name },
                createdAt = s.createdAt,
                status = s.status,
            )
        }
    }

    override fun observeSession(id: SessionId): Flow<GameSession?> =
        state.map { it[id] }.distinctUntilChanged()

    override suspend fun get(id: SessionId): GameSession? = state.value[id]

    override suspend fun create(session: NewSession): SessionId = synchronized(this) {
        _createCalls += session
        if (failWrites) throw FakeStoreException()
        val id = SessionId(nextSessionId++)
        val categories = session.categoryNames.map { ScoringCategory(CategoryId(nextChildId++), it) }
        val players = session.playerNames.map { Player(PlayerId(nextChildId++), it) }
        val scores = session.scores.mapKeys { (k, _) ->
            ScoreKey(players[k.playerIndex].id, categories[k.categoryIndex].id, k.round)
        }
        val stored = GameSession(
            id = id,
            sourceProfileId = session.sourceProfileId,
            gameName = session.gameName,
            sessionName = session.sessionName,
            categories = categories,
            roundMode = session.roundMode,
            roundCount = session.roundCount,
            winRule = session.winRule,
            players = players,
            scores = scores,
            status = session.status,
            createdAt = session.createdAt,
        )
        state.update { it + (id to stored) }
        id
    }

    override suspend fun setScore(id: SessionId, key: ScoreKey, value: Int?) = synchronized(this) {
        _setScoreCalls += SetScoreCall(id, key, value)
        if (failWrites) throw FakeStoreException()
        val session = state.value[id] ?: throw NoSuchElementException("No session ${id.value}")
        if (key !in session.scores) throw NoSuchElementException("No score entry $key in session ${id.value}")
        state.update { it + (id to session.copy(scores = session.scores + (key to value))) }
    }

    override suspend fun setStatus(id: SessionId, status: SessionStatus) = synchronized(this) {
        _setStatusCalls += SetStatusCall(id, status)
        if (failWrites) throw FakeStoreException()
        val session = state.value[id] ?: throw NoSuchElementException("No session ${id.value}")
        state.update { it + (id to session.copy(status = status)) }
    }

    override suspend fun delete(id: SessionId) = synchronized(this) {
        _deleteCalls += id
        if (failWrites) throw FakeStoreException()
        state.update { it - id }
    }
}
