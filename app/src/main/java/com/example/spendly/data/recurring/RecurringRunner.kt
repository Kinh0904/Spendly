package com.example.spendly.data.recurring

import android.content.Context
import com.example.spendly.data.transaction.TransactionRepository
import com.example.spendly.domain.recurring.RecurringPlanner
import java.time.LocalDate

/** Tạo giao dịch cho các quy tắc định kỳ đã đến hạn. Gọi khi mở Trang chủ và từ worker nền mỗi ngày. */
object RecurringRunner {

    /** @return số giao dịch đã tạo. */
    @Synchronized
    fun runFor(context: Context, userId: String, today: LocalDate = LocalDate.now()): Int {
        val store = RecurringStore.getInstance(context)
        val rules = store.load(userId)
        if (rules.isEmpty()) return 0
        val run = RecurringPlanner.run(rules, userId, today)
        if (run.transactions.isEmpty()) return 0
        val added = TransactionRepository.getInstance(context).addAll(run.transactions)
        // Chỉ đánh dấu "đã tạo" khi ghi đủ; nếu thiếu thì lần sau thử lại thay vì mất khoản định kỳ.
        if (added == run.transactions.size) store.save(userId, run.rules)
        return added
    }
}
