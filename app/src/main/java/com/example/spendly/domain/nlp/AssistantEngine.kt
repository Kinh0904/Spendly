package com.example.spendly.domain.nlp

import com.example.spendly.domain.transaction.BudgetCalculator
import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.DateLabels
import com.example.spendly.domain.transaction.DateRange
import com.example.spendly.domain.transaction.LimitLevel
import com.example.spendly.domain.transaction.MoneyFormat
import com.example.spendly.domain.transaction.Period
import com.example.spendly.domain.transaction.RegretCalculator
import com.example.spendly.domain.transaction.StatisticsCalculator
import com.example.spendly.domain.transaction.Transaction
import com.example.spendly.domain.transaction.TransactionFilter
import com.example.spendly.domain.transaction.TransactionType
import java.time.LocalDate

/** Dữ liệu người dùng mà trợ lý được phép đọc để trả lời. */
data class AssistantContext(
    val transactions: List<Transaction>,
    val monthlyBudget: Long?,
    val categoryLimits: Map<String, Long>,
    val book: CategoryBook,
    val today: LocalDate,
)

data class AssistantReply(val text: String, val draft: ParsedExpense? = null)

/**
 * Trợ lý trả lời bằng quy tắc trên dữ liệu thật của người dùng (không dùng AI, không cần mạng).
 * Câu có số tiền và không phải câu hỏi => tạo bản nháp khoản chi để người dùng xác nhận.
 */
object AssistantEngine {

    const val HELP = "Mình trả lời được các câu như: \"Tháng này tôi chi nhiều nhất ở đâu?\", \"Còn bao nhiêu ngân sách?\", " +
        "\"Tuần này tôi chi bao nhiêu?\", \"Giao dịch gần đây\", \"Gợi ý tiết kiệm\". " +
        "Hoặc nói thẳng khoản chi, ví dụ \"Trưa nay ăn bún bò 45k\", mình sẽ tạo bản nháp để bạn kiểm tra."

    fun reply(text: String, ctx: AssistantContext): AssistantReply {
        val q = TransactionFilter.normalize(text)
        if (q.isBlank()) return AssistantReply(HELP)

        val question = isQuestion(text, q)
        if (!question) {
            ExpenseParser.parse(text, ctx.today, ctx.book)?.let { p ->
                val cat = p.categoryId?.let { ctx.book.byId(it)?.name } ?: "chưa chọn danh mục"
                val note = if (p.isLarge) " Số tiền khá lớn, bạn kiểm tra lại giúp mình nhé." else ""
                val verb = if (p.type == TransactionType.INCOME) "khoản thu" else "khoản chi"
                return AssistantReply(
                    "Mình đã tạo bản nháp $verb: ${MoneyFormat.vnd(p.amount)} · $cat · ${DateLabels.relative(p.date, ctx.today)}.$note",
                    p,
                )
            }
        }

        return AssistantReply(
            when {
                has(q, "hoi tiec", "dang khong") -> regret(ctx)
                has(q, "tiet kiem", "goi y", "loi khuyen", "nen lam gi") -> tips(ctx)
                has(q, "gan day", "gan nhat", "vua roi", "giao dich") -> recent(ctx)
                has(q, "han muc") -> limits(ctx, q)
                has(q, "ngan sach", "con bao nhieu") -> budget(ctx)
                has(q, "so voi", "tang hay giam", "truoc") -> compare(ctx, periodOf(q))
                has(q, "nhieu nhat", "o dau", "danh muc") -> top(ctx, periodOf(q))
                has(q, "tong", "bao nhieu", "da chi", "da tieu", "tieu het") -> total(ctx, q)
                else -> HELP
            },
        )
    }

    private fun has(q: String, vararg keys: String) = keys.any { q.contains(it) }

    private fun isQuestion(raw: String, q: String): Boolean =
        raw.contains('?') || has(q, "bao nhieu", "nhieu nhat", "o dau", "nhu the nao", "the nao", "tong ", "con bao", "bao lau", "so voi", "goi y", "tiet kiem", "gan day", "han muc", "ngan sach", "hoi tiec")

