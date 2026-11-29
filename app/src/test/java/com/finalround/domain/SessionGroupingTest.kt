package com.finalround.domain

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant

class SessionGroupingTest {

    private fun summary(id: Long, game: String, profile: Long?, status: SessionStatus = SessionStatus.FINISHED) =
        SessionSummary(
            id = SessionId(id),
            gameName = game,
            playerNames = emptyList(),
            createdAt = Instant.ofEpochSecond(id),
            status = status,
            sourceProfileId = profile?.let(::ProfileId),
        )

    @Test
    fun `groups by profile, ordered by newest session, keeping session order`() {
        val newestFirst = listOf(
            summary(5, "Azul", 2, SessionStatus.IN_PROGRESS),
            summary(4, "Wingspan", 1),
            summary(3, "Azul", 2),
            summary(2, "Wingspan", 1, SessionStatus.IN_PROGRESS),
            summary(1, "Catan", 3),
        )

        val groups = SessionGrouping.group(newestFirst)

        groups.map { it.gameName } shouldContainExactly listOf("Azul", "Wingspan", "Catan")
        groups[0].sessions.map { it.id.value } shouldContainExactly listOf(5L, 3L)
        groups[1].sessions.map { it.id.value } shouldContainExactly listOf(4L, 2L)
        groups[0].inProgressCount shouldBe 1
        groups[2].inProgressCount shouldBe 0
    }

    @Test
    fun `header uses the newest session's name, so a renamed profile shows its current name`() {
        val groups = SessionGrouping.group(listOf(summary(2, "Wingspan (2nd ed)", 1), summary(1, "Wingspan", 1)))
        groups.single().gameName shouldBe "Wingspan (2nd ed)"
    }

    @Test
    fun `sessions of deleted profiles group by game name, apart from live profiles`() {
        val groups = SessionGrouping.group(
            listOf(summary(3, "Azul", null), summary(2, " azul ", null), summary(1, "Azul", 7)),
        )
        groups.map { it.sessions.map { s -> s.id.value } } shouldContainExactly listOf(listOf(3L, 2L), listOf(1L))
        groups.map { it.key }.toSet().size shouldBe 2
    }
}
