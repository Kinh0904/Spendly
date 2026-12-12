package com.example.spendly.data.transaction

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import com.example.spendly.data.remote.RemoteTransactionClient
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_AMOUNT
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_CATEGORY
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_CREATED
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_DATE
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_ID
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_NOTE
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_TITLE
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_TYPE
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_USER
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_WORTH
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.COL_WORTH_REASONS
import com.example.spendly.data.transaction.TransactionDbHelper.Companion.TABLE
import com.example.spendly.domain.transaction.Transaction
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.domain.transaction.Worth
import java.time.LocalDate

/**
 * Truy cập giao dịch. Mọi câu lệnh đều lọc theo [Transaction.userId]
 * nên một tài khoản không đọc/sửa/xóa được giao dịch của tài khoản khác trên cùng máy.
 * Dữ liệu ít nên gọi trực tiếp trên luồng chính (đủ cho phạm vi đồ án).
 */
class TransactionRepository private constructor(context: Context) {

    private val helper = TransactionDbHelper(context)
    private val remote = RemoteTransactionClient(context)

    /** @return id mới của dòng vừa thêm, hoặc -1 nếu lỗi. */
    fun add(tx: Transaction): Long {
        val values = toValues(tx).apply { put(COL_CREATED, System.currentTimeMillis()) }
        val localId = helper.writableDatabase.insert(TABLE, null, values)
        if (localId != -1L) {
            remote.create(tx.copy(id = localId)) { serverId ->
                if (serverId != null && serverId != localId) {
                    val idValues = ContentValues().apply { put(COL_ID, serverId) }
                    helper.writableDatabase.update(
                        TABLE, idValues, "$COL_ID = ? AND $COL_USER = ?", arrayOf(localId.toString(), tx.userId),
                    )
                }
            }
        }
        return localId
    }

    /** Thêm nhiều giao dịch trong một transaction SQLite (nhanh hơn nhiều so với thêm từng dòng); trả về số dòng đã thêm. */
    fun addAll(list: List<Transaction>): Int {
        val db = helper.writableDatabase
        var n = 0
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            for (tx in list) {
                val values = toValues(tx).apply { put(COL_CREATED, now) }
                if (db.insert(TABLE, null, values) != -1L) n++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return n
    }

    /** @return true nếu có đúng một dòng của người dùng này được cập nhật. */
    fun update(tx: Transaction): Boolean {
        if (tx.id <= 0L) return false
        val n = helper.writableDatabase.update(
            TABLE, toValues(tx), "$COL_ID = ? AND $COL_USER = ?", arrayOf(tx.id.toString(), tx.userId),
        )
        return n == 1
    }

    /** Lưu đánh giá "đáng/hối tiếc" cho một khoản chi; chỉ đụng tới hai cột đánh giá. */
    fun setReview(userId: String, id: Long, worth: Worth, reasons: List<String>): Boolean {
        val values = ContentValues().apply {
            put(COL_WORTH, worth.dbValue)
            put(COL_WORTH_REASONS, reasons.joinToString("|"))
        }
        return helper.writableDatabase.update(
            TABLE, values, "$COL_ID = ? AND $COL_USER = ?", arrayOf(id.toString(), userId),
        ) == 1
    }

    /** Chuyển mọi giao dịch của danh mục [fromId] sang [toId] (dùng khi xóa danh mục). */
    fun reassignCategory(userId: String, fromId: String, toId: String): Int {
        val values = ContentValues().apply { put(COL_CATEGORY, toId) }
        return helper.writableDatabase.update(
            TABLE, values, "$COL_USER = ? AND $COL_CATEGORY = ?", arrayOf(userId, fromId),
        )
    }

    /** Xóa toàn bộ giao dịch của người dùng này; trả về số dòng đã xóa. */
    fun deleteAll(userId: String): Int =
        helper.writableDatabase.delete(TABLE, "$COL_USER = ?", arrayOf(userId))

    /** Xóa các giao dịch có ghi chú đúng bằng [note] (dùng cho dữ liệu mẫu); trả về số dòng đã xóa. */
    fun deleteByNote(userId: String, note: String): Int =
        helper.writableDatabase.delete(TABLE, "$COL_USER = ? AND $COL_NOTE = ?", arrayOf(userId, note))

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
        put(COL_WORTH, tx.worth.dbValue)
        put(COL_WORTH_REASONS, tx.worthReasons)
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
        worth = Worth.fromDb(c.getString(c.getColumnIndexOrThrow(COL_WORTH))),
        worthReasons = c.getString(c.getColumnIndexOrThrow(COL_WORTH_REASONS)),
    )

    fun syncOnLogin(userId: String, onDone: () -> Unit) {
        remote.fetchAll { serverList ->
            if (serverList == null) {
                onDone()
                return@fetchAll
            }
            if (serverList.isNotEmpty()) {
                replaceAllFromServer(userId, serverList)
                onDone()
            } else {
                val localList = getAll(userId)
                if (localList.isNotEmpty()) {
                    remote.syncBatch(localList) { synced ->
                        if (synced != null) replaceAllFromServer(userId, synced)
                        onDone()
                    }
                } else {
                    onDone()
                }
            }
        }
    }

    private fun replaceAllFromServer(userId: String, list: List<Transaction>) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE, "$COL_USER = ?", arrayOf(userId))
            val now = System.currentTimeMillis()
            for (tx in list) {
                val values = toValues(tx).apply {
                    put(COL_ID, tx.id)
                    put(COL_CREATED, now)
                }
                db.insert(TABLE, null, values)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        @Volatile
        private var instance: TransactionRepository? = null

        fun getInstance(context: Context): TransactionRepository =
            instance ?: synchronized(this) {
                instance ?: TransactionRepository(context.applicationContext).also { instance = it }
            }
    }
}
