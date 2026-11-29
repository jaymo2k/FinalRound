package com.finalround.domain

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.Test

class ProfileDraftMapperTest {

    private val roundBased = GameProfile(
        id = ProfileId(7),
        name = "Wingspan",
        categories = listOf(
            ScoringCategory(CategoryId(11), "Birds"),
            ScoringCategory(CategoryId(12), "Eggs"),
        ),
        roundMode = RoundMode.ROUND_BASED,
        roundCount = 4,
    )

    @Test
    fun toDraft_fills_form_fields() {
        ProfileDraftMapper.toDraft(roundBased) shouldBe ProfileDraft(
            name = "Wingspan",
            categoryNames = listOf("Birds", "Eggs"),
            roundMode = RoundMode.ROUND_BASED,
            roundCountText = "4",
        )
        ProfileDraftMapper.toDraft(
            roundBased.copy(roundMode = RoundMode.SINGLE_TALLY, roundCount = null),
        ).roundCountText shouldBe ""
    }

    @Test
    fun round_trip_returns_original_profile() {
        val single = roundBased.copy(id = null, roundMode = RoundMode.SINGLE_TALLY, roundCount = null)
        for (p in listOf(roundBased, single)) {
            ProfileDraftMapper.toProfile(
                ProfileDraftMapper.toDraft(p),
                p.id,
                p.categories.map { it.id },
            ) shouldBe p
        }
    }

    @Test
    fun toProfile_trims_names_and_parses_round_count() {
        val draft = ProfileDraft(
            name = "  Catan ",
            categoryNames = listOf(" Settlements", "Roads  "),
            roundMode = RoundMode.ROUND_BASED,
            roundCountText = " 12 ",
        )
        val p = ProfileDraftMapper.toProfile(draft, null, emptyList())
        p.name shouldBe "Catan"
        p.categories.map { it.name } shouldBe listOf("Settlements", "Roads")
        p.roundCount shouldBe 12
    }

    @Test
    fun toProfile_rejects_non_ascii_round_count_digits() {
        val draft = ProfileDraft("X", listOf("A"), RoundMode.ROUND_BASED, "１０")
        shouldThrow<IllegalArgumentException> {
            ProfileDraftMapper.toProfile(draft, null, emptyList())
        }
    }

    @Test
    fun single_tally_ignores_round_count_text() {
        val draft = ProfileDraft("X", listOf("A"), RoundMode.SINGLE_TALLY, "abc")
        ProfileDraftMapper.toProfile(draft, null, emptyList()).roundCount shouldBe null
    }

    @Test
    fun extra_categories_get_placeholder_ids() {
        val draft = ProfileDraft("X", listOf("A", "B", "C"), RoundMode.SINGLE_TALLY, "")
        ProfileDraftMapper.toProfile(draft, ProfileId(1), listOf(CategoryId(5)))
            .categories.map { it.id } shouldBe
            listOf(CategoryId(5), ProfileDraftMapper.NEW_CATEGORY_ID, ProfileDraftMapper.NEW_CATEGORY_ID)
    }
}
