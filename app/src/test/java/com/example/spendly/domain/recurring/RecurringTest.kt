package com.example.spendly.domain.recurring

import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.Transaction
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.domain.transaction.Worth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RecurringTest {

    private fun rule(
        day: Int = 5,
        start: LocalDate = LocalDate.of(2026, 1, 1),
        last: LocalDate? = null,
        active: Boolean = true,
    ) = RecurringRule("r1", TransactionType.EXPENSE, 1_500_000, "house", "Tiền nhà", day, start, last, active)

    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    // ---- ngày đến hạn ----

    @Test
    fun no_occurrence_before_the_day_of_month() {
        assertTrue(RecurringPlanner.dueDates(rule(day = 20, start = d(2026, 3, 1)), d(2026, 3, 10)).isEmpty())
    }

    @Test
    fun occurrence_on_the_day_itself() {
        assertEquals(listOf(d(2026, 3, 10)), RecurringPlanner.dueDates(rule(day = 10, start = d(2026, 3, 1)), d(2026, 3, 10)))
    }

    @Test
    fun does_not_backfill_before_start_date() {
        // Bắt đầu ngày 15, quy tắc ngày 5: tháng 3 chưa tạo (5 < 15), tháng 4 mới tạo.
        val dates = RecurringPlanner.dueDates(rule(day = 5, start = d(2026, 3, 15)), d(2026, 4, 20))
        assertEquals(listOf(d(2026, 4, 5)), dates)
    }

    @Test
    fun catches_up_missed_months_in_order() {
        val dates = RecurringPlanner.dueDates(rule(day = 5, start = d(2026, 1, 1), last = d(2026, 1, 5)), d(2026, 4, 6))
        assertEquals(listOf(d(2026, 2, 5), d(2026, 3, 5), d(2026, 4, 5)), dates)
    }

    @Test
    fun day_31_falls_back_to_last_day_of_short_months() {
        val dates = RecurringPlanner.dueDates(rule(day = 31, start = d(2026, 1, 1)), d(2026, 4, 30))
        assertEquals(listOf(d(2026, 1, 31), d(2026, 2, 28), d(2026, 3, 31), d(2026, 4, 30)), dates)
    }

    @Test
    fun leap_year_february() {
        val dates = RecurringPlanner.dueDates(rule(day = 30, start = d(2028, 2, 1)), d(2028, 2, 29))
        assertEquals(listOf(d(2028, 2, 29)), dates)
    }

    @Test
    fun inactive_rule_creates_nothing() {
        assertTrue(RecurringPlanner.dueDates(rule(active = false), d(2026, 6, 30)).isEmpty())
    }

    @Test
    fun catch_up_is_capped() {
        val dates = RecurringPlanner.dueDates(rule(day = 1, start = d(2020, 1, 1)), d(2026, 6, 30))
        assertEquals(RecurringPlanner.MAX_CATCH_UP, dates.size)
        assertEquals(d(2026, 6, 1), dates.last())
    }

    // ---- chạy quy tắc ----

    @Test
    fun run_creates_transactions_and_is_idempotent() {
        val first = RecurringPlanner.run(listOf(rule(day = 5, start = d(2026, 3, 1))), "u1", d(2026, 4, 10))
        assertEquals(2, first.transactions.size)
        assertTrue(first.transactions.all { it.userId == "u1" && it.amount == 1_500_000L && it.note == RecurringPlanner.NOTE })
        assertEquals(d(2026, 4, 5), first.rules.single().lastGenerated)

        val second = RecurringPlanner.run(first.rules, "u1", d(2026, 4, 10))
        assertTrue(second.transactions.isEmpty())
        assertEquals(first.rules, second.rules)
    }

    @Test
    fun run_next_month_adds_exactly_one_more() {
        val first = RecurringPlanner.run(listOf(rule(day = 5, start = d(2026, 3, 1))), "u1", d(2026, 3, 10))
        val next = RecurringPlanner.run(first.rules, "u1", d(2026, 4, 6))
        assertEquals(listOf(d(2026, 4, 5)), next.transactions.map { it.date })
    }

    @Test
    fun nextDate_before_and_after_this_months_occurrence() {
        assertEquals(d(2026, 3, 20), RecurringPlanner.nextDate(rule(day = 20, start = d(2026, 3, 1)), d(2026, 3, 10)))
        val done = rule(day = 5, start = d(2026, 3, 1), last = d(2026, 3, 5))
        assertEquals(d(2026, 4, 5), RecurringPlanner.nextDate(done, d(2026, 3, 10)))
    }

    // ---- kiểm tra dữ liệu ----

    @Test
    fun validator() {
        assertNull(RecurringValidator.validate(50_000, "Netflix", 31))
        assertEquals(RecurringError.AMOUNT_INVALID, RecurringValidator.validate(0, "x", 5))
        assertEquals(RecurringError.TITLE_EMPTY, RecurringValidator.validate(10, "   ", 5))
        assertEquals(RecurringError.TITLE_TOO_LONG, RecurringValidator.validate(10, "a".repeat(61), 5))
        assertEquals(RecurringError.DAY_INVALID, RecurringValidator.validate(10, "x", 32))
        assertEquals(RecurringError.DAY_INVALID, RecurringValidator.validate(10, "x", 0))
    }

    // ---- lưu / đọc ----

    @Test
    fun codec_round_trip_keeps_special_characters() {
        val rules = listOf(
            rule(day = 31, last = d(2026, 2, 28)).copy(title = "A | B\nxuống dòng, “ngoặc” đ"),
            rule(day = 1).copy(id = "r2", type = TransactionType.INCOME, active = false),
        )
        assertEquals(rules, RecurringCodec.decode(RecurringCodec.encode(rules)))
    }

    @Test
    fun codec_skips_corrupt_lines_and_handles_empty() {
        assertTrue(RecurringCodec.decode(null).isEmpty())
        assertTrue(RecurringCodec.decode("").isEmpty())
        val good = RecurringCodec.encode(listOf(rule()))
        val mixed = "rác\n$good\n1|2|3"
        assertEquals(1, RecurringCodec.decode(mixed).size)
    }

    // ---- nhắc nhở ----

    private fun exp(id: Long, cat: String, amount: Long, date: LocalDate, worth: Worth = Worth.NONE) =
        Transaction(id, "u1", TransactionType.EXPENSE, amount, cat, "x", "", date, worth)

    private val book = CategoryBook.DEFAULT
    private val today = d(2026, 6, 15)

    @Test
    fun review_reminder_counts_only_old_unreviewed_expenses() {
        val tx = listOf(
            exp(1, "food", 10_000, d(2026, 6, 10)),
            exp(2, "food", 10_000, d(2026, 6, 14), Worth.GOOD),
            exp(3, "food", 10_000, today),
            exp(4, "food", 10_000, d(2026, 5, 1)),
        )
        val r = ReminderPlanner.plan(tx, emptyMap(), book, today, emptySet()).single()
        assertEquals("review:$today", r.key)
        assertTrue(r.text.contains("1 khoản"))
    }

    @Test
    fun no_review_reminder_when_nothing_to_review_or_already_sent() {
        assertTrue(ReminderPlanner.plan(emptyList(), emptyMap(), book, today, emptySet()).isEmpty())
        val tx = listOf(exp(1, "food", 10_000, d(2026, 6, 10)))
        assertTrue(ReminderPlanner.plan(tx, emptyMap(), book, today, setOf("review:$today")).isEmpty())
    }

    @Test
    fun budget_reminder_near_and_over_levels() {
        val limits = mapOf("food" to 1_000_000L, "shopping" to 1_000_000L, "transport" to 1_000_000L)
        val tx = listOf(
            exp(1, "food", 850_000, d(2026, 6, 2), Worth.GOOD),
            exp(2, "shopping", 1_200_000, d(2026, 6, 3), Worth.GOOD),
            exp(3, "transport", 100_000, d(2026, 6, 4), Worth.GOOD),
        )
        val keys = ReminderPlanner.plan(tx, limits, book, today, emptySet()).map { it.key }.toSet()
        assertTrue("budget:food:2026-6:near" in keys)
        assertTrue("budget:shopping:2026-6:over" in keys)
        assertTrue(keys.none { it.startsWith("budget:transport") })
    }

    @Test
    fun budget_reminder_is_not_repeated_but_escalation_is() {
        val limits = mapOf("food" to 1_000_000L)
        val near = listOf(exp(1, "food", 850_000, d(2026, 6, 2), Worth.GOOD))
        val sent = setOf("budget:food:2026-6:near")
        assertTrue(ReminderPlanner.plan(near, limits, book, today, sent).isEmpty())
        val over = near + exp(2, "food", 300_000, d(2026, 6, 5), Worth.GOOD)
        assertEquals(listOf("budget:food:2026-6:over"), ReminderPlanner.plan(over, limits, book, today, sent).map { it.key })
    }

    @Test
    fun budget_reminder_resets_each_month() {
        val limits = mapOf("food" to 1_000_000L)
        val tx = listOf(exp(1, "food", 1_100_000, d(2026, 7, 2), Worth.GOOD))
        val july = d(2026, 7, 10)
        val keys = ReminderPlanner.plan(tx, limits, book, july, setOf("budget:food:2026-6:over")).map { it.key }
        assertEquals(listOf("budget:food:2026-7:over"), keys)
    }
}