    private fun periodOf(q: String): Period = when {
        has(q, "tuan") -> Period.WEEK
        has(q, " nam", "nam nay") && !has(q, "nam nghin") -> Period.YEAR
        else -> Period.MONTH
    }

    private fun periodWord(p: Period) = when (p) { Period.WEEK -> "tuần này"; Period.MONTH -> "tháng này"; Period.YEAR -> "năm nay" }

    private fun cat(ctx: AssistantContext, id: String) = ctx.book.byIdOrOther(id, TransactionType.EXPENSE).name

    private fun total(ctx: AssistantContext, q: String): String {
        val (range, label) = when {
            has(q, "hom nay") -> DateRange(ctx.today, ctx.today) to "hôm nay"
            has(q, "hom qua") -> DateRange(ctx.today.minusDays(1), ctx.today.minusDays(1)) to "hôm qua"
            else -> { val p = periodOf(q); StatisticsCalculator.rangeOf(p, ctx.today) to periodWord(p) }
        }
        val sum = ctx.transactions.filter { it.type == TransactionType.EXPENSE && it.date in range }
        if (sum.isEmpty()) return "Bạn chưa có khoản chi nào $label."
        return "Bạn đã chi ${MoneyFormat.vnd(sum.sumOf { it.amount })} $label (${sum.size} khoản)."
    }

    private fun top(ctx: AssistantContext, period: Period): String {
        val stats = StatisticsCalculator.compute(ctx.transactions, period, ctx.today)
        if (stats.total == 0L) return "Bạn chưa có khoản chi nào ${periodWord(period)}."
        val lines = stats.categories.take(3).joinToString("\n") { "• ${cat(ctx, it.categoryId)}: ${MoneyFormat.vnd(it.amount)} (${it.percent}%)" }
        val first = stats.categories.first()
        return "${cat(ctx, first.categoryId)} chiếm nhiều nhất ${periodWord(period)}: ${first.percent}% trên tổng ${MoneyFormat.vnd(stats.total)}.\n$lines"
    }

    private fun compare(ctx: AssistantContext, period: Period): String {
        val s = StatisticsCalculator.compute(ctx.transactions, period, ctx.today)
        val word = when (period) { Period.WEEK -> "tuần"; Period.MONTH -> "tháng"; Period.YEAR -> "năm" }
        val c = s.changePercent ?: return "Chưa có chi tiêu $word trước để so sánh."
        return when {
            c > 0 -> "Chi tiêu $word này tăng $c% so với cùng kỳ $word trước (${MoneyFormat.vnd(s.total)} so với ${MoneyFormat.vnd(s.previousTotal)} cùng kỳ)."
            c < 0 -> "Chi tiêu $word này giảm ${-c}% so với cùng kỳ $word trước."
            else -> "Chi tiêu $word này gần như không đổi so với cùng kỳ $word trước."
        }
    }

    private fun budget(ctx: AssistantContext): String {
        val b = ctx.monthlyBudget ?: return "Bạn chưa đặt ngân sách tháng. Vào Thống kê và chạm thẻ Ngân sách để đặt."
        val s = StatisticsCalculator.compute(ctx.transactions, Period.MONTH, ctx.today)
        val left = b - s.total
        return if (left >= 0) "Bạn còn ${MoneyFormat.vnd(left)} trong ngân sách tháng này (đã dùng ${MoneyFormat.vnd(s.total)} / ${MoneyFormat.vnd(b)})."
        else "Bạn đã vượt ngân sách tháng ${MoneyFormat.vnd(-left)} (đã dùng ${MoneyFormat.vnd(s.total)} / ${MoneyFormat.vnd(b)})."
    }

