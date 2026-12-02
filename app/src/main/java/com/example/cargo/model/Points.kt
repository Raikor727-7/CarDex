package com.example.cargo.model

const val POINTS_NEW_MODEL = 50
const val POINTS_ABANDONED = 40

// Quantas linhas aparecem no ranking semanal e no geral.
const val RANKING_LIMIT = 10L

val WEEKLY_BONUS = listOf(300, 200, 100)

data class WeeklyBonus(val weekId: String, val rank: Int, val bonus: Int)
