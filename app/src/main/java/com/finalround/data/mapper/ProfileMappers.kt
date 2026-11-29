package com.finalround.data.mapper

import com.finalround.data.db.ProfileCategoryEntity
import com.finalround.data.db.ProfileEntity
import com.finalround.data.db.ProfileSummaryRow
import com.finalround.data.db.ProfileWithCategories
import com.finalround.domain.CategoryId
import com.finalround.domain.GameProfile
import com.finalround.domain.ProfileId
import com.finalround.domain.ProfileSummary
import com.finalround.domain.ScoringCategory

/** Room treats id 0 as "auto-generate", which matches an unsaved domain id. */
private const val NEW_ROW_ID = 0L

// ---- Entity -> domain ----

/** Maps a profile and its categories, ordered by `position` (Room relations are unordered). */
fun ProfileWithCategories.toDomain(): GameProfile = GameProfile(
    id = ProfileId(profile.id),
    name = profile.name,
    categories = categories
        .sortedBy { it.position }
        .map { ScoringCategory(id = CategoryId(it.id), name = it.name) },
    roundMode = profile.roundMode,
    roundCount = profile.roundCount,
    winRule = profile.winRule,
)

fun ProfileSummaryRow.toDomain(): ProfileSummary = ProfileSummary(id = ProfileId(id), name = name)

// ---- Domain -> entity ----

/** A null profile id maps to 0 so Room assigns a new id on insert. */
fun GameProfile.toEntity(): ProfileEntity = ProfileEntity(
    id = id?.value ?: NEW_ROW_ID,
    name = name,
    roundMode = roundMode,
    roundCount = roundCount,
    winRule = winRule,
)

/**
 * Maps the categories of this profile to rows owned by [profileId], with `position` taken from
 * list order. A category id of 0 (ProfileDraftMapper.NEW_CATEGORY_ID) lets Room assign one;
 * any other id is kept, so re-saving an edited profile preserves existing category ids.
 */
fun GameProfile.toCategoryEntities(profileId: Long): List<ProfileCategoryEntity> =
    categories.mapIndexed { position, category ->
        ProfileCategoryEntity(
            id = category.id.value,
            profileId = profileId,
            position = position,
            name = category.name,
        )
    }
