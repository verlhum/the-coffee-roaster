package com.example.coffeeroaster.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

import com.example.coffeeroaster.data.model.StepTimingReference

@Entity(
    tableName = "profile_steps",
    foreignKeys = [
        ForeignKey(
            entity = RoastProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profile_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["profile_id"])]
)
data class ProfileStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "profile_id") val profileId: Long,
    val elapsedTimeSeconds: Int,
    val fanSetting: Int,
    val powerSetting: Int,
    val instructions: String? = null,
    val isCooling: Boolean = false,
    @ColumnInfo(name = "timing_reference", defaultValue = "'ROAST_START'")
    val timingReference: StepTimingReference = StepTimingReference.ROAST_START
)
