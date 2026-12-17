package com.example.coffeeroaster.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.coffeeroaster.data.model.RoastLevel

@Entity(
    tableName = "roast_sessions",
    foreignKeys = [
        ForeignKey(
            entity = CoffeeBeanEntity::class,
            parentColumns = ["id"],
            childColumns = ["bean_id"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = RoastProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["source_profile_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["bean_id"]),
        Index(value = ["source_profile_id"])
    ]
)
data class RoastSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "bean_id") val beanId: Long? = null,
    @ColumnInfo(name = "source_profile_id") val sourceProfileId: Long? = null,
    val beanNameSnapshot: String,
    val beanBrandSupplierSnapshot: String,
    val profileNameSnapshot: String? = null,
    val roastDate: Long = System.currentTimeMillis(),
    val startingWeightGrams: Double? = null,
    val finishedWeightGrams: Double? = null,
    val actualRoastLevel: RoastLevel,
    val totalDurationSeconds: Int,
    val firstCrackSeconds: Int? = null,
    val secondCrackSeconds: Int? = null,
    val coolingStartSeconds: Int? = null,
    val notes: String? = null,
    @ColumnInfo(name = "planned_steps_json", defaultValue = "NULL")
    val plannedStepsJson: String? = null
)
