package com.bluesteps.pedometer

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

object StepUtils {
    private const val STEP_LENGTH_METERS = 0.76
    private val ISO_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    val DAYS_SHORT = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
    val MONTHS_RU = listOf(
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
    )
    private val MONTHS_GEN = listOf(
        "янв", "фев", "мар", "апр", "мая", "июн",
        "июл", "авг", "сен", "окт", "ноя", "дек"
    )

    fun todayKey(): String = LocalDate.now().format(ISO_FMT)
    fun parseDate(key: String): LocalDate = LocalDate.parse(key, ISO_FMT)
    fun formatKey(date: LocalDate): String = date.format(ISO_FMT)

    fun mondayOf(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun formatNumber(value: Long): String {
        val symbols = DecimalFormatSymbols(Locale.US).apply { groupingSeparator = ' ' }
        return DecimalFormat("#,###", symbols).format(value)
    }

    fun formatNumber(value: Int): String = formatNumber(value.toLong())

    fun formatCompact(value: Long): String {
        return when {
            value <= 0L -> "0"
            value >= 1_000_000L -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
            value >= 10_000L -> "${value / 1000}k"
            value >= 1_000L -> String.format(Locale.US, "%.1fk", value / 1000.0).replace(".0k", "k")
            else -> value.toString()
        }
    }

    fun formatDistance(steps: Int): String {
        val meters = (steps * STEP_LENGTH_METERS).toInt()
        return if (meters >= 1000) {
            String.format(Locale.US, "%.2f км", meters / 1000.0)
        } else {
            "$meters м"
        }
    }

    fun formatHumanDate(dateKey: String): String {
        val date = parseDate(dateKey)
        val today = LocalDate.now()
        return when (date) {
            today -> "Сегодня"
            today.minusDays(1) -> "Вчера"
            else -> {
                val dow = DAYS_SHORT[date.dayOfWeek.value - 1]
                val base = "$dow, ${date.dayOfMonth} ${MONTHS_GEN[date.monthValue - 1]}"
                if (date.year == today.year) base else "$base ${date.year}"
            }
        }
    }
}
