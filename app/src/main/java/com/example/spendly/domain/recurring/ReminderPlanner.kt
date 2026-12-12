package com.example.spendly.domain.recurring

import com.example.spendly.domain.transaction.BudgetCalculator
import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.LimitLevel
import com.example.spendly.domain.transaction.MoneyFormat
import com.example.spendly.domain.transaction.Transaction
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.domain.transaction.Worth
import java.time.LocalDate

/** Một thông báo cần hiện. [key] dùng để không nhắc lại cùng một việc nhiều lần. */
data class Reminder(val key: String, val title: String, val text: String)

object ReminderPlanner {

    /** Chỉ nhắc đánh giá những khoản chi trong khoảng này, và phải qua ít nhất 1 ngày. */
    const val REVIEW_WINDOW_DAYS = 14L

    /**
     * Quyết định cần nhắc gì hôm nay. [alreadySent] là các khóa đã gửi, các thông báo trùng khóa bị bỏ.
     * - Nhắc đánh giá: tối đa một lần mỗi ngày.
     * - Cảnh báo ngân sách: mỗi danh mục một lần cho mỗi mức (gần hết / vượt) trong mỗi tháng.
     */
    fun plan(
        transactions: List<Transaction>,
        limits: Map<String, Long>,
        book: CategoryBook,
        today: LocalDate,
        alreadySent: Set<String>,
    ): List<Reminder> {
        val out = ArrayList<Reminder>()

        val unreviewed = transactions.count {
            it.type == TransactionType.EXPENSE && it.worth == Worth.NONE &&
                it.date < today && it.date >= today.minusDays(REVIEW_WINDOW_DAYS)
        }
        val reviewKey = "review:$today"
        if (unreviewed > 0 && reviewKey !in alreadySent) {
            out.add(
                Reminder(
                    reviewKey,
                    "Đánh giá các khoản chi",
                    "Bạn còn $unreviewed khoản chi chưa đánh giá là đáng hay hối tiếc.",
                ),
            )
        }

        val month = "${today.year}-${today.monthValue}"
        BudgetCalculator.categoryStatuses(transactions, limits, today, book).forEach { s ->
            val tag = when (s.level) {
                LimitLevel.OVER -> "over"
                LimitLevel.NEAR -> "near"
                LimitLevel.SAFE -> return@forEach
            }
            val key = "budget:${s.category.id}:$month:$tag"
            // Đã nhắc "gần hết" rồi mà giờ vượt thì vẫn nhắc "vượt"; ngược lại thì thôi.
            if (key in alreadySent) return@forEach
            val text = if (s.level == LimitLevel.OVER) {
                "${s.category.name} đã vượt hạn mức ${MoneyFormat.vnd(s.overBy)} (${s.percent}%)."
            } else {
                "${s.category.name} đã dùng ${s.percent}% hạn mức tháng (${MoneyFormat.vnd(s.used)} / ${MoneyFormat.vnd(s.limit)})."
            }
            out.add(Reminder(key, if (s.level == LimitLevel.OVER) "Vượt hạn mức chi tiêu" else "Sắp hết hạn mức", text))
        }
        return out
    }
}