    private fun limits(ctx: AssistantContext, q: String): String {
        val statuses = BudgetCalculator.categoryStatuses(ctx.transactions, ctx.categoryLimits, ctx.today, ctx.book)
        if (statuses.isEmpty()) return "Bạn chưa đặt hạn mức theo danh mục nào. Vào Cài đặt > Cài đặt ngân sách > Đặt hạn mức."
        val named = statuses.firstOrNull { q.contains(TransactionFilter.normalize(it.category.name)) }
        val list = if (named != null) listOf(named) else statuses
        return list.joinToString("\n") { s ->
            val state = when (s.level) {
                LimitLevel.OVER -> "vượt ${MoneyFormat.vnd(s.overBy)}"
                LimitLevel.NEAR -> "gần hết"
                LimitLevel.SAFE -> "an toàn"
            }
            "• ${s.category.name}: ${MoneyFormat.vnd(s.used)} / ${MoneyFormat.vnd(s.limit)} (${s.percent}%, $state)"
        }
    }

    private fun recent(ctx: AssistantContext): String {
        val list = ctx.transactions.sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.id }).take(5)
        if (list.isEmpty()) return "Bạn chưa có giao dịch nào."
        return "5 giao dịch gần nhất:\n" + list.joinToString("\n") {
            "• ${DateLabels.relative(it.date, ctx.today)} · ${it.title} · ${MoneyFormat.signed(it.amount, it.type)}"
        }
    }

    private fun regret(ctx: AssistantContext): String {
        val r = RegretCalculator.summarize(ctx.transactions, StatisticsCalculator.rangeOf(Period.MONTH, ctx.today))
        if (r.reviewedCount == 0) return "Bạn chưa đánh giá khoản chi nào tháng này. Mở khoản chi trong Lịch sử và chọn \"Đánh giá khoản này\"."
        if (r.regretCount == 0) return "Tháng này bạn đã đánh giá ${r.reviewedCount} khoản chi và chưa có khoản nào hối tiếc."
        val reason = r.topReasons.firstOrNull()?.let { " Lý do hay gặp nhất: ${it.first}." } ?: ""
        return "Tháng này bạn hối tiếc ${r.regretCount} khoản, tổng ${MoneyFormat.vnd(r.regretTotal)} (${r.regretPercent}% tổng chi).$reason"
    }

    private fun tips(ctx: AssistantContext): String {
        val s = StatisticsCalculator.compute(ctx.transactions, Period.MONTH, ctx.today)
        if (s.total == 0L) return "Mình chưa có đủ dữ liệu. Hãy ghi vài khoản chi trong tháng này rồi hỏi lại nhé."
        val tips = mutableListOf<String>()
        val statuses = BudgetCalculator.categoryStatuses(ctx.transactions, ctx.categoryLimits, ctx.today, ctx.book)
        BudgetCalculator.overLimit(statuses).forEach {
            tips += "${it.category.name} đã vượt hạn mức ${MoneyFormat.vnd(it.overBy)}. Tạm dừng các khoản không cần thiết ở mục này."
        }
        val top = s.categories.first()
        if (top.percent >= 40 && statuses.none { it.category.id == top.categoryId }) {
            tips += "${cat(ctx, top.categoryId)} chiếm ${top.percent}% chi tiêu tháng này (${MoneyFormat.vnd(top.amount)}). Thử đặt hạn mức cho mục này."
        }
        if (ctx.monthlyBudget == null) tips += "Bạn chưa đặt ngân sách tháng. Đặt một con số để theo dõi mức còn lại."
        val up = s.changePercent
        if (up != null && up >= 20) tips += "Chi tiêu đang tăng $up% so với cùng kỳ tháng trước."
        val small = ctx.transactions.filter { it.type == TransactionType.EXPENSE && it.date in s.range && it.amount < 50_000 }
        if (small.size >= 8) tips += "Có ${small.size} khoản nhỏ dưới 50.000 đ, tổng ${MoneyFormat.vnd(small.sumOf { it.amount })}. Gộp lại cũng đáng kể, thử xem lại."
        if (tips.isEmpty()) tips += "Chi tiêu tháng này khá ổn định, chưa có điểm nào đáng lo. Cứ tiếp tục ghi đều nhé."
        return tips.joinToString("\n") { "• $it" }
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
