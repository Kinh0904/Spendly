package com.example.spendly.domain.transaction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CategoryBookTest {
    private val book = CategoryBook.DEFAULT
    private fun err(r: Result<CategoryBook>) = (r.exceptionOrNull() as? CategoryException)?.error

    @Test fun addPlacesNewBeforeOther() {
        val b = book.withAdded("c1", " Thú cưng ", TransactionType.EXPENSE, "#FF7675", "🐶").getOrThrow()
        val names = b.forType(TransactionType.EXPENSE).map { it.name }
        assertEquals("Thú cưng", names[names.size - 2]); assertEquals("Khác", names.last())
        assertEquals("🐶", b.byId("c1")!!.emoji)
        assertEquals(book.forType(TransactionType.INCOME), b.forType(TransactionType.INCOME))
    }

    @Test fun nameValidation() {
        assertEquals(CategoryError.NAME_EMPTY, err(book.withAdded("c", "  ", TransactionType.EXPENSE, "#000", "")))
        assertEquals(CategoryError.NAME_TOO_LONG, err(book.withAdded("c", "a".repeat(21), TransactionType.EXPENSE, "#000", "")))
        assertEquals(CategoryError.NAME_DUPLICATE, err(book.withAdded("c", "an uong", TransactionType.EXPENSE, "#000", ""))) // không phân biệt dấu/hoa thường
        assertTrue(book.withAdded("c", "Ăn uống", TransactionType.INCOME, "#000", "").isSuccess) // trùng tên nhưng khác loại thì được
    }

    @Test fun updateKeepsIdAndAllowsSameName() {
        val b = book.withUpdated("food", "Ăn uống", "#111111", "🍜").getOrThrow()
        assertEquals("#111111", b.byId("food")!!.colorHex); assertEquals("🍜", b.byId("food")!!.emoji)
        assertEquals(CategoryError.NAME_DUPLICATE, err(book.withUpdated("food", "Mua sắm", "#000", "")))
        assertEquals(CategoryError.NOT_FOUND, err(book.withUpdated("nope", "X", "#000", "")))
    }

    @Test fun removeNeedsValidTargetAndKeepsOneCategory() {
        val b = book.withRemoved("shopping", "other").getOrThrow()
        assertNull(b.byId("shopping"))
        assertEquals(CategoryError.SAME_TARGET, err(book.withRemoved("food", "food")))
        assertEquals(CategoryError.NOT_FOUND, err(book.withRemoved("food", "salary"))) // khác loại
        assertEquals(CategoryError.NOT_FOUND, err(book.withRemoved("ghost", "other")))
        val two = CategoryBook(listOf(book.byId("food")!!, book.byId("other")!!))
        assertEquals(1, two.withRemoved("food", "other").getOrThrow().forType(TransactionType.EXPENSE).size)
    }

    @Test fun unknownIdFallsBackToLastOfType() {
        assertEquals("other", book.byIdOrOther("deleted", TransactionType.EXPENSE).id)
        assertEquals("other_income", book.byIdOrOther("deleted", TransactionType.INCOME).id)
        assertEquals("other", CategoryBook(emptyList()).byIdOrOther("x", TransactionType.EXPENSE).id)
    }
}

class BudgetCalculatorTest {
    private val today = LocalDate.of(2024, 3, 12)
    private fun exp(a: Long, d: LocalDate, c: String) = Transaction(userId = "u", type = TransactionType.EXPENSE, amount = a, categoryId = c, title = "t", date = d)

    @Test fun statusesUseCurrentMonthOnlyAndSortByPercent() {
        val txs = listOf(
            exp(1_800_000, LocalDate.of(2024, 3, 2), "food"), exp(870_000, LocalDate.of(2024, 3, 3), "shopping"),
            exp(600_000, LocalDate.of(2024, 3, 4), "bills"), exp(999_999, LocalDate.of(2024, 2, 28), "bills"),
            Transaction(userId = "u", type = TransactionType.INCOME, amount = 9_000_000, categoryId = "salary", title = "l", date = today),
        )
        val limits = mapOf("food" to 2_000_000L, "shopping" to 800_000L, "bills" to 1_000_000L, "transport" to 700_000L, "ghost" to 5L, "salary" to 1L)
        val s = BudgetCalculator.categoryStatuses(txs, limits, today, CategoryBook.DEFAULT)
        assertEquals(listOf("shopping", "food", "bills", "transport"), s.map { it.category.id })
        assertEquals(listOf(108, 90, 60, 0), s.map { it.percent })
        assertEquals(listOf(LimitLevel.OVER, LimitLevel.NEAR, LimitLevel.SAFE, LimitLevel.SAFE), s.map { it.level })
        assertEquals(70_000L, s[0].overBy)
        assertEquals(listOf("shopping"), BudgetCalculator.overLimit(s).map { it.category.id })
    }

    @Test fun levelBoundaries() {
        assertEquals(LimitLevel.SAFE, BudgetCalculator.levelOf(79)); assertEquals(LimitLevel.NEAR, BudgetCalculator.levelOf(80))
        assertEquals(LimitLevel.NEAR, BudgetCalculator.levelOf(99)); assertEquals(LimitLevel.OVER, BudgetCalculator.levelOf(100))
    }

    @Test fun zeroOrNegativeLimitIgnored() {
        assertTrue(BudgetCalculator.categoryStatuses(emptyList(), mapOf("food" to 0L, "bills" to -5L), today, CategoryBook.DEFAULT).isEmpty())
    }
}

