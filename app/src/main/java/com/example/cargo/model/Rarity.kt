package com.example.cargo.model

import androidx.compose.ui.graphics.Color

enum class Rarity(val label: String, val points: Int, val color: Color) {
    COMMON("Comum", 10, Color(0xFF9AA3B5)),
    UNCOMMON("Incomum", 30, Color(0xFF4ADE80)),
    RARE("Raro", 100, Color(0xFF3B82F6)),
    EPIC("Épico", 250, Color(0xFFA855F7)),
    LEGENDARY("Lendário", 500, Color(0xFFFBBF24));

    companion object {
        fun from(value: String?): Rarity = when (value?.trim()?.uppercase()) {
            "COMUM", "COMMON" -> COMMON
            "INCOMUM", "UNCOMMON" -> UNCOMMON
            "RARO", "RARE" -> RARE
            "EPICO", "ÉPICO", "EPIC" -> EPIC
            "LENDARIO", "LENDÁRIO", "LEGENDARY" -> LEGENDARY
            else -> COMMON
        }
    }
}
