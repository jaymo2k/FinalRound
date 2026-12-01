package com.finalround.domain

enum class NameError { EMPTY, TOO_LONG }

enum class CountError { TOO_FEW, TOO_MANY }

enum class CategoryError { EMPTY, TOO_LONG, DUPLICATE }

enum class RoundCountError { MISSING, OUT_OF_RANGE }

/** Outcome of [ProfileValidator.validate]. Each field is null/empty when that part is valid. */
data class ProfileValidationResult(
    val nameError: NameError?,
    val categoryCountError: CountError?,
    /** Category index -> error. At most one error per index. */
    val categoryErrors: Map<Int, CategoryError>,
    /** Only ever set when Round_Mode is [RoundMode.ROUND_BASED]. */
    val roundCountError: RoundCountError?,
) {
    val isValid: Boolean
        get() = nameError == null &&
            categoryCountError == null &&
            categoryErrors.isEmpty() &&
            roundCountError == null
}

/** Validates raw profile form input (Requirements 1.2, 1.3, 1.4, 1.5, 1.7, 1.10). */
object ProfileValidator {
    const val NAME_MAX = 50
    const val CATEGORY_NAME_MAX = 40
    const val CATEGORIES_MIN = 1
    const val CATEGORIES_MAX = 30
    val ROUND_COUNT_RANGE = 1..20

    fun validate(draft: ProfileDraft): ProfileValidationResult = ProfileValidationResult(
        nameError = validateName(draft.name),
        categoryCountError = validateCategoryCount(draft.categoryNames.size),
        categoryErrors = validateCategories(draft.categoryNames),
        roundCountError = if (draft.roundMode == RoundMode.ROUND_BASED) {
            validateRoundCount(draft.roundCountText)
        } else {
            null
        },
    )

    private fun validateName(name: String): NameError? {
        val length = NameRules.trimmedLength(name)
        return when {
            length < 1 -> NameError.EMPTY
            length > NAME_MAX -> NameError.TOO_LONG
            else -> null
        }
    }

    private fun validateCategoryCount(count: Int): CountError? = when {
        count < CATEGORIES_MIN -> CountError.TOO_FEW
        count > CATEGORIES_MAX -> CountError.TOO_MANY
        else -> null
    }

    /**
     * Length errors take precedence over DUPLICATE at the same index. Blank names are not
     * grouped as duplicates of each other; they already get EMPTY.
     */
    private fun validateCategories(names: List<String>): Map<Int, CategoryError> {
        val errors = mutableMapOf<Int, CategoryError>()

        names.forEachIndexed { index, name ->
            val length = NameRules.trimmedLength(name)
            when {
                length < 1 -> errors[index] = CategoryError.EMPTY
                length > CATEGORY_NAME_MAX -> errors[index] = CategoryError.TOO_LONG
            }
        }

        names.indices
            .filter { NameRules.trimmedLength(names[it]) > 0 }
            .groupBy { NameRules.normalize(names[it]) }
            .values
            .filter { it.size > 1 }
            .flatten()
            .forEach { index -> errors.putIfAbsent(index, CategoryError.DUPLICATE) }

        return errors
    }

    /**
     * Blank text is MISSING; anything that is not an ASCII-digit integer in [ROUND_COUNT_RANGE]
     * is OUT_OF_RANGE.
     */
    private fun validateRoundCount(text: String): RoundCountError? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return RoundCountError.MISSING
        val value = parseAsciiInt(trimmed)
        return if (value != null && value in ROUND_COUNT_RANGE) null else RoundCountError.OUT_OF_RANGE
    }
}
