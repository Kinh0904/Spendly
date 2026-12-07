package com.example.spendly.presentation.statistics

import com.example.spendly.domain.transaction.Period
import com.example.spendly.domain.transaction.StatisticsCalculator
import com.example.spendly.domain.transaction.Transaction
import com.example.spendly.domain.transaction.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StatisticsPresenterTest {
    private val today = LocalDate.of(2024, 3, 12)

    private fun exp(amount: Long, date: LocalDate, cat: String) =
        Transaction(userId = "u", type = TransactionType.EXPENSE, amount = amount, categoryId = cat, title = "t", date = date)

    private fun week(txs: List<Transaction>, budget: Long?, chart: ChartType = ChartType.BAR) =
        StatisticsPresenter.present(StatisticsCalculator.compute(txs, Period.WEEK, today), budget, chart)

    @Test fun emptyStateHasNoCategoriesNoHighlightAndAsksForBudget() {
        val s = week(emptyList(), null)
        assertTrue(s.isEmpty)
        assertEquals("0 đ", s.totalAmountFormatted)
        assertEquals("Tổng chi tuần này", s.totalLabel)
        assertTrue(s.categoryList.isEmpty()); assertTrue(s.pieSlices.isEmpty())
        assertTrue(s.barItems.none { it.isHighlighted })
        assertEquals(Trend.UNKNOWN, s.comparisonTrend)
        assertEquals("--", s.comparisonPercent)
        assertFalse(s.budgetConfigured)
        assertEquals("Chạm vào thẻ này để đặt ngân sách", s.budgetRemainingText)
    }

    @Test fun weekMatchesDesignWording() {
        val txs = listOf(
            exp(360_000, LocalDate.of(2024, 3, 12), "food"), exp(240_000, LocalDate.of(2024, 3, 11), "shopping"),
            exp(360_000, LocalDate.of(2024, 3, 4), "food"), exp(240_000, LocalDate.of(2024, 3, 5), "shopping"), // kỳ trước cùng kỳ: 600k
        )
        val s = week(txs, 5_000_000)
        assertEquals("600.000 đ", s.totalAmountFormatted)
        assertEquals("So với tuần trước", s.comparisonTitle)
        assertEquals("0%", s.comparisonPercent); assertEquals(Trend.SAME, s.comparisonTrend)
        assertEquals("Ngân sách tuần", s.budgetTitle)
        assertEquals("Đã dùng 600.000 / 1.250.000 đ", s.budgetUsedText)
        assertEquals("Còn lại 650.000 đ", s.budgetRemainingText)
        assertEquals(48, s.budgetProgress)
        assertEquals(listOf("Ăn uống", "Mua sắm"), s.categoryList.map { it.name })
        assertEquals(listOf("60%", "40%"), s.categoryList.map { it.percentage })
        assertEquals(listOf("360.000 đ", "240.000 đ"), s.categoryList.map { it.amountFormatted })
        assertEquals(60f, s.pieSlices[0].percentage, 0.001f)
    }

    @Test fun increaseAndDecreaseWording() {
        val prev = exp(1000, LocalDate.of(2024, 3, 4), "food")
        val up = week(listOf(exp(1500, LocalDate.of(2024, 3, 11), "food"), prev), null)
        assertEquals(Trend.UP, up.comparisonTrend); assertEquals("50%", up.comparisonPercent)
        assertEquals("Tăng 50% so với cùng kỳ tuần trước", up.comparisonDesc)
        val down = week(listOf(exp(960, LocalDate.of(2024, 3, 11), "food"), prev), null)
        assertEquals(Trend.DOWN, down.comparisonTrend)
        assertEquals("Giảm 4% so với cùng kỳ tuần trước", down.comparisonDesc)
    }

    @Test fun overBudgetShowsExcessAndCapsProgress() {
        val s = StatisticsPresenter.present(
            StatisticsCalculator.compute(listOf(exp(6_000_000, LocalDate.of(2024, 3, 12), "bills")), Period.MONTH, today),
            5_000_000, ChartType.PIE,
        )
        assertTrue(s.budgetOver); assertEquals(100, s.budgetProgress)
        assertEquals("Vượt ngân sách 1.000.000 đ", s.budgetRemainingText)
        assertEquals("Ngân sách tháng", s.budgetTitle)
        assertEquals(ChartType.PIE, s.chartType)
    }

    @Test fun yearBudgetIsTwelveTimesMonthly() {
        val s = StatisticsPresenter.present(
            StatisticsCalculator.compute(emptyList(), Period.YEAR, today), 5_000_000, ChartType.BAR,
        )
        assertEquals("Đã dùng 0 / 60.000.000 đ", s.budgetUsedText)
        assertEquals("Tổng chi năm này", s.totalLabel)
        assertEquals(12, s.barItems.size)
    }

    @Test fun currentBucketIsHighlightedOnlyWhenThereIsData() {
        val s = week(listOf(exp(1000, LocalDate.of(2024, 3, 12), "food")), null)
        assertEquals(listOf(false, true, false, false, false, false, false), s.barItems.map { it.isHighlighted })
        assertEquals("1.000 đ", s.barItems[1].tooltipText)
    }

    @Test fun unknownCategoryIdDoesNotCrash() {
        val s = week(listOf(exp(1000, LocalDate.of(2024, 3, 12), "deleted-category")), null)
        assertEquals("Khác", s.categoryList.single().name)
    }
}
