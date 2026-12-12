package com.example.spendly.domain.transaction

import java.time.DayOfWeek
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

    /** "Thứ Ba, 12 thg 3, 2024" cho tiêu đề Trang chủ. */
    fun headerDate(date: LocalDate): String {
        val weekday = when (date.dayOfWeek) {
            DayOfWeek.MONDAY -> "Thứ Hai"
            DayOfWeek.TUESDAY -> "Thứ Ba"
            DayOfWeek.WEDNESDAY -> "Thứ Tư"
            DayOfWeek.THURSDAY -> "Thứ Năm"
            DayOfWeek.FRIDAY -> "Thứ Sáu"
            DayOfWeek.SATURDAY -> "Thứ Bảy"
            DayOfWeek.SUNDAY -> "Chủ nhật"
        }
        return "$weekday, ${date.dayOfMonth} thg ${date.monthValue}, ${date.year}"
    }

    /** Tên buổi không kèm emoji (giao diện tự gắn icon mặt trời/mặt trăng): "Buổi sáng", "Buổi tối"... */
    fun daySegmentName(hour: Int): String = daySegment(hour).substringAfter(' ')

    /** Ban ngày (5h-17h) thì dùng icon mặt trời, còn lại mặt trăng. */
    fun isDaytime(hour: Int): Boolean = hour in 5..17

    /** Nhãn buổi trong ngày theo giờ (0-23). */
    fun daySegment(hour: Int): String = when (hour) {
        in 5..10 -> "☀️ Buổi sáng"
        in 11..12 -> "🌤️ Buổi trưa"
        in 13..17 -> "🌇 Buổi chiều"
        else -> "🌙 Buổi tối"
    }
}
