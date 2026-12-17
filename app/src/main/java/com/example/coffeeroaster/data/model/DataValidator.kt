package com.example.coffeeroaster.data.model

object DataValidator {
    fun validateFanSetting(fan: Int) {
        require(fan in 1..9) { "Fan setting must be between 1 and 9 (inclusive)." }
    }

    fun validatePowerSetting(power: Int) {
        require(power in 1..9) { "Power setting must be between 1 and 9 (inclusive)." }
    }

    fun validateElapsedTime(timeSeconds: Int) {
        require(timeSeconds >= 0) { "Elapsed time in seconds must be non-negative." }
    }

    fun validateWeight(weightGrams: Double?, fieldName: String = "Weight") {
        if (weightGrams != null) {
            require(weightGrams > 0.0) { "$fieldName must be greater than 0 grams." }
        }
    }

    fun validateRating(rating: Int?) {
        if (rating != null) {
            require(rating in 1..5) { "Rating must be between 1 and 5 stars." }
        }
    }

    fun validateNotBlank(text: String, fieldName: String) {
        require(text.isNotBlank()) { "$fieldName cannot be empty." }
    }

    fun calculateWeightLossPercentage(startingWeightGrams: Double?, finishedWeightGrams: Double?): Double? {
        if (startingWeightGrams != null && finishedWeightGrams != null && startingWeightGrams > 0.0) {
            return ((startingWeightGrams - finishedWeightGrams) / startingWeightGrams) * 100.0
        }
        return null
    }

    fun calculateDaysSinceRoast(roastDateMillis: Long, currentTimeMillis: Long = System.currentTimeMillis()): Long {
        val diffMillis = currentTimeMillis - roastDateMillis
        return if (diffMillis >= 0) diffMillis / (1000L * 60L * 60L * 24L) else 0L
    }

    fun calculateDevelopmentDurationSeconds(totalRoastSeconds: Int, firstCrackSeconds: Int?): Int? {
        if (firstCrackSeconds == null || totalRoastSeconds <= 0) return null
        val diff = totalRoastSeconds - firstCrackSeconds
        return if (diff >= 0) diff else 0
    }

    fun calculateDevelopmentTimeRatio(totalRoastSeconds: Int, firstCrackSeconds: Int?): Double? {
        val devSec = calculateDevelopmentDurationSeconds(totalRoastSeconds, firstCrackSeconds) ?: return null
        if (totalRoastSeconds <= 0) return null
        val ratio = (devSec.toDouble() / totalRoastSeconds.toDouble()) * 100.0
        return if (ratio in 0.0..100.0) ratio else null
    }
}
