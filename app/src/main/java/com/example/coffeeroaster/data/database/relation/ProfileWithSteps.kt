package com.example.coffeeroaster.data.database.relation

import androidx.room.Embedded
import androidx.room.Relation
import com.example.coffeeroaster.data.database.entity.ProfileStepEntity
import com.example.coffeeroaster.data.database.entity.RoastProfileEntity

data class ProfileWithSteps(
    @Embedded val profile: RoastProfileEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "profile_id"
    )
    val steps: List<ProfileStepEntity>
)
