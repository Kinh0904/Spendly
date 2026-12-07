package com.example.spendly.domain.transaction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SampleDataTest {
    private val today = LocalDate.of(2024, 3, 20)
    private val txs = SampleData.generate("u1", today)
    private val book = CategoryBook.DEFAULT

    @Test fun deterministicAndMarked() {
        assertEquals(txs, SampleData.generate("u1", today))
        assertTrue(txs.isNotEmpty())
        assertTrue(txs.all { it.note == SampleData.NOTE && it.userId == "u1" && it.amount > 0 })
    }

    @Test fun coversThreeMonthsAndNothingInTheFuture() {
        assertFalse(txs.any { it.date.isAfter(today) })
        assertEquals(LocalDate.of(2024, 1, 1), txs.minOf { it.date }.withDayOfMonth(1))
        assertTrue(txs.any { it.date.monthValue == 3 } && txs.any { it.date.monthValue == 2 } && txs.any { it.date.monthValue == 1 })
    }

    @Test fun usesOnlyExistingCategoriesOfRightType() {
        assertTrue(txs.all { book.byId(it.categoryId)?.type == it.type })
        assertTrue(SampleData.CATEGORY_LIMITS.keys.all { book.byId(it)?.type == TransactionType.EXPENSE })
    }

    @Test fun earlyInMonthStillValid() {
        for (d in listOf(1, 2, 3)) {
            val t = LocalDate.of(2024, 3, d)
            val list = SampleData.generate("u", t)
            assertTrue(list.none { it.date.isAfter(t) })
            assertTrue(list.isNotEmpty())
        }
    }

    @Test fun recentExpensesAreLeftForReviewPrompt() {
        assertTrue(txs.none { it.worth != Worth.NONE && it.date.isAfter(today.minusDays(8)) })
        assertTrue(RegretCalculator.pendingReviews(txs, today).isNotEmpty())
        assertTrue(txs.any { it.worth == Worth.REGRET } && txs.any { it.worth == Worth.GOOD })
    }

    @Test fun monthlyTotalsAreRealisticAndShoppingExceedsLimitThisMonth() {
        val prev = txs.filter { it.type == TransactionType.EXPENSE && it.date.monthValue == 2 }.sumOf { it.amount }
        assertTrue("tháng trước $prev", prev in 3_000_000L..SampleData.MONTHLY_BUDGET)
        val over = BudgetCalculator.overLimit(BudgetCalculator.categoryStatuses(txs, SampleData.CATEGORY_LIMITS, today, book))
        assertEquals(listOf("shopping"), over.map { it.category.id })
    }
}
