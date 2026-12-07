package com.example.spendly.utils

import android.content.Context
import com.example.spendly.data.transaction.BudgetStore
import com.example.spendly.data.transaction.TransactionRepository
import com.example.spendly.domain.transaction.SampleData
import java.time.LocalDate

/** Nạp / xóa dữ liệu mẫu cho tài khoản đang đăng nhập (dữ liệu mẫu luôn có ghi chú "Dữ liệu mẫu"). */
object SampleDataLoader {

    /**
     * Nạp lại bộ dữ liệu mẫu (xóa bản mẫu cũ trước để không bị nhân đôi). Ngân sách tháng và hạn mức danh mục
     * chỉ được đặt khi người dùng chưa tự đặt, để không ghi đè số liệu thật của họ. Trả về số giao dịch đã thêm.
     */
    fun load(context: Context, userId: String, today: LocalDate = LocalDate.now()): Int {
        val repo = TransactionRepository.getInstance(context)
        repo.deleteByNote(userId, SampleData.NOTE)
        val added = repo.addAll(SampleData.generate(userId, today))
        val store = BudgetStore.getInstance(context)
        if (store.getMonthly(userId) == null) store.setMonthly(userId, SampleData.MONTHLY_BUDGET)
        val limits = store.getCategoryLimits(userId)
        for ((id, amount) in SampleData.CATEGORY_LIMITS) {
            if (id !in limits) store.setCategoryLimit(userId, id, amount)
        }
        return added
    }

    /** Chỉ xóa giao dịch mẫu; giao dịch thật và ngân sách/hạn mức đã đặt được giữ nguyên. */
    fun remove(context: Context, userId: String): Int =
        TransactionRepository.getInstance(context).deleteByNote(userId, SampleData.NOTE)
}
