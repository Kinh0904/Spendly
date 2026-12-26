package com.example.spendly.data.transaction

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.Log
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
 * Truy cập giao dịch (offline-first). Mọi câu lệnh đều lọc theo [Transaction.userId].
 * Đọc từ SQLite cục bộ; mọi thao tác ghi/sửa/xóa đều đồng bộ nền qua [RemoteTransactionClient].
 */
class TransactionRepository private constructor(context: Context) {

    private val helper = TransactionDbHelper(context)
    private val remote = RemoteTransactionClient(context)
    private val appContext = context.applicationContext


    /** @return id mới của dòng vừa thêm, hoặc -1 nếu lỗi. */
    fun add(tx: Transaction): Long {
        val values = toValues(tx).apply { put(COL_CREATED, System.currentTimeMillis()) }
        val localId = helper.writableDatabase.insert(TABLE, null, values)
        if (localId != -1L && com.example.spendly.data.remote.RemoteSessionStore.isLoggedIn(appContext)) {
            remote.create(tx.copy(id = localId)) { serverId ->
                if (serverId != null && serverId != localId) {
                    runCatching {
                        val idValues = ContentValues().apply { put(COL_ID, serverId) }
                        helper.writableDatabase.update(
                            TABLE, idValues, "$COL_ID = ? AND $COL_USER = ?",
                            arrayOf(localId.toString(), tx.userId),
                        )
                    }.onFailure {
                        Log.w(TAG, "Không thể cập nhật localId=$localId -> serverId=$serverId", it)
                    }
                }
            }
        }
        return localId
    }

    /** Thêm lô giao dịch cục bộ rồi đẩy lên POST /v1/transactions/sync (dùng cho SampleDataLoader). */
    fun addAll(list: List<Transaction>): Int {
        if (list.isEmpty()) return 0
        val db = helper.writableDatabase
        val inserted = ArrayList<Pair<Long, Transaction>>(list.size)
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            for (tx in list) {
                val values = toValues(tx).apply { put(COL_CREATED, now) }
                val newId = db.insert(TABLE, null, values)
                if (newId != -1L) inserted.add(newId to tx.copy(id = newId))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (inserted.isNotEmpty()) {
            val localIds = inserted.map { it.first }
            val userId = inserted.first().second.userId
            remote.syncBatch(inserted.map { it.second }) { synced ->
                // Chỉ thay đúng lô tạm vừa tạo bằng bản ghi mang ID chuẩn từ SQL Server
                // (an toàn cả khi server chỉ trả về lô mới thay vì toàn bộ danh sách).
                if (synced != null && synced.isNotEmpty()) {
                    replaceLocalBatchWithServer(userId, localIds, synced)
                }
            }
        }
        return inserted.size
    }

    /** @return true nếu có đúng một dòng của người dùng này được cập nhật. */
    fun update(tx: Transaction): Boolean {
        if (tx.id <= 0L) return false
        val ok = helper.writableDatabase.update(
            TABLE, toValues(tx), "$COL_ID = ? AND $COL_USER = ?", arrayOf(tx.id.toString(), tx.userId),
        ) == 1
        if (ok) remote.update(tx)
        return ok
    }

    /** Lưu đánh giá "đáng/hối tiếc" cho một khoản chi và đẩy lên server. */
    fun setReview(userId: String, id: Long, worth: Worth, reasons: List<String>): Boolean {
        val values = ContentValues().apply {
            put(COL_WORTH, worth.dbValue)
            put(COL_WORTH_REASONS, reasons.joinToString("|"))
        }
        val ok = helper.writableDatabase.update(
            TABLE, values, "$COL_ID = ? AND $COL_USER = ?", arrayOf(id.toString(), userId),
        ) == 1
        if (ok) get(userId, id)?.let { remote.update(it) }
        return ok
    }

    /** Chuyển mọi giao dịch của danh mục [fromId] sang [toId] rồi cập nhật lên server. */
    fun reassignCategory(userId: String, fromId: String, toId: String): Int {
        val affectedIds = getAll(userId).filter { it.categoryId == fromId }.map { it.id }.toSet()
        val values = ContentValues().apply { put(COL_CATEGORY, toId) }
        val n = helper.writableDatabase.update(
            TABLE, values, "$COL_USER = ? AND $COL_CATEGORY = ?", arrayOf(userId, fromId),
        )
        if (n > 0) {
            getAll(userId).filter { it.id in affectedIds }.forEach { remote.update(it) }
        }
        return n
    }

    /** Xóa toàn bộ giao dịch của người dùng này ở cả SQLite và SQL Server. */
    fun deleteAll(userId: String): Int {
        val ids = getAll(userId).map { it.id }
        val n = helper.writableDatabase.delete(TABLE, "$COL_USER = ?", arrayOf(userId))
        ids.forEach { remote.delete(it) }
        return n
    }

    /** Xóa các giao dịch có ghi chú đúng bằng [note] (dữ liệu mẫu) ở cả hai phía. */
    fun deleteByNote(userId: String, note: String): Int {
        val ids = getAll(userId).filter { it.note == note }.map { it.id }
        val n = helper.writableDatabase.delete(TABLE, "$COL_USER = ? AND $COL_NOTE = ?", arrayOf(userId, note))
        ids.forEach { remote.delete(it) }
        return n
    }

    fun delete(userId: String, id: Long): Boolean {
        val ok = helper.writableDatabase.delete(
            TABLE, "$COL_ID = ? AND $COL_USER = ?", arrayOf(id.toString(), userId),
        ) == 1
        if (ok) remote.delete(id)
        return ok
    }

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

    /** Chuyển các giao dịch đã tạo ở chế độ khách sang userId vừa đăng nhập. */
    fun migrateGuestData(newUserId: String): Int {
        val guestId = com.example.spendly.data.auth.AuthRepository.GUEST_USER_ID
        if (newUserId == guestId) return 0
        val values = ContentValues().apply { put(COL_USER, newUserId) }
        return helper.writableDatabase.update(
            TABLE, values, "$COL_USER = ?", arrayOf(guestId),
        )
    }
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
                        if (synced != null && synced.isNotEmpty()) replaceAllFromServer(userId, synced)
                        onDone()
                    }
                } else {
                    onDone()
                }
            }
        }
    }

    private fun replaceLocalBatchWithServer(userId: String, localIds: List<Long>, serverList: List<Transaction>) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            if (localIds.isNotEmpty()) {
                val placeholders = localIds.joinToString(",") { "?" }
                val args = arrayOf(userId) + localIds.map { it.toString() }.toTypedArray()
                db.delete(TABLE, "$COL_USER = ? AND $COL_ID IN ($placeholders)", args)
            }
            val now = System.currentTimeMillis()
            for (tx in serverList) {
                val values = toValues(tx).apply {
                    put(COL_ID, tx.id)
                    put(COL_CREATED, now)
                }
                db.insertWithOnConflict(TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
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
                db.insertWithOnConflict(TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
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

    companion object {
        private const val TAG = "SpendlyRepo"

        @Volatile
        private var instance: TransactionRepository? = null

        fun getInstance(context: Context): TransactionRepository =
            instance ?: synchronized(this) {
                instance ?: TransactionRepository(context.applicationContext).also { instance = it }
            }
    }
}