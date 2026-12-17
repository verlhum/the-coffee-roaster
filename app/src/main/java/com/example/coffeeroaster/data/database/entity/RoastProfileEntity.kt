package com.example.coffeeroaster.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.coffeeroaster.data.model.RoastLevel

@Entity(
    tableName = "roast_profiles",
    foreignKeys = [
        ForeignKey(
            entity = CoffeeBeanEntity::class,
            parentColumns = ["id"],
            childColumns = ["bean_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["bean_id"])]
)
data class RoastProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "bean_id") val beanId: Long,
    val name: String,
    val targetRoastLevel: RoastLevel,
    val startWeightGrams: Double? = null,
    val notes: String? = null,
    val isFavorite: Boolean = false,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
