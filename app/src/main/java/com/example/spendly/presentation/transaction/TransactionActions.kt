package com.example.spendly.presentation.transaction

import android.content.Context
import android.widget.Toast
import com.example.spendly.data.transaction.BudgetStore
import com.example.spendly.data.transaction.TransactionRepository
import com.example.spendly.domain.transaction.BudgetCalculator
import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.LimitLevel
import com.example.spendly.domain.transaction.MoneyFormat
import com.example.spendly.domain.transaction.Transaction
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.domain.transaction.TransactionValidator
import java.time.LocalDate
import androidx.appcompat.app.AlertDialog
import com.example.spendly.domain.transaction.Worth

/** Các thao tác dùng chung cho nhiều màn hình: lưu nhanh một giao dịch và cảnh báo vượt hạn mức. */
object TransactionActions {
    fun mark(context: Context, userId: String, tx: Transaction, onDone: () -> Unit) {
        if (tx.type != TransactionType.EXPENSE) {
            Toast.makeText(context, "Chỉ đánh dấu được khoản chi", Toast.LENGTH_SHORT).show()
            return
        }
        val ws = listOf(Worth.GOOD, Worth.OKAY, Worth.REGRET, Worth.NONE)
        val names = ws.map { if (it == Worth.NONE) "Bỏ đánh dấu" else it.label }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle(tx.title)
            .setItems(names) { _, i ->
                val w = ws[i]
                val reasons = if (w == Worth.NONE) emptyList() else tx.reasonList
                if (TransactionRepository.getInstance(context).setReview(userId, tx.id, w, reasons)) onDone()
                else Toast.makeText(context, "Không lưu được, vui lòng thử lại", Toast.LENGTH_LONG).show()
            }
            .show()
    }
    /**
     * Lưu một giao dịch đã được người dùng xác nhận (từ giọng nói / trợ lý).
     * @return giao dịch đã lưu (có id), hoặc null nếu số tiền/ngày không hợp lệ hoặc lỗi ghi.
     */
    fun quickSave(
        context: Context,
        userId: String,
        book: CategoryBook,
        amount: Long,
        title: String?,
        categoryId: String?,
        type: TransactionType,
        date: LocalDate,
    ): Transaction? {
        val today = LocalDate.now()
        if (amount !in 1..MoneyFormat.MAX_AMOUNT || date.isAfter(today.plusDays(TransactionValidator.MAX_FUTURE_DAYS))) return null
        val category = book.byIdOrOther(categoryId ?: "", type)
        val tx = Transaction(
            userId = userId,
            type = type,
            amount = amount,
            categoryId = category.id,
            title = TransactionValidator.resolveTitle((title ?: "").trim().take(TransactionValidator.MAX_TITLE), category),
            date = date,
        )
        val id = TransactionRepository.getInstance(context).add(tx)
        if (id <= 0L) return null
        val saved = tx.copy(id = id)
        warnIfOverLimit(context, userId, saved, book)
        return saved
    }

    /** Sau khi lưu một khoản chi: nhắc nếu danh mục đó đã gần/vượt hạn mức của tháng này. */
    fun warnIfOverLimit(context: Context, userId: String, tx: Transaction, book: CategoryBook) {
        if (tx.type != TransactionType.EXPENSE) return
        val limits = BudgetStore.getInstance(context).getCategoryLimits(userId)
        if (!limits.containsKey(tx.categoryId)) return
        val all = TransactionRepository.getInstance(context).getAll(userId)
        val s = BudgetCalculator.categoryStatuses(all, limits, LocalDate.now(), book)
            .firstOrNull { it.category.id == tx.categoryId } ?: return
        val msg = when (s.level) {
            LimitLevel.OVER -> "${s.category.name} đã vượt hạn mức ${MoneyFormat.vnd(s.limit)}"
            LimitLevel.NEAR -> "${s.category.name} đã dùng ${s.percent}% hạn mức tháng"
            LimitLevel.SAFE -> return
        }
        Toast.makeText(context.applicationContext, msg, Toast.LENGTH_LONG).show()
    }
}
