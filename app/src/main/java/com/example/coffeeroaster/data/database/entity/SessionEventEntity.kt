package com.example.coffeeroaster.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.coffeeroaster.data.model.SessionEventType

@Entity(
    tableName = "session_events",
    foreignKeys = [
        ForeignKey(
            entity = RoastSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["session_id"])]
)
data class SessionEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "session_id") val sessionId: Long,
    val elapsedTimeSeconds: Int,
    val eventType: SessionEventType,
    val fanSetting: Int? = null,
    val powerSetting: Int? = null,
    val notes: String? = null
)