class RegretCalculatorTest {
    private val today = LocalDate.of(2024, 3, 12)
    private var id = 1L
    private fun exp(a: Long, d: LocalDate, c: String, w: Worth = Worth.NONE, r: String = "") =
        Transaction(id++, "u", TransactionType.EXPENSE, a, c, "t", "", d, w, r)

    @Test fun pendingReviewsAreRecentUnreviewedExpensesBeforeToday() {
        val list = listOf(
            exp(10, today, "food"),                             // hôm nay: chưa nhắc
            exp(20, today.minusDays(1), "food"),                // hôm qua: có
            exp(30, today.minusDays(7), "food"),                // 7 ngày trước: có (biên)
            exp(40, today.minusDays(8), "food"),                // quá cũ
            exp(50, today.minusDays(2), "food", Worth.GOOD),    // đã đánh giá
            Transaction(id++, "u", TransactionType.INCOME, 60, "salary", "l", "", today.minusDays(1)),
        )
        assertEquals(listOf(20L, 30L), RegretCalculator.pendingReviews(list, today).map { it.amount })
    }

    @Test fun summaryCountsRegretsReasonsAndCategories() {
        val range = StatisticsCalculator.rangeOf(Period.MONTH, today)
        val list = listOf(
            exp(38_000, LocalDate.of(2024, 3, 11), "food", Worth.REGRET, "Bốc đồng|Giá cao"),
            exp(200_000, LocalDate.of(2024, 3, 5), "shopping", Worth.REGRET, "Bốc đồng"),
            exp(62_000, LocalDate.of(2024, 3, 6), "food", Worth.GOOD),
            exp(700_000, LocalDate.of(2024, 3, 7), "bills"),
            exp(999, LocalDate.of(2024, 2, 7), "food", Worth.REGRET, "Khác"), // ngoài tháng
        )
        val s = RegretCalculator.summarize(list, range)
        assertEquals(3, s.reviewedCount); assertEquals(2, s.regretCount)
        assertEquals(238_000L, s.regretTotal); assertEquals(1_000_000L, s.expenseTotal)
        assertEquals(24, s.regretPercent)
        assertEquals(listOf("Bốc đồng" to 2, "Giá cao" to 1), s.topReasons)
        assertEquals(listOf("shopping" to 200_000L, "food" to 38_000L), s.topCategories)
    }

    @Test fun emptySummaryHasNoPercent() {
        assertNull(RegretCalculator.summarize(emptyList(), StatisticsCalculator.rangeOf(Period.MONTH, today)).regretPercent)
    }
}

class CsvExporterTest {
    private val d = LocalDate.of(2024, 3, 12)

    @Test fun headerBomAndRowsSortedByDate() {
        val a = Transaction(2, "u", TransactionType.EXPENSE, 45_000, "food", "Phở", "", d, Worth.GOOD)
        val b = Transaction(1, "u", TransactionType.INCOME, 5_000_000, "salary", "Lương", "tháng 3", d.minusDays(1))
        val csv = CsvExporter.toCsv(listOf(a, b), CategoryBook.DEFAULT)
        val lines = csv.removePrefix("﻿").split("\r\n")
        assertTrue(csv.startsWith("﻿"))
        assertEquals(CsvExporter.HEADER, lines[0])
        assertEquals("2024-03-11,Thu,Lương,Lương,5000000,tháng 3,", lines[1])
        assertEquals("2024-03-12,Chi,Ăn uống,Phở,45000,,Đáng", lines[2])
        assertEquals("", lines[3])
    }

    @Test fun escapesCommasQuotesNewlinesAndFormulas() {
        assertEquals("\"a,b\"", CsvExporter.escape("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", CsvExporter.escape("say \"hi\""))
        assertEquals("\"x\ny\"", CsvExporter.escape("x\ny"))
        assertEquals("'=SUM(A1)", CsvExporter.escape("=SUM(A1)"))
        assertEquals("'-5", CsvExporter.escape("-5"))
        assertEquals("'@cmd", CsvExporter.escape("@cmd"))
        assertEquals("bình thường", CsvExporter.escape("bình thường"))
        assertFalse(CsvExporter.toCsv(emptyList(), CategoryBook.DEFAULT).contains("null"))
    }
}

class HeaderLabelsTest {
    @Test fun headerDateUsesVietnameseWeekday() {
        assertEquals("Thứ Ba, 12 thg 3, 2024", DateLabels.headerDate(LocalDate.of(2024, 3, 12)))
        assertEquals("Chủ nhật, 17 thg 3, 2024", DateLabels.headerDate(LocalDate.of(2024, 3, 17)))
    }

    @Test fun daySegmentBoundaries() {
        assertEquals("🌙 Buổi tối", DateLabels.daySegment(4))
        assertEquals("☀️ Buổi sáng", DateLabels.daySegment(5))
        assertEquals("🌤️ Buổi trưa", DateLabels.daySegment(11))
        assertEquals("🌇 Buổi chiều", DateLabels.daySegment(13))
        assertEquals("🌙 Buổi tối", DateLabels.daySegment(18))
        assertEquals("🌙 Buổi tối", DateLabels.daySegment(23))
    }

    @Test fun daySegmentNameHasNoEmoji() {
        assertEquals("Buổi sáng", DateLabels.daySegmentName(7))
        assertEquals("Buổi trưa", DateLabels.daySegmentName(12))
        assertEquals("Buổi chiều", DateLabels.daySegmentName(15))
        assertEquals("Buổi tối", DateLabels.daySegmentName(21))
        assertEquals(true, DateLabels.isDaytime(5))
        assertEquals(true, DateLabels.isDaytime(17))
        assertEquals(false, DateLabels.isDaytime(18))
        assertEquals(false, DateLabels.isDaytime(4))
    }
}
