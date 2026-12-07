package com.example.spendly.domain.nlp

import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.Transaction
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.domain.transaction.Worth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AssistantEngineTest {
    private val today = LocalDate.of(2024, 3, 12)
    private var nextId = 1L
    private fun tx(amount: Long, date: LocalDate, cat: String, title: String = "t", worth: Worth = Worth.NONE, reasons: String = "") =
        Transaction(nextId++, "u", TransactionType.EXPENSE, amount, cat, title, "", date, worth, reasons)

    private val data = listOf(
        tx(1_450_000, LocalDate.of(2024, 3, 3), "food"),
        tx(930_000, LocalDate.of(2024, 3, 5), "shopping"),
        tx(690_000, LocalDate.of(2024, 3, 8), "bills"),
        tx(80_000, LocalDate.of(2024, 3, 12), "food", "Ăn trưa"),
        tx(1_000_000, LocalDate.of(2024, 2, 4), "food"),
    )

    private fun ctx(txs: List<Transaction> = data, budget: Long? = 5_000_000, limits: Map<String, Long> = emptyMap()) =
        AssistantContext(txs, budget, limits, CategoryBook.DEFAULT, today)

    private fun ask(q: String, c: AssistantContext = ctx()) = AssistantEngine.reply(q, c)

    @Test fun logsExpenseFromSentence() {
        val r = ask("Trưa nay ăn bún bò 45k")
        val d = r.draft
        assertNotNull(d); assertEquals(45_000L, d!!.amount); assertEquals("food", d.categoryId)
        assertTrue(r.text.contains("45.000 đ")); assertTrue(r.text.contains("Ăn uống")); assertTrue(r.text.contains("Hôm nay"))
    }

    @Test fun largeAmountIsFlagged() {
        val r = ask("một củ rưỡi tiền trọ")
        assertTrue(r.text.contains("khá lớn"))
    }

    @Test fun topCategoryThisMonth() {
        val r = ask("Tháng này tôi chi nhiều nhất ở đâu?")
        assertNull(r.draft)
        // food = 1.450.000 + 80.000 = 1.530.000 trên tổng 3.150.000 => 49%
        assertTrue(r.text, r.text.startsWith("Ăn uống chiếm nhiều nhất tháng này: 49%"))
        assertTrue(r.text.contains("3.150.000 đ"))
    }

    @Test fun totalByPeriod() {
        assertEquals("Bạn đã chi 80.000 đ hôm nay (1 khoản).", ask("Hôm nay tôi chi bao nhiêu?").text)
        assertTrue(ask("Tháng này chi bao nhiêu").text.contains("3.150.000 đ"))
        assertEquals("Bạn chưa có khoản chi nào hôm qua.", ask("hôm qua tôi đã chi bao nhiêu?").text)
    }

    @Test fun budgetRemaining() {
        assertTrue(ask("Còn bao nhiêu ngân sách?").text.contains("Bạn còn 1.850.000 đ"))
        assertTrue(ask("ngân sách của tôi", ctx(budget = null)).text.contains("chưa đặt ngân sách"))
        assertTrue(ask("ngân sách", ctx(budget = 3_000_000)).text.contains("vượt ngân sách tháng 150.000 đ"))
    }

    @Test fun categoryLimits() {
        val c = ctx(limits = mapOf("shopping" to 800_000, "food" to 2_000_000))
        val all = ask("hạn mức các danh mục thế nào?", c).text
        assertTrue(all, all.contains("Mua sắm: 930.000 đ / 800.000 đ (116%, vượt 130.000 đ)"))
        val one = ask("hạn mức mua sắm", c).text
        assertTrue(one.contains("Mua sắm") && !one.contains("Ăn uống"))
        assertTrue(ask("hạn mức", ctx()).text.contains("chưa đặt hạn mức"))
    }

    @Test fun comparison() {
        val r = ask("so với tháng trước thì sao?").text
        assertTrue(r, r.contains("tăng") || r.contains("giảm"))
    }

    @Test fun recentList() {
        val r = ask("giao dịch gần đây").text
        assertTrue(r.startsWith("5 giao dịch gần nhất")); assertTrue(r.contains("Hôm nay · Ăn trưa · -80.000 đ"))
        assertEquals("Bạn chưa có giao dịch nào.", ask("giao dịch gần đây", ctx(emptyList())).text)
    }

    @Test fun regretSummary() {
        val txs = data + tx(38_000, LocalDate.of(2024, 3, 11), "food", "Trà sữa", Worth.REGRET, "Bốc đồng|Giá cao")
        val r = ask("tháng này tôi hối tiếc gì?", ctx(txs)).text
        assertTrue(r, r.contains("hối tiếc 1 khoản, tổng 38.000 đ")); assertTrue(r.contains("Bốc đồng"))
        assertTrue(ask("tôi hối tiếc gì", ctx()).text.contains("chưa đánh giá"))
    }

    @Test fun tipsAreBasedOnData() {
        val c = ctx(budget = null, limits = mapOf("shopping" to 800_000))
        val r = ask("gợi ý tiết kiệm", c).text
        assertTrue(r, r.contains("Mua sắm đã vượt hạn mức 130.000 đ"))
        assertTrue(r.contains("chưa đặt ngân sách tháng"))
        assertTrue(ask("gợi ý tiết kiệm", ctx(emptyList())).text.contains("chưa có đủ dữ liệu"))
    }

    @Test fun unknownQuestionGivesHelp() {
        assertEquals(AssistantEngine.HELP, ask("thời tiết hôm nay thế nào").text)
        assertEquals(AssistantEngine.HELP, ask("   ").text)
    }

    @Test fun questionWithNumberIsNotMistakenForExpense() {
        val r = ask("Tháng này tôi chi hơn 500k ở đâu nhiều nhất?")
        assertNull(r.draft)
    }
}
