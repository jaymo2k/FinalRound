package com.finalround.ui.session

import com.finalround.domain.SessionStatus
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

class SessionListScreenTextTest {

    private val createdAt = Instant.parse("2026-03-04T23:30:00Z")

    @Test
    fun `status chip text distinguishes in progress from finished`() {
        SessionListText.status(SessionStatus.IN_PROGRESS) shouldBe "In progress"
        SessionListText.status(SessionStatus.FINISHED) shouldBe "Finished"
    }

    @Test
    fun `row click label matches the routing target`() {
        SessionListText.openAction(SessionStatus.IN_PROGRESS) shouldBe "Continue scoring"
        SessionListText.openAction(SessionStatus.FINISHED) shouldBe "View final scores"
    }

    @Test
    fun `player names are joined in order, with a fallback for none`() {
        SessionListText.players(listOf("Ada", "Grace", "Linus")) shouldBe "Ada, Grace, Linus"
        SessionListText.players(emptyList()) shouldBe "No players"
    }

    @Test
    fun `date follows the given locale`() {
        val us = SessionListText.date(createdAt, Locale.US, ZoneOffset.UTC)
        val de = SessionListText.date(createdAt, Locale.GERMANY, ZoneOffset.UTC)
        us shouldBe "Mar 4, 2026"
        de shouldBe "04.03.2026"
    }

    @Test
    fun `date uses the given time zone`() {
        val utc = SessionListText.date(createdAt, Locale.US, ZoneOffset.UTC)
        val tokyo = SessionListText.date(createdAt, Locale.US, ZoneId.of("Asia/Tokyo"))
        tokyo shouldNotBe utc
        tokyo shouldBe "Mar 5, 2026"
    }

    @Test
    fun `delete labels name the game`() {
        SessionListText.delete("Azul") shouldBe "Delete Azul game"
        SessionListText.deleteBody("Azul", "Mar 4, 2026") shouldBe
            "The Azul game from Mar 4, 2026 and all its scores will be deleted. This can't be undone."
    }
}
