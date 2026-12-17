package com.example.coffeeroaster.data.database.converter

import androidx.room.TypeConverter
import com.example.coffeeroaster.data.model.RoastLevel
import com.example.coffeeroaster.data.model.SessionEventType

import com.example.coffeeroaster.data.model.StepTimingReference

class Converters {
    @TypeConverter
    fun fromRoastLevel(level: RoastLevel): String = level.name

    @TypeConverter
    fun toRoastLevel(value: String): RoastLevel = RoastLevel.fromName(value)

    @TypeConverter
    fun fromSessionEventType(type: SessionEventType): String = type.name

    @TypeConverter
    fun toSessionEventType(value: String): SessionEventType = SessionEventType.fromName(value)

    @TypeConverter
    fun fromStepTimingReference(ref: StepTimingReference): String = ref.name

    @TypeConverter
    fun toStepTimingReference(value: String?): StepTimingReference = StepTimingReference.fromName(value)
}
