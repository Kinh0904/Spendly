package com.example.spendly.domain.transaction

import java.time.LocalDate

data class RegretSummary(
    val reviewedCount: Int,
    val regretCount: Int,
    val regretTotal: Long,
    val expenseTotal: Long,
    /** Lý do hay gặp nhất khi hối tiếc, nhiều nhất trước. */
    val topReasons: List<Pair<String, Int>>,
    /** Danh mục hối tiếc nhiều tiền nhất. */
    val topCategories: List<Pair<String, Long>>,
) {
    /** Phần trăm tổng chi bị hối tiếc, null khi chưa có chi tiêu. */
    val regretPercent: Int? get() = if (expenseTotal <= 0) null else Math.round(regretTotal * 100.0 / expenseTotal).toInt()
}

object RegretCalculator {

    /** Khoản chi chưa đánh giá, trong [maxAgeDays] ngày gần nhất (không tính hôm nay), mới nhất trước. */
    fun pendingReviews(transactions: List<Transaction>, today: LocalDate, maxAgeDays: Long = 7): List<Transaction> =
        transactions.filter {
            it.type == TransactionType.EXPENSE && it.worth == Worth.NONE &&
                it.date.isBefore(today) && !it.date.isBefore(today.minusDays(maxAgeDays))
        }.sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.id })

    fun summarize(transactions: List<Transaction>, range: DateRange): RegretSummary {
        val expenses = transactions.filter { it.type == TransactionType.EXPENSE && it.date in range }
        val regrets = expenses.filter { it.worth == Worth.REGRET }
        val reasons = regrets.flatMap { it.reasonList }.groupingBy { it }.eachCount()
            .toList().sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
        val cats = regrets.groupBy { it.categoryId }.map { (id, l) -> id to l.sumOf { it.amount } }
            .sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first })
        return RegretSummary(
            reviewedCount = expenses.count { it.worth != Worth.NONE },
            regretCount = regrets.size,
            regretTotal = regrets.sumOf { it.amount },
            expenseTotal = expenses.sumOf { it.amount },
            topReasons = reasons,
            topCategories = cats,
        )
    }
}
