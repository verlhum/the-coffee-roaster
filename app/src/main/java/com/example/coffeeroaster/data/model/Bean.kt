package com.example.coffeeroaster.data.model

data class Bean(
    val id: Long = 0,
    val name: String,
    val brandSupplier: String,
    val targetRoastLevel: RoastLevel = RoastLevel.MEDIUM,
    val origin: String = "",
    val processMethod: String = "",
    val notes: String = "",
    val isFavorite: Boolean = false
)
