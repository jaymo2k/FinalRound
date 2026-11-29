package com.finalround.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.finalround.data.db.FinalRoundDatabase
import com.finalround.domain.CategoryId
import com.finalround.domain.GameProfile
import com.finalround.domain.ProfileId
import com.finalround.validProfile
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.random.Random
import kotlin.time.Duration.Companion.minutes

/**
 * Property 15: Profile store round trip with overwrite.
 *
 * Each iteration uses a fresh in-memory database. It saves an unrelated "other" profile, then a
 * non-empty sequence of valid profiles to the same id. The first save uses either a null id
 * (Room assigns one) or an explicit id that does not exist yet (the upsert-insert path). Later
 * saves reuse the id, as the edit form does, and keep a random subset of the stored category ids
 * (in shuffled positions) while the rest are new categories with id 0.
 *
 * Category ids are compared exactly for re-saved categories. New categories (id 0) must come
 * back with a non-zero id that is unique within the profile and not shared with the other profile.
 *
 * **Validates: Requirements 2.3, 6.5**
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ProfileRepositoryPropertyTest {

    private val config = PropTestConfig(iterations = 100)

    private fun newDb(): FinalRoundDatabase = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        FinalRoundDatabase::class.java,
    ).allowMainThreadQueries().build()

    /** Marks every category as new, so Room assigns its id. */
    private fun GameProfile.withNewCategories(): GameProfile =
        copy(categories = categories.map { it.copy(id = CategoryId(0)) })

    /**
     * Gives each category either one of [storedIds] (each used at most once, in random order)
     * or id 0 for a new category.
     */
    private fun GameProfile.withReusedIds(storedIds: List<CategoryId>, random: Random): GameProfile {
        val pool = storedIds.shuffled(random).toMutableList()
        return copy(
            categories = categories.map { c ->
                if (pool.isNotEmpty() && random.nextBoolean()) c.copy(id = pool.removeAt(0))
                else c.copy(id = CategoryId(0))
            },
        )
    }

    /** What [saved] should load back as, given the ids Room assigned to its new categories. */
    private fun expectedLoad(saved: GameProfile, id: ProfileId, loaded: GameProfile): GameProfile =
        saved.copy(
            id = id,
            categories = saved.categories.mapIndexed { i, c ->
                if (c.id.value == 0L) c.copy(id = loaded.categories.getOrNull(i)?.id ?: c.id) else c
            },
        )

    private fun assertCategoryIdsWellFormed(loaded: GameProfile, foreignIds: Collection<CategoryId>) {
        val ids = loaded.categories.map { it.id }
        ids shouldNotContain CategoryId(0)
        ids.toSet().size shouldBe ids.size
        foreignIds.forEach { ids shouldNotContain it }
    }

    // Feature: board-game-score-tracker, Property 15: Profile store round trip with overwrite
    @Test
    fun last_saved_profile_loads_back_equal_and_new_profiles_round_trip() = runTest(timeout = 5.minutes) {
        checkAll(
            config,
            Arb.validProfile(withId = false),
            Arb.list(Arb.validProfile(withId = false), 1..5),
            Arb.boolean(),
            Arb.long(),
        ) { otherGen, versionsGen, explicitId, seed ->
            val random = Random(seed)
            val db = newDb()
            try {
                val repo = RoomProfileRepository(db)

                // An unrelated profile saved under a new id round trips and is never disturbed.
                val other = otherGen.withNewCategories()
                val otherId = repo.save(other)
                val otherLoaded = repo.get(otherId).shouldNotBeNull()
                otherLoaded shouldBe expectedLoad(other, otherId, otherLoaded)
                assertCategoryIdsWellFormed(otherLoaded, emptyList())
                val otherCategoryIds = otherLoaded.categories.map { it.id }

                // First save of the sequence: null id, or an explicit id not yet in the table.
                val requestedId = if (explicitId) ProfileId(random.nextLong(1_000_000, Long.MAX_VALUE)) else null
                val first = versionsGen.first().withNewCategories().copy(id = requestedId)
                val id = repo.save(first)
                if (requestedId != null) id shouldBe requestedId
                var loaded = repo.get(id).shouldNotBeNull()
                loaded shouldBe expectedLoad(first, id, loaded)
                assertCategoryIdsWellFormed(loaded, otherCategoryIds)

                // Overwrites under the same id; each load equals the version just saved.
                var lastSaved = first
                for (next in versionsGen.drop(1)) {
                    lastSaved = next.copy(id = id).withReusedIds(loaded.categories.map { it.id }, random)
                    repo.save(lastSaved) shouldBe id
                    loaded = repo.get(id).shouldNotBeNull()
                    loaded shouldBe expectedLoad(lastSaved, id, loaded)
                    assertCategoryIdsWellFormed(loaded, otherCategoryIds)
                }

                // A later get still returns the last version, with categories in the same order.
                val finalLoad = repo.get(id).shouldNotBeNull()
                finalLoad shouldBe loaded
                finalLoad.categories.map { it.name } shouldBe lastSaved.categories.map { it.name }

                // The other profile is untouched by the overwrites.
                repo.get(otherId) shouldBe otherLoaded
            } finally {
                db.close()
            }
        }
    }
}
