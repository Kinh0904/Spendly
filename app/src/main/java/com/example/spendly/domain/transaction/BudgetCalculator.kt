package com.example.spendly.domain.transaction

import java.time.LocalDate

enum class LimitLevel { SAFE, NEAR, OVER }

data class CategoryLimitStatus(
    val category: TxCategory,
    val limit: Long,
    val used: Long,
) {
    /** Phần trăm đã dùng, không cắt ở 100 để thấy mức vượt. */
    val percent: Int get() = if (limit <= 0) 0 else (used * 100 / limit).toInt()
    val level: LimitLevel get() = BudgetCalculator.levelOf(percent)
    val overBy: Long get() = (used - limit).coerceAtLeast(0)
}

/** Hạn mức chi theo danh mục trong tháng hiện tại. */
object BudgetCalculator {
    const val NEAR_PERCENT = 80

    fun levelOf(percent: Int): LimitLevel = when {
        percent >= 100 -> LimitLevel.OVER
        percent >= NEAR_PERCENT -> LimitLevel.NEAR
        else -> LimitLevel.SAFE
    }

    /** Chỉ gồm danh mục có hạn mức > 0 và còn tồn tại; nặng nhất (phần trăm cao nhất) trước. */
    fun categoryStatuses(
        transactions: List<Transaction>,
        limits: Map<String, Long>,
        today: LocalDate,
        book: CategoryBook,
    ): List<CategoryLimitStatus> {
        val month = StatisticsCalculator.rangeOf(Period.MONTH, today)
        val spent = transactions
            .filter { it.type == TransactionType.EXPENSE && it.date in month }
            .groupBy { it.categoryId }
            .mapValues { (_, l) -> l.sumOf { it.amount } }
        return limits.mapNotNull { (id, limit) ->
            val cat = book.byId(id) ?: return@mapNotNull null
            if (limit <= 0L || cat.type != TransactionType.EXPENSE) null
            else CategoryLimitStatus(cat, limit, spent[id] ?: 0L)
        }.sortedWith(compareByDescending<CategoryLimitStatus> { it.percent }.thenBy { it.category.name })
    }

    fun overLimit(statuses: List<CategoryLimitStatus>): List<CategoryLimitStatus> =
        statuses.filter { it.level == LimitLevel.OVER }
}
