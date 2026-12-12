package com.example.spendly.domain.recurring

import com.example.spendly.domain.transaction.Transaction
import java.time.LocalDate
import java.time.YearMonth

/** Kết quả một lần chạy: quy tắc đã cập nhật [lastGenerated] và các giao dịch mới cần ghi. */
data class RecurringRun(val rules: List<RecurringRule>, val transactions: List<Transaction>)

object RecurringPlanner {

    /** Ghi chú gắn vào giao dịch do quy tắc tạo ra để người dùng nhận biết. */
    const val NOTE = "Giao dịch định kỳ"

    /** Chặn trường hợp bị bỏ quên rất lâu để không tạo hàng trăm giao dịch một lúc. */
    const val MAX_CATCH_UP = 12

    /**
     * Các ngày đến hạn của [rule] tính đến [today], chưa được tạo.
     * Ngày trong tháng lớn hơn số ngày của tháng (ví dụ 31 ở tháng 2) được lùi về ngày cuối tháng.
     * Không tạo lùi về trước [RecurringRule.startDate].
     */
    fun dueDates(rule: RecurringRule, today: LocalDate): List<LocalDate> {
        if (!rule.active) return emptyList()
        val out = ArrayList<LocalDate>()
        var month = YearMonth.from(rule.startDate)
        val last = YearMonth.from(today)
        while (month <= last) {
            val date = month.atDay(minOf(rule.dayOfMonth, month.lengthOfMonth()))
            val after = rule.lastGenerated?.let { date > it } ?: true
            if (date >= rule.startDate && date <= today && after) out.add(date)
            month = month.plusMonths(1)
        }
        return if (out.size > MAX_CATCH_UP) out.takeLast(MAX_CATCH_UP) else out
    }

    /** Tạo giao dịch cho mọi quy tắc đến hạn; trả về quy tắc mới và danh sách giao dịch. */
    fun run(rules: List<RecurringRule>, userId: String, today: LocalDate): RecurringRun {
        val created = ArrayList<Transaction>()
        val updated = rules.map { rule ->
            val dates = dueDates(rule, today)
            if (dates.isEmpty()) {
                rule
            } else {
                dates.forEach { date ->
                    created.add(
                        Transaction(
                            userId = userId,
                            type = rule.type,
                            amount = rule.amount,
                            categoryId = rule.categoryId,
                            title = rule.title,
                            note = NOTE,
                            date = date,
                        ),
                    )
                }
                rule.copy(lastGenerated = dates.last())
            }
        }
        return RecurringRun(updated, created)
    }

    /** Ngày sắp tới sẽ tạo giao dịch (để hiển thị "Lần tới: ..."). */
    fun nextDate(rule: RecurringRule, today: LocalDate): LocalDate {
        var month = YearMonth.from(today)
        repeat(3) {
            val date = month.atDay(minOf(rule.dayOfMonth, month.lengthOfMonth()))
            val handled = rule.lastGenerated?.let { date <= it } ?: false
            if (date >= today && date >= rule.startDate && !handled) return date
            month = month.plusMonths(1)
        }
        return month.atDay(minOf(rule.dayOfMonth, month.lengthOfMonth()))
    }
}
