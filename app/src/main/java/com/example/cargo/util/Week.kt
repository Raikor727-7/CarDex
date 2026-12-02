package com.example.cargo.util

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Semana ISO (segunda a domingo) no fuso de Recife. IDs no formato 2026-W48. */
object Week {
    private val zone: TimeZone = TimeZone.getTimeZone("America/Recife")
    private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

    private fun cal(millis: Long): Calendar = Calendar.getInstance(zone, Locale.US).apply {
        firstDayOfWeek = Calendar.MONDAY
        minimalDaysInFirstWeek = 4
        timeInMillis = millis
    }

    fun id(millis: Long = System.currentTimeMillis()): String {
        val c = cal(millis)
        return String.format(Locale.US, "%04d-W%02d", c.getWeekYear(), c.get(Calendar.WEEK_OF_YEAR))
    }

    /** Segunda-feira 00:00 da semana que contém [millis]. */
    fun startMillis(millis: Long = System.currentTimeMillis()): Long {
        val c = cal(millis)
        c.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    fun endMillis(millis: Long = System.currentTimeMillis()): Long = startMillis(millis) + WEEK_MS

    /** ID da semana imediatamente anterior à atual. */
    fun previousId(millis: Long = System.currentTimeMillis()): String = id(startMillis(millis) - 1)
}
