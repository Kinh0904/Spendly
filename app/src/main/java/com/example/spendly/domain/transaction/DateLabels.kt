package com.example.spendly.domain.transaction

import java.time.LocalDate
import java.time.format.DateTimeFormatter

object DateLabels {
    private val FULL: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    /** "Hôm nay", "Hôm qua", còn lại "12/03/2024". */
    fun relative(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "Hôm nay"
        today.minusDays(1) -> "Hôm qua"
        else -> date.format(FULL)
    }

    fun full(date: LocalDate): String = date.format(FULL)
}
