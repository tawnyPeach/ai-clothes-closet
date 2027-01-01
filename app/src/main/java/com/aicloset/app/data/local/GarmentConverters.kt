package com.aicloset.app.data.local

import androidx.room.TypeConverter
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class GarmentConverters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromStringList(value: List<String>?): String =
        json.encodeToString(value ?: emptyList())

    @TypeConverter
    fun toStringList(value: String?): List<String> {
        if (value.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<String>>(value) }
            .getOrElse { emptyList() }
    }

    @TypeConverter
    fun fromLongList(value: List<Long>?): String =
        json.encodeToString(value ?: emptyList())

    @TypeConverter
    fun toLongList(value: String?): List<Long> {
        if (value.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<Long>>(value) }
            .getOrElse { emptyList() }
    }
}
