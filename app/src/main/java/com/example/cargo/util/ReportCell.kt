package com.example.cargo.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Intervalo mínimo entre dois relatos do mesmo jogador (as Rules usam o mesmo valor: 600000). */
const val REPORT_COOLDOWN_MS = 10 * 60 * 1000L

/** Não se aceita novo relato a menos desta distância de um relato ativo. */
const val REPORT_MIN_DISTANCE_M = 200.0

object ReportCell {
    /** ID do relato: célula de ~110 m (3 casas decimais) mais o mês. As Rules exigem este formato. */
    fun key(latitude: Double, longitude: Double, now: Long): String {
        val month = SimpleDateFormat("yyyyMM", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("America/Recife") }
            .format(Date(now))
        return "ab_${month}_${Math.round(latitude * 1000)}_${Math.round(longitude * 1000)}"
    }

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earth = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        return earth * 2 * atan2(sqrt(a), sqrt(1 - a))
    }
}
