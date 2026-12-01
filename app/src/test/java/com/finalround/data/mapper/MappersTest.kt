package com.finalround.data.mapper

import com.finalround.data.db.ProfileCategoryEntity
import com.finalround.data.db.ProfileEntity
import com.finalround.data.db.ProfileWithCategories
import com.finalround.data.db.SessionSummaryRow
import com.finalround.data.db.SessionWithChildren
import com.finalround.domain.CategoryId
import com.finalround.domain.GameProfile
import com.finalround.domain.NewScoreKey
import com.finalround.domain.NewSession
import com.finalround.domain.PlayerId
import com.finalround.domain.ProfileId
import com.finalround.domain.RoundMode
import com.finalround.domain.ScoreKey
import com.finalround.domain.ScoringCategory
import com.finalround.domain.SessionId
import com.finalround.domain.SessionStatus
import com.finalround.domain.WinRule
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant

class MappersTest {

    private val profile = GameProfile(
        id = ProfileId(3),
        name = "Wingspan",
        categories = listOf(
            ScoringCategory(CategoryId(20), "Birds"),
            ScoringCategory(CategoryId(0), "Eggs"),
            ScoringCategory(CategoryId(10), "Food"),
        ),
        roundMode = RoundMode.ROUND_BASED,
        roundCount = 4,
    )

    @Test
    fun profile_to_entities_assigns_positions_and_keeps_ids() {
        profile.toEntity() shouldBe ProfileEntity(3, "Wingspan", RoundMode.ROUND_BASED, 4, WinRule.HIGHEST_WINS)
        profile.copy(id = null).toEntity().id shouldBe 0L
        profile.toCategoryEntities(3) shouldBe listOf(
            ProfileCategoryEntity(20, 3, 0, "Birds"),
            ProfileCategoryEntity(0, 3, 1, "Eggs"),
            ProfileCategoryEntity(10, 3, 2, "Food"),
        )
    }

    @Test
    fun profile_from_entities_sorts_categories_by_position() {
        val saved = profile.copy(
            categories = profile.categories.mapIndexed { i, c -> c.copy(id = CategoryId(100L + i)) },
        )
        val shuffledRows = saved.toCategoryEntities(3).reversed()
        ProfileWithCategories(saved.toEntity(), shuffledRows).toDomain() shouldBe saved
    }

    @Test
    fun new_session_round_trips_through_entities() {
        val createdAt = Instant.ofEpochMilli(1_700_000_000_123)
        val players = listOf("Ana", "Bo")
        val categories = listOf("Birds", "Eggs")
        val scores = buildMap {
            for (p in players.indices) for (c in categories.indices) for (r in 1..2) {
                put(NewScoreKey(p, c, r), if ((p + c + r) % 3 == 0) null else p * 10 + c - r)
            }
        }
        val newSession = NewSession(
            sourceProfileId = ProfileId(3),
            gameName = "Wingspan",
            categoryNames = categories,
            roundMode = RoundMode.ROUND_BASED,
            roundCount = 2,
            winRule = WinRule.HIGHEST_WINS,
            playerNames = players,
            scores = scores,
            createdAt = createdAt,
            sessionName = "Friday night",
        )

        // Simulate what Room returns: assigned ids, and child lists in arbitrary order.
        val sessionId = 42L
        val playerIds = listOf(501L, 500L)
        val categoryIds = listOf(901L, 900L)
        val sessionRow = newSession.toSessionEntity().copy(id = sessionId)
        val categoryRows = newSession.toCategoryEntities(sessionId)
            .mapIndexed { i, e -> e.copy(id = categoryIds[i]) }.reversed()
        val playerRows = newSession.toPlayerEntities(sessionId)
            .mapIndexed { i, e -> e.copy(id = playerIds[i]) }.reversed()
        val scoreRows = newSession.toScoreEntryEntities(sessionId, playerIds, categoryIds).shuffled()

        val session = SessionWithChildren(sessionRow, categoryRows, playerRows, scoreRows).toDomain()

        session.id shouldBe SessionId(sessionId)
        session.sourceProfileId shouldBe ProfileId(3)
        session.gameName shouldBe "Wingspan"
        session.sessionName shouldBe "Friday night"
        session.title shouldBe "Friday night"
        session.categories.map { it.id.value to it.name } shouldBe listOf(901L to "Birds", 900L to "Eggs")
        session.players.map { it.id.value to it.name } shouldBe listOf(501L to "Ana", 500L to "Bo")
        session.roundMode shouldBe RoundMode.ROUND_BASED
        session.roundCount shouldBe 2
        session.status shouldBe SessionStatus.IN_PROGRESS
        session.createdAt shouldBe createdAt
        session.scores shouldBe scores.mapKeys { (k, _) ->
            ScoreKey(PlayerId(playerIds[k.playerIndex]), CategoryId(categoryIds[k.categoryIndex]), k.round)
        }
    }

    @Test
    fun score_entries_reject_mismatched_id_lists() {
        val s = NewSession(
            sourceProfileId = null,
            gameName = "X",
            categoryNames = listOf("A"),
            roundMode = RoundMode.SINGLE_TALLY,
            roundCount = null,
            winRule = WinRule.HIGHEST_WINS,
            playerNames = listOf("P"),
            scores = mapOf(NewScoreKey(0, 0, 1) to null),
            createdAt = Instant.EPOCH,
        )
        shouldThrow<IllegalArgumentException> { s.toScoreEntryEntities(1, emptyList(), listOf(1)) }
    }

    @Test
    fun session_summary_orders_player_names_by_position() {
        val newSession = NewSession(
            sourceProfileId = null,
            gameName = "Catan",
            categoryNames = listOf("Points"),
            roundMode = RoundMode.SINGLE_TALLY,
            roundCount = null,
            winRule = WinRule.HIGHEST_WINS,
            playerNames = listOf("Cy", "Ana", "Bo"),
            scores = emptyMap(),
            status = SessionStatus.FINISHED,
            createdAt = Instant.ofEpochMilli(5),
        )
        val row = SessionSummaryRow(
            id = 7,
            sourceProfileId = 3,
            gameName = "Catan",
            status = SessionStatus.FINISHED,
            createdAtEpochMs = 5,
            sessionName = "Rematch",
            players = newSession.toPlayerEntities(7).reversed(),
        )
        val summary = row.toDomain()
        summary.id shouldBe SessionId(7)
        summary.sessionName shouldBe "Rematch"
        summary.sourceProfileId shouldBe ProfileId(3)
        summary.title shouldBe "Rematch"
        summary.playerNames shouldBe listOf("Cy", "Ana", "Bo")
        summary.createdAt shouldBe Instant.ofEpochMilli(5)
        summary.status shouldBe SessionStatus.FINISHED
    }
}
