package com.example.coffeeroaster.data.database.relation

import androidx.room.Embedded
import androidx.room.Relation
import com.example.coffeeroaster.data.database.entity.RoastSessionEntity
import com.example.coffeeroaster.data.database.entity.SessionEventEntity
import com.example.coffeeroaster.data.database.entity.TastingNoteEntity

data class SessionWithEventsAndNotes(
    @Embedded val session: RoastSessionEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "session_id"
    )
    val events: List<SessionEventEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "session_id"
    )
    val tastingNotes: List<TastingNoteEntity>
)
