package com.example.spendly.domain.transaction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StatisticsCalculatorTest {

    // 12/03/2024 là thứ Ba (đúng ngày hiển thị trong thiết kế).
    private val today = LocalDate.of(2024, 3, 12)

    private fun exp(amount: Long, date: LocalDate, cat: String = "food") =
        Transaction(userId = "u1", type = TransactionType.EXPENSE, amount = amount, categoryId = cat, title = "t", date = date)

    private fun inc(amount: Long, date: LocalDate) =
        Transaction(userId = "u1", type = TransactionType.INCOME, amount = amount, categoryId = "salary", title = "l", date = date)

    @Test fun weekStartsOnMondayEndsSunday() {
        val r = StatisticsCalculator.rangeOf(Period.WEEK, today)
        assertEquals(LocalDate.of(2024, 3, 11), r.start)
        assertEquals(LocalDate.of(2024, 3, 17), r.end)
    }

    @Test fun weekRangeWhenTodayIsSundayAndMonday() {
        assertEquals(LocalDate.of(2024, 3, 11), StatisticsCalculator.rangeOf(Period.WEEK, LocalDate.of(2024, 3, 17)).start)
        assertEquals(LocalDate.of(2024, 3, 11), StatisticsCalculator.rangeOf(Period.WEEK, LocalDate.of(2024, 3, 11)).start)
    }

    @Test fun monthAndYearRanges() {
        val m = StatisticsCalculator.rangeOf(Period.MONTH, LocalDate.of(2024, 2, 10))
        assertEquals(LocalDate.of(2024, 2, 1), m.start); assertEquals(LocalDate.of(2024, 2, 29), m.end)
        val y = StatisticsCalculator.rangeOf(Period.YEAR, today)
        assertEquals(LocalDate.of(2024, 1, 1), y.start); assertEquals(LocalDate.of(2024, 12, 31), y.end)
    }

    @Test fun previousRanges() {
        val w = StatisticsCalculator.previousRangeOf(Period.WEEK, today)
        assertEquals(LocalDate.of(2024, 3, 4), w.start); assertEquals(LocalDate.of(2024, 3, 10), w.end)
        val m = StatisticsCalculator.previousRangeOf(Period.MONTH, LocalDate.of(2024, 3, 12))
        assertEquals(LocalDate.of(2024, 2, 1), m.start); assertEquals(LocalDate.of(2024, 2, 29), m.end)
        val jan = StatisticsCalculator.previousRangeOf(Period.MONTH, LocalDate.of(2024, 1, 5))
        assertEquals(LocalDate.of(2023, 12, 1), jan.start)
        val y = StatisticsCalculator.previousRangeOf(Period.YEAR, today)
        assertEquals(LocalDate.of(2023, 1, 1), y.start); assertEquals(LocalDate.of(2023, 12, 31), y.end)
    }

    @Test fun weekHasSevenBarsWithVietnameseLabelsAndTotals() {
        val txs = listOf(
            exp(100_000, LocalDate.of(2024, 3, 11)),   // T2
            exp(50_000, LocalDate.of(2024, 3, 11)),    // T2
            exp(80_000, LocalDate.of(2024, 3, 12)),    // T3 (hôm nay)
            exp(999_000, LocalDate.of(2024, 3, 10)),   // tuần trước, không tính
            inc(5_000_000, LocalDate.of(2024, 3, 12)), // thu nhập không tính vào chi
        )
        val s = StatisticsCalculator.compute(txs, Period.WEEK, today)
        assertEquals(listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN"), s.buckets.map { it.label })
        assertEquals(listOf(150_000L, 80_000L, 0L, 0L, 0L, 0L, 0L), s.buckets.map { it.total })
        assertEquals(230_000L, s.total)
        assertEquals(listOf(false, true, false, false, false, false, false), s.buckets.map { it.isCurrent })
        assertEquals(3, s.transactionCount)
    }

    @Test fun monthUsesSevenDayBlocks() {
        val s = StatisticsCalculator.compute(
            listOf(exp(10, LocalDate.of(2024, 3, 1)), exp(20, LocalDate.of(2024, 3, 7)), exp(30, LocalDate.of(2024, 3, 8)),
                exp(40, LocalDate.of(2024, 3, 31))),
            Period.MONTH, today,
        )
        assertEquals(listOf("1-7", "8-14", "15-21", "22-28", "29-31"), s.buckets.map { it.label })
        assertEquals(listOf(30L, 30L, 0L, 0L, 40L), s.buckets.map { it.total })
        assertEquals(100L, s.total)
        assertTrue(s.buckets[1].isCurrent) // 12/3 nằm trong 8-14
    }

    @Test fun februaryNonLeapHasFourBlocksLeapHasFive() {
        val feb23 = StatisticsCalculator.compute(emptyList(), Period.MONTH, LocalDate.of(2023, 2, 10))
        assertEquals(listOf("1-7", "8-14", "15-21", "22-28"), feb23.buckets.map { it.label })
        val feb24 = StatisticsCalculator.compute(emptyList(), Period.MONTH, LocalDate.of(2024, 2, 10))
        assertEquals("29", feb24.buckets.last().label)
    }

    @Test fun yearHasTwelveMonths() {
        val s = StatisticsCalculator.compute(
            listOf(exp(500, LocalDate.of(2024, 1, 31)), exp(700, LocalDate.of(2024, 3, 1)), exp(900, LocalDate.of(2023, 12, 31))),
            Period.YEAR, today,
        )
        assertEquals((1..12).map { "T$it" }, s.buckets.map { it.label })
        assertEquals(500L, s.buckets[0].total)
        assertEquals(700L, s.buckets[2].total)
        assertEquals(1200L, s.total)
        assertTrue(s.buckets[2].isCurrent)
    }

    @Test fun categorySharesSortedWithPercent() {
        val d = LocalDate.of(2024, 3, 12)
        val s = StatisticsCalculator.compute(
            listOf(exp(360_000, d, "food"), exp(240_000, d, "shopping"), exp(120_000, d, "transport"),
                exp(240_000, d, "bills")),
            Period.WEEK, today,
        )
        assertEquals(listOf("food", "bills", "shopping", "transport"), s.categories.map { it.categoryId }) // hòa -> theo id
        assertEquals(listOf(38, 25, 25, 13), s.categories.map { it.percent })
        assertEquals(960_000L, s.total)
    }

    @Test fun emptyDataGivesZeroAndNoCategories() {
        val s = StatisticsCalculator.compute(emptyList(), Period.WEEK, today)
        assertEquals(0L, s.total)
        assertTrue(s.categories.isEmpty())
        assertNull(s.changePercent)
    }

    @Test fun comparisonIsLikeForLikeNotWholePreviousWeek() {
        // Hôm nay là thứ Ba: kỳ này = T2..T3, kỳ trước = T2..T3 tuần trước.
        val (cur, prev) = StatisticsCalculator.comparisonRanges(Period.WEEK, today)
        assertEquals(LocalDate.of(2024, 3, 11), cur.start); assertEquals(today, cur.end)
        assertEquals(LocalDate.of(2024, 3, 4), prev.start); assertEquals(LocalDate.of(2024, 3, 5), prev.end)
        val txs = listOf(
            exp(100_000, LocalDate.of(2024, 3, 11)), exp(100_000, LocalDate.of(2024, 3, 12)),
            exp(150_000, LocalDate.of(2024, 3, 4)), exp(150_000, LocalDate.of(2024, 3, 5)),
            exp(5_000_000, LocalDate.of(2024, 3, 9)), // cuối tuần trước: không được lọt vào so sánh
        )
        val s = StatisticsCalculator.compute(txs, Period.WEEK, today)
        assertEquals(300_000L, s.previousTotal)
        assertEquals(-33, s.changePercent) // 200k so với 300k
    }

    @Test fun monthComparisonClampsToShorterPreviousMonth() {
        val (cur, prev) = StatisticsCalculator.comparisonRanges(Period.MONTH, LocalDate.of(2024, 3, 31))
        assertEquals(31, cur.days.toInt())
        assertEquals(LocalDate.of(2024, 2, 29), prev.end) // tháng 2/2024 chỉ có 29 ngày
    }

    @Test fun percentChange() {
        assertNull(StatisticsCalculator.percentChange(100, 0))
        assertEquals(0, StatisticsCalculator.percentChange(100, 100))
        assertEquals(50, StatisticsCalculator.percentChange(150, 100))
        assertEquals(-100, StatisticsCalculator.percentChange(0, 100))
        assertEquals(-4, StatisticsCalculator.percentChange(960, 1000))
    }

    @Test fun budgetDerivedFromMonthly() {
        assertEquals(1_250_000L, StatisticsCalculator.budgetForPeriod(5_000_000, Period.WEEK))
        assertEquals(5_000_000L, StatisticsCalculator.budgetForPeriod(5_000_000, Period.MONTH))
        assertEquals(60_000_000L, StatisticsCalculator.budgetForPeriod(5_000_000, Period.YEAR))
    }

    @Test fun budgetStatusUsedRemainingProgress() {
        val stats = StatisticsCalculator.compute(listOf(exp(960_000, LocalDate.of(2024, 3, 12))), Period.WEEK, today)
        val b = StatisticsCalculator.budgetStatus(5_000_000, stats)!!
        assertEquals(1_250_000L, b.budget); assertEquals(960_000L, b.used)
        assertEquals(290_000L, b.remaining); assertEquals(76, b.progress)
        assertTrue(!b.isOver)
    }

    @Test fun budgetOverIsCappedAt100AndNegativeRemaining() {
        val b = BudgetStatus(1_000, 1_500)
        assertTrue(b.isOver); assertEquals(100, b.progress); assertEquals(-500L, b.remaining)
    }

    @Test fun noBudgetMeansNull() {
        val stats = StatisticsCalculator.compute(emptyList(), Period.MONTH, today)
        assertNull(StatisticsCalculator.budgetStatus(null, stats))
        assertNull(StatisticsCalculator.budgetStatus(0, stats))
    }

    @Test fun lastMonthsTotalsCrossesYearBoundary() {
        val txs = listOf(
            exp(100, LocalDate.of(2023, 11, 30)), exp(200, LocalDate.of(2024, 1, 1)),
            exp(50, LocalDate.of(2024, 3, 12)), inc(999, LocalDate.of(2024, 3, 1)),
            exp(7, LocalDate.of(2023, 9, 30)), // ngoài 6 tháng gần nhất
        )
        val r = StatisticsCalculator.lastMonthsTotals(txs, today, 6)
        assertEquals(listOf(10, 11, 12, 1, 2, 3), r.map { it.first.monthValue })
        assertEquals(listOf(0L, 100L, 0L, 200L, 0L, 50L), r.map { it.second })
    }
}
