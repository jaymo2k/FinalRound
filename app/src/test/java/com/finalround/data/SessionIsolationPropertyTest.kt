package com.finalround.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.finalround.data.db.FinalRoundDatabase
import com.finalround.domain.SessionFactory
import com.finalround.validPlayerNames
import com.finalround.validProfile
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant

// Feature: board-game-score-tracker, Property 17: Sessions are isolated from profile edits and deletion
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SessionIsolationPropertyTest {

    /**
     * **Validates: Requirements 2.4, 2.7**
     *
     * For any profile p, session s created from p, and any valid edited profile p' with the
     * same id: after save(p') the session is unchanged, and after delete(p.id) the session is
     * unchanged except that sourceProfileId is null.
     */
    @Test
    fun sessions_are_isolated_from_profile_edits_and_deletion() = runBlocking {
        checkAll(
            PropTestConfig(iterations = 100),
            Arb.validProfile(withId = false),
            Arb.validProfile(withId = false),
            Arb.validPlayerNames(),
            Arb.long(0L, 4_102_444_800_000L),
        ) { original, edited, playerNames, createdAtMs ->
            val db = Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                FinalRoundDatabase::class.java,
            ).allowMainThreadQueries().build()
            try {
                val profiles = RoomProfileRepository(db)
                val sessions = RoomSessionRepository(db)

                // Save p, then create s from the saved profile so sourceProfileId points at it.
                val profileId = profiles.save(original)
                val savedProfile = original.copy(id = profileId)
                val sessionId = sessions.create(
                    SessionFactory.create(savedProfile, playerNames, Instant.ofEpochMilli(createdAtMs)),
                )
                val s = sessions.get(sessionId).shouldNotBeNull()
                s.sourceProfileId shouldBe profileId

                // Edit: p' under the same id. The session must be unchanged (Req 2.4).
                profiles.save(edited.copy(id = profileId)) shouldBe profileId
                sessions.get(sessionId) shouldBe s

                // Delete: the session survives with only the source link cleared (Req 2.7).
                profiles.delete(profileId)
                profiles.get(profileId).shouldBeNull()
                sessions.get(sessionId) shouldBe s.copy(sourceProfileId = null)
            } finally {
                db.close()
            }
        }
        Unit
    }
}
