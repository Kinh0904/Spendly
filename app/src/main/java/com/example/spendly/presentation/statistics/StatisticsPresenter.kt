package com.example.spendly.presentation.statistics

import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.MoneyFormat
import com.example.spendly.domain.transaction.Period
import com.example.spendly.domain.transaction.PeriodStats
import com.example.spendly.domain.transaction.StatisticsCalculator
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.presentation.statistics.chart.BarItem
import com.example.spendly.presentation.statistics.chart.PieSlice

enum class ChartType { BAR, PIE }

/** Chiều thay đổi so với kỳ trước, để Fragment chọn màu/mũi tên. */
enum class Trend { UP, DOWN, SAME, UNKNOWN }

data class CategoryDataItem(
    val name: String,
    val percentage: String,
    val amountFormatted: String,
    val colorHex: String,
)

data class StatisticsUiState(
    val period: Period,
    val chartType: ChartType,
    val isEmpty: Boolean,
    val totalLabel: String,
    val totalAmountFormatted: String,
    val comparisonTitle: String,
    val comparisonPercent: String,
    val comparisonDesc: String,
    val comparisonTrend: Trend,
    val budgetTitle: String,
    val budgetConfigured: Boolean,
    val budgetUsedText: String,
    val budgetProgress: Int,
    val budgetOver: Boolean,
    val budgetRemainingText: String,
    val budgetHint: String,
    /** Ngân sách tháng hiện tại (để điền sẵn vào hộp thoại chỉnh sửa). */
    val monthlyBudget: Long?,
    val barItems: List<BarItem>,
    val pieSlices: List<PieSlice>,
    val categoryList: List<CategoryDataItem>,
)

/** Chuyển kết quả tính toán ([PeriodStats]) thành chữ và dữ liệu biểu đồ để hiển thị. */
object StatisticsPresenter {

    fun present(
        stats: PeriodStats,
        monthlyBudget: Long?,
        chartType: ChartType,
        book: CategoryBook = CategoryBook.DEFAULT,
    ): StatisticsUiState {
        val word = when (stats.period) {
            Period.WEEK -> "tuần"
            Period.MONTH -> "tháng"
            Period.YEAR -> "năm"
        }
        val empty = stats.total == 0L

        val change = stats.changePercent
        val trend = when {
            change == null -> Trend.UNKNOWN
            change > 0 -> Trend.UP
            change < 0 -> Trend.DOWN
            else -> Trend.SAME
        }
        val percentText = if (change == null) "--" else "${Math.abs(change)}%"
        val desc = when (trend) {
            Trend.UNKNOWN -> "Chưa có chi tiêu $word trước để so sánh"
            Trend.SAME -> "Không đổi so với cùng kỳ $word trước"
            Trend.UP -> "Tăng ${Math.abs(change!!)}% so với cùng kỳ $word trước"
            Trend.DOWN -> "Giảm ${Math.abs(change!!)}% so với cùng kỳ $word trước"
        }

        val budget = StatisticsCalculator.budgetStatus(monthlyBudget, stats)
        val budgetTitle = "Ngân sách $word"

        val bars = stats.buckets.map { b ->
            BarItem(
                label = b.label,
                value = b.total.toFloat(),
                isHighlighted = b.isCurrent && !empty,
                tooltipText = MoneyFormat.vnd(b.total),
            )
        }
        val slices = stats.categories.map { c ->
            val cat = book.byIdOrOther(c.categoryId, TransactionType.EXPENSE)
            PieSlice(cat.name, c.amount * 100f / stats.total, cat.colorHex)
        }
        val list = stats.categories.map { c ->
            val cat = book.byIdOrOther(c.categoryId, TransactionType.EXPENSE)
            CategoryDataItem(cat.name, "${c.percent}%", MoneyFormat.vnd(c.amount), cat.colorHex)
        }

        return StatisticsUiState(
            period = stats.period,
            chartType = chartType,
            isEmpty = empty,
            totalLabel = "Tổng chi $word này",
            totalAmountFormatted = MoneyFormat.vnd(stats.total),
            comparisonTitle = "So với $word trước",
            comparisonPercent = percentText,
            comparisonDesc = desc,
            comparisonTrend = trend,
            budgetTitle = budgetTitle,
            budgetConfigured = budget != null,
            budgetUsedText = if (budget == null) "Bạn chưa đặt ngân sách tháng"
            else "Đã dùng ${MoneyFormat.group(budget.used)} / ${MoneyFormat.vnd(budget.budget)}",
            budgetProgress = budget?.progress ?: 0,
            budgetOver = budget?.isOver ?: false,
            budgetRemainingText = when {
                budget == null -> "Chạm vào thẻ này để đặt ngân sách"
                budget.isOver -> "Vượt ngân sách ${MoneyFormat.vnd(-budget.remaining)}"
                else -> "Còn lại ${MoneyFormat.vnd(budget.remaining)}"
            },
            budgetHint = when {
                budget == null -> ""
                stats.period == Period.WEEK -> "Ngân sách tuần = ngân sách tháng ÷ 4 · chạm để chỉnh"
                stats.period == Period.YEAR -> "Ngân sách năm = ngân sách tháng × 12 · chạm để chỉnh"
                else -> "Chạm để chỉnh ngân sách tháng"
            },
            monthlyBudget = monthlyBudget,
            barItems = bars,
            pieSlices = slices,
            categoryList = list,
        )
    }
}
