package com.example.spendly.domain.transaction

enum class TypeFilter { ALL, EXPENSE, INCOME }

/** Lọc/tìm kiếm danh sách ở màn Lịch sử. Giữ nguyên thứ tự đầu vào. */
object TransactionFilter {

    fun apply(
        list: List<Transaction>,
        filter: TypeFilter,
        query: String,
        book: CategoryBook = CategoryBook.DEFAULT,
    ): List<Transaction> {
        val q = normalize(query)
        return list.filter { tx ->
            val typeOk = when (filter) {
                TypeFilter.ALL -> true
                TypeFilter.EXPENSE -> tx.type == TransactionType.EXPENSE
                TypeFilter.INCOME -> tx.type == TransactionType.INCOME
            }
            typeOk && (q.isEmpty() || matches(tx, q, book))
        }
    }

    private fun matches(tx: Transaction, q: String, book: CategoryBook): Boolean {
        val categoryName = book.byId(tx.categoryId)?.name ?: ""
        return normalize(tx.title).contains(q) ||
            normalize(tx.note).contains(q) ||
            normalize(categoryName).contains(q)
    }

    /** Bỏ dấu tiếng Việt và hoa/thường để gõ "an uong" vẫn tìm ra "Ăn uống". */
    fun normalize(s: String): String {
        val d = java.text.Normalizer.normalize(s.trim().lowercase(), java.text.Normalizer.Form.NFD)
        return d.replace(Regex("\\p{M}+"), "").replace('đ', 'd')
    }
}

package com.example.spendly.domain.transaction

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

enum class Period { WEEK, MONTH, YEAR }

/** Khoảng ngày đóng hai đầu [start]..[end]. */
data class DateRange(val start: LocalDate, val end: LocalDate) {
    operator fun contains(d: LocalDate) = !d.isBefore(start) && !d.isAfter(end)
    val days: Long get() = ChronoUnit.DAYS.between(start, end) + 1
}

/** Một cột của biểu đồ cột. */
data class Bucket(
    val label: String,
    val range: DateRange,
    val total: Long,
    val isCurrent: Boolean,
)

data class CategoryShare(
    val categoryId: String,
    val amount: Long,
    val percent: Int,
)

data class PeriodStats(
    val period: Period,
    val range: DateRange,
    val total: Long,
    val buckets: List<Bucket>,
    val categories: List<CategoryShare>,
    /** Tổng chi của kỳ trước tính cùng độ dài (xem [StatisticsCalculator.comparisonRanges]). */
    val previousTotal: Long,
    /** Phần trăm thay đổi so với kỳ trước; null nếu kỳ trước không có chi tiêu để so sánh. */
    val changePercent: Int?,
    val transactionCount: Int,
)

data class BudgetStatus(
    val budget: Long,
    val used: Long,
) {
    val remaining: Long get() = budget - used
    val isOver: Boolean get() = used > budget
    /** 0..100, dùng cho thanh tiến độ. */
    val progress: Int get() = if (budget <= 0) 0 else (used * 100 / budget).coerceIn(0, 100).toInt()
}

object StatisticsCalculator {

    /** Kỳ thống kê chứa ngày [today]. Tuần tính từ thứ Hai đến Chủ nhật. */
    fun rangeOf(period: Period, today: LocalDate): DateRange = when (period) {
        Period.WEEK -> {
            val start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            DateRange(start, start.plusDays(6))
        }
        Period.MONTH -> DateRange(today.withDayOfMonth(1), today.with(TemporalAdjusters.lastDayOfMonth()))
        Period.YEAR -> DateRange(today.withDayOfYear(1), today.with(TemporalAdjusters.lastDayOfYear()))
    }

    /** Kỳ liền trước (tuần trước / tháng trước / năm trước), đủ cả kỳ. */
    fun previousRangeOf(period: Period, today: LocalDate): DateRange {
        val current = rangeOf(period, today)
        val anyDayInPrevious = current.start.minusDays(1)
        return rangeOf(period, anyDayInPrevious)
    }

    /**
     * Trả về cặp (kỳ này tính đến hôm nay, kỳ trước cùng độ dài) để so sánh công bằng:
     * thứ Hai mà so cả tuần trước thì lúc nào cũng thấy "giảm 90%".
     */
    fun comparisonRanges(period: Period, today: LocalDate): Pair<DateRange, DateRange> {
        val current = rangeOf(period, today)
        val previous = previousRangeOf(period, today)
        val elapsed = ChronoUnit.DAYS.between(current.start, today) + 1
        val prevEnd = minOf(previous.start.plusDays(elapsed - 1), previous.end)
        return DateRange(current.start, today) to DateRange(previous.start, prevEnd)
    }

