package com.example.spendly.data.transaction

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_AMOUNT
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_CATEGORY
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_CREATED
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_DATE
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_ID
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_NOTE
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_TITLE
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_TYPE
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_USER
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.TABLE
import com.example.spendly.domain.transaction.Transaction
import com.example.spendly.domain.transaction.TransactionType
import java.time.LocalDate

/**
 * Truy cập giao dịch. Mọi câu lệnh đều lọc theo [Transaction.userId]
 * nên một tài khoản không đọc/sửa/xóa được giao dịch của tài khoản khác trên cùng máy.
 * Dữ liệu ít nên gọi trực tiếp trên luồng chính (đủ cho phạm vi đồ án).
 */
class TransactionRepository private constructor(context: Context) {

    private val helper = TransactionDbHelper(context)

    /** @return id mới của dòng vừa thêm, hoặc -1 nếu lỗi. */
    fun add(tx: Transaction): Long {
        val values = toValues(tx).apply { put(COL_CREATED, System.currentTimeMillis()) }
        return helper.writableDatabase.insert(TABLE, null, values)
    }

    /** @return true nếu có đúng một dòng của người dùng này được cập nhật. */
    fun update(tx: Transaction): Boolean {
        if (tx.id <= 0L) return false
        val n = helper.writableDatabase.update(
            TABLE, toValues(tx), "$COL_ID = ? AND $COL_USER = ?", arrayOf(tx.id.toString(), tx.userId),
        )
        return n == 1
    }

    fun delete(userId: String, id: Long): Boolean =
        helper.writableDatabase.delete(TABLE, "$COL_ID = ? AND $COL_USER = ?", arrayOf(id.toString(), userId)) == 1

    fun get(userId: String, id: Long): Transaction? =
        helper.readableDatabase.query(
            TABLE, null, "$COL_ID = ? AND $COL_USER = ?", arrayOf(id.toString(), userId), null, null, null,
        ).use { if (it.moveToFirst()) fromCursor(it) else null }

    /** Toàn bộ giao dịch của người dùng, mới nhất trước. */
    fun getAll(userId: String): List<Transaction> =
        helper.readableDatabase.query(
            TABLE, null, "$COL_USER = ?", arrayOf(userId), null, null,
            "$COL_DATE DESC, $COL_ID DESC",
        ).use { c ->
            val list = ArrayList<Transaction>(c.count)
            while (c.moveToNext()) list.add(fromCursor(c))
            list
        }

    private fun toValues(tx: Transaction) = ContentValues().apply {
        put(COL_USER, tx.userId)
        put(COL_TYPE, tx.type.dbValue)
        put(COL_AMOUNT, tx.amount)
        put(COL_CATEGORY, tx.categoryId)
        put(COL_TITLE, tx.title)
        put(COL_NOTE, tx.note)
        put(COL_DATE, tx.date.toEpochDay())
    }

    private fun fromCursor(c: Cursor) = Transaction(
        id = c.getLong(c.getColumnIndexOrThrow(COL_ID)),
        userId = c.getString(c.getColumnIndexOrThrow(COL_USER)),
        type = TransactionType.fromDb(c.getString(c.getColumnIndexOrThrow(COL_TYPE))),
        amount = c.getLong(c.getColumnIndexOrThrow(COL_AMOUNT)),
        categoryId = c.getString(c.getColumnIndexOrThrow(COL_CATEGORY)),
        title = c.getString(c.getColumnIndexOrThrow(COL_TITLE)),
        note = c.getString(c.getColumnIndexOrThrow(COL_NOTE)),
        date = LocalDate.ofEpochDay(c.getLong(c.getColumnIndexOrThrow(COL_DATE))),
    )

    companion object {
        @Volatile
        private var instance: TransactionRepository? = null

        fun getInstance(context: Context): TransactionRepository =
            instance ?: synchronized(this) {
                instance ?: TransactionRepository(context.applicationContext).also { instance = it }
            }
    }
}
