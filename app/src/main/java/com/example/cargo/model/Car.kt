package com.example.cargo.model

data class Car(
    val id: String,
    val name: String,
    val brandId: String,
    val rarity: Rarity,
    val points: Int = rarity.points,
    val generation: String? = null,
    val yearStart: Int? = null,
    val yearEnd: Int? = null,
    val aliases: List<String> = emptyList()
)
