package com.example.coffeeroaster.data.model

data class FanPowerStep(
    val timeInSeconds: Int,
    val fanSpeed: Int, // 1 to 9
    val powerLevel: Int // 1 to 9
)

data class RoastProfile(
    val id: Long = 0,
    val beanId: Long,
    val name: String,
    val targetRoastLevel: RoastLevel,
    val startWeightGrams: Double,
    val fanPowerSteps: List<FanPowerStep> = emptyList(),
    val instructions: String = ""
)
