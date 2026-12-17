package com.example.coffeeroaster.data.model

enum class SessionEventType {
    FAN_CHANGE,
    POWER_CHANGE,
    FIRST_CRACK,
    SECOND_CRACK,
    COOLING_START,
    NOTE,
    OTHER;

    companion object {
        fun fromName(name: String): SessionEventType {
            return entries.find { it.name.equals(name, ignoreCase = true) } ?: OTHER
        }
    }
}
