package dev.yantra.raidos.data.db

import androidx.room.TypeConverter
import java.time.LocalDate

/** Stores dates as epoch days so they sort and compare as plain integers in SQL. */
internal class Converters {
    @TypeConverter
    fun fromEpochDay(day: Long?): LocalDate? = day?.let(LocalDate::ofEpochDay)

    @TypeConverter
    fun toEpochDay(date: LocalDate?): Long? = date?.toEpochDay()
}
