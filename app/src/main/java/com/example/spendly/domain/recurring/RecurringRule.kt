package com.example.spendly.domain.recurring

import com.example.spendly.domain.transaction.TransactionType
import java.time.LocalDate

/**
 * Quy tắc giao dịch lặp lại hằng tháng (tiền nhà, internet, lương...).
 * [lastGenerated] là ngày của lần tạo gần nhất, dùng để không tạo trùng khi mở app nhiều lần.
 */
data class RecurringRule(
    val id: String,
    val type: TransactionType,
    val amount: Long,
    val categoryId: String,
    val title: String,
    val dayOfMonth: Int,
    val startDate: LocalDate,
    val lastGenerated: LocalDate? = null,
    val active: Boolean = true,
)

enum class RecurringError { AMOUNT_INVALID, TITLE_EMPTY, TITLE_TOO_LONG, DAY_INVALID }

object RecurringValidator {
    const val MAX_TITLE = 60
    const val MAX_AMOUNT = 999_999_999_999L

    fun validate(amount: Long, title: String, dayOfMonth: Int): RecurringError? = when {
        amount <= 0L || amount > MAX_AMOUNT -> RecurringError.AMOUNT_INVALID
        title.isBlank() -> RecurringError.TITLE_EMPTY
        title.trim().length > MAX_TITLE -> RecurringError.TITLE_TOO_LONG
        dayOfMonth !in 1..31 -> RecurringError.DAY_INVALID
        else -> null
    }
}
