package com.example.coffeeroaster.data.model

import androidx.compose.ui.graphics.Color
import com.example.coffeeroaster.ui.theme.DarkRoastColor
import com.example.coffeeroaster.ui.theme.LightRoastColor
import com.example.coffeeroaster.ui.theme.MediumDarkRoastColor
import com.example.coffeeroaster.ui.theme.MediumLightRoastColor
import com.example.coffeeroaster.ui.theme.MediumRoastColor

enum class RoastLevel(val displayName: String, val badgeColor: Color) {
    LIGHT("Light", LightRoastColor),
    MEDIUM_LIGHT("Medium-Light", MediumLightRoastColor),
    MEDIUM("Medium", MediumRoastColor),
    MEDIUM_DARK("Medium-Dark", MediumDarkRoastColor),
    DARK("Dark", DarkRoastColor);

    companion object {
        fun fromName(name: String): RoastLevel {
            return entries.find { it.name.equals(name, ignoreCase = true) } ?: MEDIUM
        }
    }
}
