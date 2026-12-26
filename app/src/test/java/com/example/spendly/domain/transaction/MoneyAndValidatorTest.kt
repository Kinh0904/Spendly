package com.example.spendly.domain.transaction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MoneyAndValidatorTest {
    private val today = LocalDate.of(2024, 3, 12)

    @Test fun formatGroupsWithDots() {
        assertEquals("0", MoneyFormat.group(0))
        assertEquals("999", MoneyFormat.group(999))
        assertEquals("1.000", MoneyFormat.group(1000))
        assertEquals("1.234.567", MoneyFormat.group(1234567))
        assertEquals("-80.000", MoneyFormat.group(-80000))
        assertEquals("960.000 đ", MoneyFormat.vnd(960000))
    }

    @Test fun signedShowsPlusMinus() {
        assertEquals("-80.000 đ", MoneyFormat.signed(80000, TransactionType.EXPENSE))
        assertEquals("+5.000.000 đ", MoneyFormat.signed(5000000, TransactionType.INCOME))
    }

    @Test fun parseKeepsDigitsOnly() {
        assertEquals(45000L, MoneyFormat.parse("45.000"))
        assertEquals(45000L, MoneyFormat.parse("45,000 đ"))
        assertEquals(45000L, MoneyFormat.parse(" 45000 "))
        assertNull(MoneyFormat.parse(""))
        assertNull(MoneyFormat.parse("abc"))
        assertNull(MoneyFormat.parse("0"))
        assertNull(MoneyFormat.parse("000"))
        assertNull(MoneyFormat.parse("9999999999999")) // 13 chữ số
        assertNull(MoneyFormat.parse("100000000001"))  // vượt trần 100 tỷ
        assertEquals(MoneyFormat.MAX_AMOUNT, MoneyFormat.parse("100000000000"))
    }

    @Test fun validatorAcceptsGoodInput() {
        val expense = TransactionValidator.validate("45.000", "  Ăn sáng ", "", today, today, "food", TransactionType.EXPENSE)
        assertTrue(expense.isValid)
        assertEquals(45000L, expense.amount)
        assertEquals("Ăn sáng", expense.title)

        val income = TransactionValidator.validate("5.000.000", "Lương tháng", "", today, today, "salary", TransactionType.INCOME)
        assertTrue(income.isValid)
        assertEquals(5_000_000L, income.amount)
    }

    @Test fun validatorRejectsEmptyZeroOrNegativeAmount() {
        assertTrue(TxFormError.AMOUNT_EMPTY in TransactionValidator.validate("", "Ăn trưa", "", today, today, "food", TransactionType.EXPENSE).errors)
        assertTrue(TxFormError.AMOUNT_EMPTY in TransactionValidator.validate("abc", "Ăn trưa", "", today, today, "food", TransactionType.EXPENSE).errors)
        assertTrue(TxFormError.AMOUNT_INVALID in TransactionValidator.validate("0", "Ăn trưa", "", today, today, "food", TransactionType.EXPENSE).errors)
        assertTrue(TxFormError.AMOUNT_INVALID in TransactionValidator.validate("-50000", "Ăn trưa", "", today, today, "food", TransactionType.EXPENSE).errors)
        assertTrue(TxFormError.AMOUNT_INVALID in TransactionValidator.validate("999999999999999", "Ăn trưa", "", today, today, "food", TransactionType.EXPENSE).errors)
    }

    @Test fun validatorRejectsBlankTitle() {
        val empty = TransactionValidator.validate("45000", "", "", today, today, "food", TransactionType.EXPENSE)
        val spaces = TransactionValidator.validate("45000", "   ", "", today, today, "food", TransactionType.EXPENSE)
        assertFalse(empty.isValid)
        assertTrue(TxFormError.TITLE_EMPTY in empty.errors)
        assertFalse(spaces.isValid)
        assertTrue(TxFormError.TITLE_EMPTY in spaces.errors)
    }

    @Test fun validatorRejectsInvalidOrWrongTypeCategory() {
        val emptyCat = TransactionValidator.validate("45000", "Ăn trưa", "", today, today, "", TransactionType.EXPENSE)
        val unknownCat = TransactionValidator.validate("45000", "Ăn trưa", "", today, today, "khong_ton_tai", TransactionType.EXPENSE)
        val incomeCatForExpense = TransactionValidator.validate("45000", "Ăn trưa", "", today, today, "salary", TransactionType.EXPENSE)
        val expenseCatForIncome = TransactionValidator.validate("5000000", "Lương", "", today, today, "food", TransactionType.INCOME)

        assertTrue(TxFormError.CATEGORY_INVALID in emptyCat.errors)
        assertTrue(TxFormError.CATEGORY_INVALID in unknownCat.errors)
        assertTrue(TxFormError.CATEGORY_INVALID in incomeCatForExpense.errors)
        assertTrue(TxFormError.CATEGORY_INVALID in expenseCatForIncome.errors)
    }

    @Test fun validatorChecksLengthsAndDate() {
        val longTitle = "a".repeat(61)
        val longNote = "b".repeat(201)
        val r = TransactionValidator.validate("10", longTitle, longNote, today.plusDays(400), today, "food", TransactionType.EXPENSE)
        assertEquals(setOf(TxFormError.TITLE_TOO_LONG, TxFormError.NOTE_TOO_LONG, TxFormError.DATE_TOO_FAR), r.errors)
        assertFalse(r.isValid)
        assertTrue(TransactionValidator.validate("10", "a".repeat(60), "b".repeat(200), today.plusDays(366), today, "food", TransactionType.EXPENSE).isValid)
    }

    @Test fun emptyTitleFallsBackToCategoryName() {
        val food = Categories.byId("food")!!
        assertEquals("Ăn uống", TransactionValidator.resolveTitle("   ", food))
        assertEquals("Phở", TransactionValidator.resolveTitle(" Phở ", food))
    }

    @Test fun unknownCategoryFallsBackToOtherOfSameType() {
        assertEquals("other", Categories.byIdOrOther("zzz", TransactionType.EXPENSE).id)
        assertEquals("other_income", Categories.byIdOrOther("zzz", TransactionType.INCOME).id)
    }

    @Test fun categoryIdsAreUnique() {
        assertEquals(Categories.all.size, Categories.all.map { it.id }.toSet().size)
    }
}

class MoneyCompactAndDateLabelTest {
    @Test fun compactMatchesDesignExamples() {
        assertEquals("3,85 triệu đ", MoneyFormat.compact(3_850_000))
        assertEquals("160 nghìn đ", MoneyFormat.compact(160_000))
        assertEquals("4,25 triệu đ", MoneyFormat.compact(4_250_000))
        assertEquals("1 triệu đ", MoneyFormat.compact(1_000_000))
        assertEquals("3,8 triệu đ", MoneyFormat.compact(3_800_000))
        assertEquals("500 đ", MoneyFormat.compact(500))
        assertEquals("0 đ", MoneyFormat.compact(0))
        assertEquals("2,5 tỷ đ", MoneyFormat.compact(2_500_000_000))
    }

    @Test fun relativeDateLabels() {
        val today = java.time.LocalDate.of(2024, 3, 12)
        assertEquals("Hôm nay", DateLabels.relative(today, today))
        assertEquals("Hôm qua", DateLabels.relative(today.minusDays(1), today))
        assertEquals("10/03/2024", DateLabels.relative(today.minusDays(2), today))
        assertEquals("05/01/2025", DateLabels.full(java.time.LocalDate.of(2025, 1, 5)))
    }
}