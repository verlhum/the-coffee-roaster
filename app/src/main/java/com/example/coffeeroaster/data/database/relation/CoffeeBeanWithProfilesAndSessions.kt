package com.example.coffeeroaster.data.database.relation

import androidx.room.Embedded
import androidx.room.Relation
import com.example.coffeeroaster.data.database.entity.CoffeeBeanEntity
import com.example.coffeeroaster.data.database.entity.RoastProfileEntity
import com.example.coffeeroaster.data.database.entity.RoastSessionEntity

data class CoffeeBeanWithProfilesAndSessions(
    @Embedded val bean: CoffeeBeanEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "bean_id"
    )
    val profiles: List<RoastProfileEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "bean_id"
    )
    val sessions: List<RoastSessionEntity>
)
