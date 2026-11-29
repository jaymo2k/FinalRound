package com.finalround.domain

/**
 * Converts between a saved [GameProfile] and the editable [ProfileDraft] (Requirement 2.2).
 *
 * Category id assignment in [toProfile] is positional: the category at position `i` takes
 * `existingCategoryIds[i]` when present. Categories beyond the end of `existingCategoryIds`
 * get the placeholder [NEW_CATEGORY_ID]; the repository treats it as "new row" and the
 * database assigns the real id on save. Because the repository replaces a profile's category
 * list on save, ids follow position rather than name, which keeps the mapping simple and makes
 * `toProfile(toDraft(p), p.id, p.categories.map { it.id }) == p` hold for any valid profile.
 */
object ProfileDraftMapper {

    /** Placeholder id for a category that has not been saved yet. */
    val NEW_CATEGORY_ID = CategoryId(0)

    /** Pre-fills the edit form from a saved profile. */
    fun toDraft(profile: GameProfile): ProfileDraft = ProfileDraft(
        name = profile.name,
        categoryNames = profile.categories.map { it.name },
        roundMode = profile.roundMode,
        roundCountText = profile.roundCount?.toString() ?: "",
    )

    /**
     * Builds a profile from a draft that has already passed `ProfileValidator`.
     *
     * Trims the profile and category names. Round_Count is parsed for [RoundMode.ROUND_BASED]
     * and is `null` for [RoundMode.SINGLE_TALLY]. [winRule] is not part of the draft, so callers
     * editing an existing profile pass the profile's current rule to keep it.
     *
     * @throws IllegalArgumentException if a round-based draft has a Round_Count that is not an
     *   integer written with ASCII digits 0-9,
     *   which means the draft was not validated first.
     */
    fun toProfile(
        draft: ProfileDraft,
        id: ProfileId?,
        existingCategoryIds: List<CategoryId>,
        winRule: WinRule = WinRule.HIGHEST_WINS,
    ): GameProfile = GameProfile(
        id = id,
        name = draft.name.trim(),
        categories = draft.categoryNames.mapIndexed { i, name ->
            ScoringCategory(
                id = existingCategoryIds.getOrElse(i) { NEW_CATEGORY_ID },
                name = name.trim(),
            )
        },
        roundMode = draft.roundMode,
        roundCount = when (draft.roundMode) {
            RoundMode.SINGLE_TALLY -> null
            RoundMode.ROUND_BASED -> requireNotNull(parseAsciiInt(draft.roundCountText.trim())) {
                "Round_Count must be an ASCII-digit integer; validate the draft before mapping"
            }
        },
        winRule = winRule,
    )
}
