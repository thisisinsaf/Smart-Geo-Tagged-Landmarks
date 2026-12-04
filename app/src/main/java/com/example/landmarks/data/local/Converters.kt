// SmartGeoLandmarks/app/src/main/java/com/example/landmarks/data/local/Converters.kt
package com.example.landmarks.data.local

import androidx.room.TypeConverter

/**
 * Room type converters storing enum states as explicit strings so SQL queries remain readable and stable.
 */
class Converters {

    @TypeConverter
    fun fromVisitStatus(status: VisitStatus): String = status.name

    @TypeConverter
    fun toVisitStatus(value: String): VisitStatus =
        runCatching { VisitStatus.valueOf(value) }.getOrDefault(VisitStatus.FAILED)

    @TypeConverter
    fun fromPendingCreateStatus(status: PendingCreateStatus): String = status.name

    @TypeConverter
    fun toPendingCreateStatus(value: String): PendingCreateStatus =
        runCatching { PendingCreateStatus.valueOf(value) }.getOrDefault(PendingCreateStatus.FAILED)
}
