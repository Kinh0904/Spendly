package com.example.spendly.domain.transaction

import java.time.LocalDate
import java.time.YearMonth

/**
 * Dữ liệu mẫu để xem thử app (không phải dữ liệu thật của người dùng).
 * Mọi giao dịch mẫu có ghi chú [NOTE] để nhận ra và xóa riêng được. Sinh theo quy luật cố định (không ngẫu nhiên),
 * 3 tháng gần nhất đến hết [today], không có ngày trong tương lai.
 */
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

object SampleData {

    const val NOTE = "Dữ liệu mẫu"
    const val MONTHLY_BUDGET = 8_000_000L
    val CATEGORY_LIMITS: Map<String, Long> = mapOf(
        "food" to 2_500_000L, "shopping" to 800_000L, "entertainment" to 500_000L, "transport" to 600_000L,
    )

    private val LUNCH = listOf("Cơm trưa" to 35_000L, "Bún bò" to 45_000L, "Phở" to 40_000L, "Cơm gà" to 55_000L, "Bánh mì" to 25_000L, "Mì cay" to 60_000L, "Cà phê" to 30_000L)
    private val DINNER = listOf("Ăn tối" to 50_000L, "Cơm tấm" to 45_000L, "Lẩu mini" to 85_000L, "Trà sữa" to 38_000L)

    fun generate(userId: String, today: LocalDate): List<Transaction> {
        val out = ArrayList<Transaction>()
        fun add(type: TransactionType, amount: Long, cat: String, title: String, date: LocalDate) {
            if (date.isAfter(today)) return
            out += Transaction(userId = userId, type = type, amount = amount, categoryId = cat, title = title, note = NOTE, date = date)
        }
        val thisMonth = YearMonth.from(today)
        for (offset in 2 downTo 0) {
            val ym = thisMonth.minusMonths(offset.toLong())
            // Ngày thứ d của tháng; tháng hiện tại không vượt quá hôm nay.
            fun day(d: Int): LocalDate = ym.atDay(minOf(d, ym.lengthOfMonth())).let { if (it.isAfter(today)) today else it }
            val last = if (offset == 0) today.dayOfMonth else ym.lengthOfMonth()

            add(TransactionType.INCOME, 6_500_000, "salary", "Lương part-time", day(5))
            if (offset == 1) add(TransactionType.INCOME, 1_000_000, "bonus", "Thưởng dự án", day(20))
            if (offset == 2) add(TransactionType.INCOME, 500_000, "gift", "Gia đình gửi", day(15))

            add(TransactionType.EXPENSE, 1_500_000, "bills", "Tiền trọ", day(1))
            add(TransactionType.EXPENSE, listOf(280_000L, 320_000L, 350_000L)[offset], "bills", "Điện nước", day(8))
            add(TransactionType.EXPENSE, 180_000, "bills", "Internet", day(10))
            add(TransactionType.EXPENSE, 70_000, "entertainment", "Netflix", day(20))
            add(TransactionType.EXPENSE, 110_000, "entertainment", "Xem phim", day(14))

            for (d in 1..last) {
                val date = ym.atDay(d)
                val (lt, la) = LUNCH[(d + offset) % LUNCH.size]
                add(TransactionType.EXPENSE, la, "food", lt, date)
                if (d % 2 == 0) {
                    val (dt, da) = DINNER[(d / 2 + offset) % DINNER.size]
                    add(TransactionType.EXPENSE, da, "food", dt, date)
                }
                if (d % 3 == 0) add(TransactionType.EXPENSE, 28_000L + 2_000L * (d % 4), "transport", "Grab đi học", date)
                if (d % 7 == 3) add(TransactionType.EXPENSE, 80_000, "transport", "Đổ xăng", date)
                if (date.dayOfWeek == java.time.DayOfWeek.SATURDAY) add(TransactionType.EXPENSE, 150_000L + 35_000L * (d % 3), "food", "Ăn với bạn", date)
            }

            if (offset == 0) {
                // Tháng này: hai khoản mua sắm làm danh mục vượt hạn mức để thấy cảnh báo.
                add(TransactionType.EXPENSE, 450_000, "shopping", "Áo khoác", day(2))
                add(TransactionType.EXPENSE, 520_000, "shopping", "Giày thể thao", day(3))
            } else {
                add(TransactionType.EXPENSE, 220_000, "shopping", "Sách và đồ dùng học tập", day(12))
                add(TransactionType.EXPENSE, 350_000, "shopping", "Quần áo", day(18))
            }
        }

        // Đánh giá "đáng/hối tiếc" cho các khoản chi cũ hơn 7 ngày; khoản gần đây để trống để Trang chủ nhắc đánh giá.
        var n = 0
        return out.map { tx ->
            if (tx.type != TransactionType.EXPENSE || tx.amount < 80_000 || tx.date.isAfter(today.minusDays(8))) return@map tx
            n++
            when (n % 5) {
                0 -> tx.copy(worth = Worth.REGRET, worthReasons = if (n % 2 == 0) "Bốc đồng|Giá cao" else "Không cần thiết")
                1, 2 -> tx.copy(worth = Worth.GOOD)
                3 -> tx.copy(worth = Worth.OKAY)
                else -> tx
            }
        }
    }
}
