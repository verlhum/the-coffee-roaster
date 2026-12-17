package com.example.coffeeroaster.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.Timer
import androidx.compose.ui.graphics.vector.ImageVector

data class NavigationItem(
    val route: String,
    val title: String,
    val icon: ImageVector
)

object Screen {
    const val BEAN_LIBRARY = "beans"
    const val ROAST = "roast"
    const val HISTORY = "history"
}

fun getBottomNavItems(): List<NavigationItem> = listOf(
    NavigationItem(Screen.BEAN_LIBRARY, "Bean Library", Icons.Default.LocalCafe),
    NavigationItem(Screen.ROAST, "Active Roast", Icons.Default.Timer),
    NavigationItem(Screen.HISTORY, "Session History", Icons.Default.History)
)
