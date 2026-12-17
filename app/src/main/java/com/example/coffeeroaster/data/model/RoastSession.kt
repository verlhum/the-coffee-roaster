package com.example.coffeeroaster.data.model

data class TastingNote(
    val id: Long = 0,
    val sessionId: Long,
    val timestampMillis: Long,
    val rating: Int = 0, // 1 to 5 stars
    val noteText: String
)

data class RoastSession(
    val id: Long = 0,
    val beanId: Long,
    val beanName: String,
    val profileId: Long? = null,
    val timestampMillis: Long,
    val startingWeightGrams: Double,
    val finishedWeightGrams: Double? = null,
    val totalDurationSeconds: Int,
    val firstCrackSeconds: Int? = null,
    val secondCrackSeconds: Int? = null,
    val actualRoastLevel: RoastLevel,
    val actualSteps: List<FanPowerStep> = emptyList(),
    val notes: String = "",
    val tastingNotes: List<TastingNote> = emptyList()
)