    fun percentChange(current: Long, previous: Long): Int? {
        if (previous <= 0L) return null
        return Math.round((current - previous) * 100.0 / previous).toInt()
    }

    fun compute(transactions: List<Transaction>, period: Period, today: LocalDate): PeriodStats {
        val expenses = transactions.filter { it.type == TransactionType.EXPENSE }
        val range = rangeOf(period, today)
        val inRange = expenses.filter { it.date in range }
        val total = inRange.sumOf { it.amount }

        val (curToDate, prevSame) = comparisonRanges(period, today)
        val curTotal = expenses.filter { it.date in curToDate }.sumOf { it.amount }
        val prevTotal = expenses.filter { it.date in prevSame }.sumOf { it.amount }

        return PeriodStats(
            period = period,
            range = range,
            total = total,
            buckets = buckets(inRange, period, range, today),
            categories = categoryShares(inRange, total),
            previousTotal = prevTotal,
            changePercent = percentChange(curTotal, prevTotal),
            transactionCount = inRange.size,
        )
    }

    private val WEEK_LABELS = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")

    internal fun buckets(inRange: List<Transaction>, period: Period, range: DateRange, today: LocalDate): List<Bucket> {
        val ranges: List<Pair<String, DateRange>> = when (period) {
            Period.WEEK -> (0 until 7).map { i ->
                val d = range.start.plusDays(i.toLong())
                WEEK_LABELS[i] to DateRange(d, d)
            }
            // Tháng chia theo khối 7 ngày: 1-7, 8-14, 15-21, 22-28, 29-hết tháng.
            Period.MONTH -> {
                val last = range.end.dayOfMonth
                (1..last step 7).map { from ->
                    val to = minOf(from + 6, last)
                    val label = if (from == to) "$from" else "$from-$to"
                    label to DateRange(range.start.withDayOfMonth(from), range.start.withDayOfMonth(to))
                }
            }
            Period.YEAR -> (1..12).map { m ->
                val first = LocalDate.of(range.start.year, m, 1)
                "T$m" to DateRange(first, first.with(TemporalAdjusters.lastDayOfMonth()))
            }
        }
        return ranges.map { (label, r) ->
            Bucket(label, r, inRange.filter { it.date in r }.sumOf { it.amount }, today in r)
        }
    }

    internal fun categoryShares(inRange: List<Transaction>, total: Long): List<CategoryShare> {
        if (total <= 0L) return emptyList()
        return inRange.groupBy { it.categoryId }
            .map { (id, list) -> id to list.sumOf { it.amount } }
            .sortedWith(compareByDescending<Pair<String, Long>> { it.second }.thenBy { it.first })
            .map { (id, amount) -> CategoryShare(id, amount, Math.round(amount * 100.0 / total).toInt()) }
    }

    /** Tổng chi của [months] tháng gần nhất kết thúc ở tháng của [today], cũ nhất trước. */
    fun lastMonthsTotals(transactions: List<Transaction>, today: LocalDate, months: Int): List<Pair<java.time.YearMonth, Long>> {
        val current = java.time.YearMonth.from(today)
        val expenses = transactions.filter { it.type == TransactionType.EXPENSE }
        return (months - 1 downTo 0).map { back ->
            val ym = current.minusMonths(back.toLong())
            ym to expenses.filter { java.time.YearMonth.from(it.date) == ym }.sumOf { it.amount }
        }
    }

    /**
     * Ngân sách của kỳ suy ra từ ngân sách tháng: tuần = tháng / 4, năm = tháng x 12
     * (quy ước đơn giản của đồ án, khớp ví dụ 5.000.000 -> 1.250.000 trong thiết kế).
     */
    fun budgetForPeriod(monthlyBudget: Long, period: Period): Long = when (period) {
        Period.WEEK -> monthlyBudget / 4
        Period.MONTH -> monthlyBudget
        Period.YEAR -> monthlyBudget * 12
    }

    fun budgetStatus(monthlyBudget: Long?, stats: PeriodStats): BudgetStatus? {
        if (monthlyBudget == null || monthlyBudget <= 0L) return null
        return BudgetStatus(budgetForPeriod(monthlyBudget, stats.period), stats.total)
    }
}

