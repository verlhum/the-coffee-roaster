package com.example.coffeeroaster.data.model

enum class StepTimingReference(val displayName: String) {
    ROAST_START("Roast Start"),
    FIRST_CRACK("1st Crack"),
    SECOND_CRACK("2nd Crack");

    companion object {
        fun fromName(name: String?): StepTimingReference {
            return entries.find { it.name.equals(name, ignoreCase = true) } ?: ROAST_START
        }
    }
}
