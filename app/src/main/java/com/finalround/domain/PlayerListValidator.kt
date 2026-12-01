package com.finalround.domain

enum class PlayerCountError { TOO_FEW, TOO_MANY }

enum class PlayerNameError { EMPTY, TOO_LONG, DUPLICATE }

/** Outcome of [PlayerListValidator.validate]. Each field is null/empty when that part is valid. */
data class PlayerValidationResult(
    val countError: PlayerCountError?,
    /** Player index -> error. At most one error per index. */
    val nameErrors: Map<Int, PlayerNameError>,
) {
    val isValid: Boolean
        get() = countError == null && nameErrors.isEmpty()
}

/** Validates the new-session player list (Requirements 3.2, 3.3, 3.4). */
object PlayerListValidator {
    const val NAME_MAX = 30
    val PLAYER_COUNT_RANGE = 1..12

    fun validate(names: List<String>): PlayerValidationResult = PlayerValidationResult(
        countError = validateCount(names.size),
        nameErrors = validateNames(names),
    )

    private fun validateCount(count: Int): PlayerCountError? = when {
        count < PLAYER_COUNT_RANGE.first -> PlayerCountError.TOO_FEW
        count > PLAYER_COUNT_RANGE.last -> PlayerCountError.TOO_MANY
        else -> null
    }

    /**
     * Length errors take precedence over DUPLICATE at the same index. Blank names are not
     * grouped as duplicates of each other; they already get EMPTY. Every member of a
     * duplicate group is marked, not just the later ones.
     */
    private fun validateNames(names: List<String>): Map<Int, PlayerNameError> {
        val errors = mutableMapOf<Int, PlayerNameError>()

        names.forEachIndexed { index, name ->
            val length = NameRules.trimmedLength(name)
            when {
                length < 1 -> errors[index] = PlayerNameError.EMPTY
                length > NAME_MAX -> errors[index] = PlayerNameError.TOO_LONG
            }
        }

        names.indices
            .filter { NameRules.trimmedLength(names[it]) > 0 }
            .groupBy { NameRules.normalize(names[it]) }
            .values
            .filter { it.size > 1 }
            .flatten()
            .forEach { index -> errors.putIfAbsent(index, PlayerNameError.DUPLICATE) }

        return errors
    }
}
