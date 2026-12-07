package com.example.spendly.domain.nlp

import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ExpenseParserTest {
    private val today = LocalDate.of(2024, 3, 12)

    private fun amount(text: String): Long? = ExpenseParser.parse(text, today)?.amount

    @Test fun designExamples() {
        val a = ExpenseParser.parse("ăn sáng bốn lăm nghìn", today)!!
        assertEquals(45_000L, a.amount); assertEquals("Ăn sáng", a.title); assertEquals("food", a.categoryId)
        assertEquals(Confidence.HIGH, a.confidence); assertEquals(today, a.date); assertFalse(a.isLarge)

        val b = ExpenseParser.parse("Trưa nay ăn bún bò 45k", today)!!
        assertEquals(45_000L, b.amount); assertEquals("Ăn bún bò", b.title); assertEquals("food", b.categoryId)

        assertEquals(30_000L, amount("cà phê 30k"))

        val c = ExpenseParser.parse("một củ rưỡi tiền trọ", today)!!
        assertEquals(1_500_000L, c.amount); assertEquals("Tiền trọ", c.title); assertEquals("bills", c.categoryId)
        assertTrue(c.isLarge)
    }

    @Test fun digitForms() {
        assertEquals(45_000L, amount("phở 45k"))
        assertEquals(45_000L, amount("phở 45K"))
        assertEquals(45_000L, amount("phở 45 k"))
        assertEquals(45_000L, amount("phở 45 nghìn"))
        assertEquals(45_000L, amount("phở 45.000"))
        assertEquals(45_000L, amount("phở 45.000đ"))
        assertEquals(45_000L, amount("phở 45000"))
        assertEquals(1_250_000L, amount("sửa xe 1.250.000"))
        assertEquals(1_500_000L, amount("tiền trọ 1,5tr"))
        assertEquals(1_500_000L, amount("tiền trọ 1.5 triệu"))
        assertEquals(1_200_000L, amount("tiền trọ 1tr2"))
        assertEquals(2_500_000L, amount("laptop 2 triệu rưỡi"))
        assertEquals(2_500L, amount("kẹo 2.5k"))
        assertEquals(3_000_000_000L, amount("ba tỷ"))
    }

    @Test fun wordForms() {
        assertEquals(35_000L, amount("ba mươi lăm nghìn tiền xăng"))
        assertEquals(15_000L, amount("mười lăm nghìn gửi xe"))
        assertEquals(10_000L, amount("mười nghìn gửi xe"))
        assertEquals(200_000L, amount("hai trăm nghìn tiền điện"))
        assertEquals(250_000L, amount("hai trăm năm mươi nghìn tiền điện"))
        assertEquals(205_000L, amount("hai trăm linh năm nghìn"))
        assertEquals(1_000_000L, amount("một triệu tiền nước"))
        assertEquals(1_200_000L, amount("một triệu hai tiền nhà"))
        assertEquals(1_200_000L, amount("một triệu hai trăm tiền nhà"))
        assertEquals(2_000_000L, amount("hai củ"))
        assertEquals(2_500L, amount("hai nghìn rưỡi"))
        assertEquals(2_500L, amount("hai nghìn năm trăm"))
        assertEquals(1_200_000L, amount("1 triệu 2"))
    }

    @Test fun bareNumberIsAssumedThousandsWithMediumConfidence() {
        val p = ExpenseParser.parse("ăn trưa 45", today)!!
        assertEquals(45_000L, p.amount); assertEquals(Confidence.MEDIUM, p.confidence)
        assertEquals(500_000L, amount("năm trăm"))
    }

    @Test fun quantityIsNotAmount() {
        assertEquals(30_000L, amount("2 ly cà phê 30k"))
        assertEquals(30_000L, amount("mua hai cái bánh 30k"))
        assertEquals(20_000L, amount("mua củ cải 20k"))
        assertEquals(20_000L, amount("mua lê 20k"))
        assertEquals(45_000L, amount("đi làm về ăn từ 45k"))
    }

    @Test fun ordinaryWordsAreNotNumbers() {
        assertNull(amount("đi làm"))
        assertNull(amount("ba đi chợ"))
        assertNull(amount("mình vừa ăn một tí"))
        assertNull(amount(""))
        assertNull(amount("hôm nay trời đẹp"))
    }

    @Test fun multipleAmountsTakeFirstWithLowConfidence() {
        val p = ExpenseParser.parse("ăn 45k cà phê 30k", today)!!
        assertEquals(45_000L, p.amount); assertEquals(Confidence.LOW, p.confidence)
    }

    @Test fun relativeAndExplicitDates() {
        assertEquals(today.minusDays(1), ExpenseParser.parse("tối qua trà sữa 38k", today)!!.date)
        assertEquals(today.minusDays(1), ExpenseParser.parse("hôm qua trà sữa 38k", today)!!.date)
        assertEquals(today.minusDays(2), ExpenseParser.parse("hôm kia trà sữa 38k", today)!!.date)
        assertEquals(today, ExpenseParser.parse("sáng nay trà sữa 38k", today)!!.date)
        assertEquals(LocalDate.of(2024, 3, 5), ExpenseParser.parse("ngày 5 trà sữa 38k", today)!!.date)
        assertEquals(LocalDate.of(2024, 2, 20), ExpenseParser.parse("ngày 20 trà sữa 38k", today)!!.date) // 20/3 chưa tới => tháng trước
        assertEquals(LocalDate.of(2024, 3, 8), ExpenseParser.parse("8/3 hoa 150k", today)!!.date)
        assertEquals(LocalDate.of(2023, 12, 25), ExpenseParser.parse("25/12 quà 200k", today)!!.date) // chưa tới trong năm => năm trước
        assertEquals(LocalDate.of(2024, 1, 1), ExpenseParser.parse("1/1/2024 pizza 100k", today)!!.date)
    }

    @Test fun dateNumbersAreNotAmounts() {
        assertEquals(38_000L, amount("ngày 5 trà sữa 38k"))
        val p = ExpenseParser.parse("12/3 phở 45k", today)!!
        assertEquals(45_000L, p.amount); assertEquals("Phở", p.title)
    }

    @Test fun categoriesByKeyword() {
        fun cat(t: String) = ExpenseParser.parse(t, today)!!.categoryId
        assertEquals("transport", cat("đổ xăng 50k"))
        assertEquals("transport", cat("grab đi học 35k"))
        assertEquals("bills", cat("tiền điện 450k"))
        assertEquals("bills", cat("tiền nước 90k"))
        assertEquals("food", cat("mua nước 10k"))
        assertEquals("shopping", cat("mua giáo trình 220k"))
        assertEquals("shopping", cat("mua quần 200k"))
        assertEquals("entertainment", cat("xem phim 90k"))
        assertNull(cat("việc linh tinh 10k"))
    }

    @Test fun incomeIsDetected() {
        val p = ExpenseParser.parse("nhận lương 10 triệu", today)!!
        assertEquals(TransactionType.INCOME, p.type); assertEquals("salary", p.categoryId); assertEquals(10_000_000L, p.amount)
        assertEquals("bonus", ExpenseParser.parse("thưởng tết 2 triệu", today)!!.categoryId)
        assertEquals("gift", ExpenseParser.parse("được tặng 500k", today)!!.categoryId)
        assertEquals("gift", ExpenseParser.parse("nhận lì xì 200k", today)!!.categoryId)
    }

    @Test fun customCategoryByNameWins() {
        val book = CategoryBook.DEFAULT.withAdded("c1", "Thú cưng", TransactionType.EXPENSE, "#FF7675", "🐶").getOrThrow()
        val p = ExpenseParser.parse("mua cát cho thú cưng 120k", today, book)!!
        assertEquals("c1", p.categoryId)
    }

    @Test fun categoryMissingFromBookIsNotGuessed() {
        val book = CategoryBook(CategoryBook.DEFAULT.categories.filter { it.id != "food" })
        assertNull(ExpenseParser.parse("phở 45k", today, book)!!.categoryId)
    }

    @Test fun titleStripsFillerAndKeepsContent() {
        assertEquals("Ăn phở", ExpenseParser.parse("tôi vừa ăn phở 45k nhé", today)!!.title)
        assertEquals("Ăn tối bạn", ExpenseParser.parse("ăn tối với bạn 150k", today)!!.title)
        assertNull(ExpenseParser.parse("45k", today)!!.title)
        assertEquals("Cà phê", ExpenseParser.parse("45k cà phê", today)!!.title)
    }
}
