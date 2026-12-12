package com.example.spendly.data.recurring

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.transaction.BudgetStore
import com.example.spendly.data.transaction.CategoryRepository
import com.example.spendly.data.transaction.TransactionRepository
import com.example.spendly.domain.recurring.ReminderPlanner
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Việc nền chạy mỗi ngày: tạo giao dịch định kỳ đến hạn, rồi (nếu người dùng đã bật nhắc nhở)
 * gửi thông báo nhắc đánh giá khoản chi và cảnh báo hạn mức.
 * Chỉ làm việc với tài khoản có "Lưu đăng nhập"; chưa có tài khoản nào thì bỏ qua.
 */
class DailyCheckWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        try {
            val ctx = applicationContext
            val user = AuthRepository.getInstance(ctx).currentUser() ?: return Result.success()
            val today = LocalDate.now()
            RecurringRunner.runFor(ctx, user.id, today)

            val prefs = ReminderPrefs(ctx)
            if (prefs.enabled && Notifier.canNotify(ctx)) {
                val reminders = ReminderPlanner.plan(
                    transactions = TransactionRepository.getInstance(ctx).getAll(user.id),
                    limits = BudgetStore.getInstance(ctx).getCategoryLimits(user.id),
                    book = CategoryRepository.getInstance(ctx).load(user.id),
                    today = today,
                    alreadySent = prefs.sentKeys(user.id),
                )
                reminders.forEach { Notifier.show(ctx, it) }
                prefs.markSent(user.id, reminders.map { it.key })
            }
        } catch (e: Exception) {
            // Lần sau thử lại; việc nền không bao giờ được làm ứng dụng dừng.
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "spendly_daily_check"

        /** Đăng ký việc nền lặp mỗi 24 giờ. Gọi nhiều lần vẫn chỉ có một việc (KEEP). */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequest.Builder(DailyCheckWorker::class.java, 24, TimeUnit.HOURS).build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
