package com.finalround.data.db

import androidx.room.TypeConverter
import com.finalround.domain.RoundMode
import com.finalround.domain.SessionStatus
import com.finalround.domain.WinRule

/**
 * Stores enums by `name`. Unknown strings throw instead of being silently defaulted,
 * because they signal a bug or a bad migration.
 */
class Converters {
    @TypeConverter fun fromRoundMode(value: RoundMode): String = value.name

    @TypeConverter fun toRoundMode(value: String): RoundMode = decode(value)

    @TypeConverter fun fromSessionStatus(value: SessionStatus): String = value.name

    @TypeConverter fun toSessionStatus(value: String): SessionStatus = decode(value)

    @TypeConverter fun fromWinRule(value: WinRule): String = value.name

    @TypeConverter fun toWinRule(value: String): WinRule = decode(value)

    private inline fun <reified E : Enum<E>> decode(value: String): E =
        enumValues<E>().firstOrNull { it.name == value }
            ?: throw IllegalStateException("Unknown ${E::class.simpleName} value in database: '$value'")
}
