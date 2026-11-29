package com.finalround.fakes

import com.finalround.data.ProfileRepository
import com.finalround.domain.CategoryId
import com.finalround.domain.GameProfile
import com.finalround.domain.ProfileId
import com.finalround.domain.ProfileSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * In-memory [ProfileRepository]. Mirrors the Room contract: `save` with a null id assigns a
 * new id, `save` with an id inserts or replaces, categories with id 0 get fresh ids.
 *
 * Every write call is recorded *before* [failWrites] is checked, so tests can assert on
 * attempted writes (including retries) as well as on the resulting state.
 */
class FakeProfileRepository(initial: List<GameProfile> = emptyList()) : ProfileRepository {

    /** When true, [save] and [delete] throw [FakeStoreException] without changing state. */
    @Volatile var failWrites: Boolean = false

    private val state = MutableStateFlow<Map<ProfileId, GameProfile>>(emptyMap())
    private var nextProfileId = 1L
    private var nextCategoryId = 1L

    private val _saveCalls = mutableListOf<GameProfile>()
    private val _deleteCalls = mutableListOf<ProfileId>()

    /** Arguments of every [save] call, in order. */
    val saveCalls: List<GameProfile> get() = synchronized(this) { _saveCalls.toList() }

    /** Arguments of every [delete] call, in order. */
    val deleteCalls: List<ProfileId> get() = synchronized(this) { _deleteCalls.toList() }

    /** Current stored profiles, keyed by id. */
    val profiles: Map<ProfileId, GameProfile> get() = state.value

    init {
        initial.forEach { seed(it) }
    }

    /** Stores [profile] directly (not recorded as a call). Returns the stored copy with ids. */
    fun seed(profile: GameProfile): GameProfile = synchronized(this) { store(profile) }

    override fun observeProfiles(): Flow<List<ProfileSummary>> =
        state.map { map -> map.values.map { ProfileSummary(it.id!!, it.name) } }

    override suspend fun get(id: ProfileId): GameProfile? = state.value[id]

    override suspend fun save(profile: GameProfile): ProfileId = synchronized(this) {
        _saveCalls += profile
        if (failWrites) throw FakeStoreException()
        store(profile).id!!
    }

    override suspend fun delete(id: ProfileId) = synchronized(this) {
        _deleteCalls += id
        if (failWrites) throw FakeStoreException()
        state.update { it - id }
    }

    private fun store(profile: GameProfile): GameProfile {
        val id = profile.id ?: ProfileId(nextProfileId++)
        nextProfileId = maxOf(nextProfileId, id.value + 1)
        val categories = profile.categories.map { c ->
            if (c.id.value == 0L) c.copy(id = CategoryId(nextCategoryId++))
            else c.also { nextCategoryId = maxOf(nextCategoryId, it.id.value + 1) }
        }
        val stored = profile.copy(id = id, categories = categories)
        state.update { it + (id to stored) }
        return stored
    }
}
