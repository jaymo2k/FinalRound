package com.finalround.domain

import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.PropTestConfig
import io.kotest.property.RandomSource
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant

/**
 * Property 14: Session list is newest first.
 *
 * **Validates: Requirements 7.1**
 */
@OptIn(io.kotest.common.ExperimentalKotest::class)
class SortingSessionsPropertyTest {

    private val config = PropTestConfig(iterations = 1000)

    /**
     * Lists of 0..25 summaries with distinct ids (as in the database). Timestamps are usually
     * drawn from a small pool so equal createdAt values are common; otherwise from a wide
     * millisecond range including the epoch.
     */
    private val sessionSummaries: Arb<List<SessionSummary>> = arbitrary { rs: RandomSource ->
        val r = rs.random
        val size = when (r.nextInt(8)) {
            0 -> 0
            1 -> 1
            2 -> 2
            else -> r.nextInt(0, 26)
        }
        val pool = List(r.nextInt(1, 4)) { Instant.ofEpochMilli(r.nextLong(0, 4_102_444_800_000)) }
        val ids = HashSet<Long>()
        while (ids.size < size) {
            ids.add(if (r.nextBoolean()) r.nextLong(1, 50) else r.nextLong(1, Long.MAX_VALUE))
        }
        ids.shuffled(r).map { id ->
            SessionSummary(
                id = SessionId(id),
                gameName = "game$id",
                playerNames = List(r.nextInt(1, 4)) { "p$it" },
                createdAt = when (r.nextInt(4)) {
                    0 -> Instant.ofEpochMilli(r.nextLong(0, 4_102_444_800_000))
                    1 -> Instant.EPOCH
                    else -> pool.random(r)
                },
                status = SessionStatus.entries.random(r),
            )
        }
    }

    // Feature: board-game-score-tracker, Property 14: Session list is newest first
    @Test
    fun sessionsNewestFirst_is_a_permutation_ordered_by_createdAt_then_id_descending() = runTest {
        checkAll(config, sessionSummaries) { sessions ->
            val sorted = Sorting.sessionsNewestFirst(sessions)

            sorted.size shouldBe sessions.size
            sorted shouldContainExactlyInAnyOrder sessions

            sorted.zipWithNext().forEach { (a, b) ->
                (a.createdAt >= b.createdAt) shouldBe true
                if (a.createdAt == b.createdAt) (a.id.value > b.id.value) shouldBe true
            }
        }
    }
}
