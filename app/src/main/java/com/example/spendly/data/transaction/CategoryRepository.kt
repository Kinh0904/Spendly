package com.example.spendly.data.transaction

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.example.spendly.data.remote.RemoteCategoryClient
import com.example.spendly.data.remote.RemoteSessionStore
import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.domain.transaction.TxCategory
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * Danh mục của từng tài khoản, lưu dạng JSON trong SharedPreferences (offline-first + đồng bộ SQL Server).
 * Chưa có dữ liệu hoặc dữ liệu hỏng thì dùng danh mục mặc định, không làm app crash.
 */
class CategoryRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun load(userId: String): CategoryBook {
        val raw = prefs.getString(key(userId), null) ?: return CategoryBook.DEFAULT
        return try {
            val arr = JSONArray(raw)
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                TxCategory(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    type = TransactionType.fromDb(o.getString("type")),
                    colorHex = o.getString("color"),
                    emoji = o.optString("emoji", ""),
                )
            }
            val book = CategoryBook(list)
            if (book.forType(TransactionType.EXPENSE).isEmpty() || book.forType(TransactionType.INCOME).isEmpty()) {
                CategoryBook.DEFAULT
            } else book
        } catch (e: Exception) {
            CategoryBook.DEFAULT
        }
    }

    fun save(userId: String, book: CategoryBook) {
        saveLocal(userId, book.categories)
        val token = RemoteSessionStore.getToken(appContext) ?: return
        val snapshot = book.categories.toList()
        executor.execute {
            RemoteCategoryClient.pushCategories(appContext, token, snapshot)
        }
    }

    /** Trả về danh mục mặc định (dùng khi "xóa dữ liệu"). */
    fun reset(userId: String) {
        prefs.edit().remove(key(userId)).apply()
        val token = RemoteSessionStore.getToken(appContext) ?: return
        executor.execute {
            RemoteCategoryClient.resetCategories(appContext, token)
        }
    }

    /**
     * Đồng bộ ngay khi đăng nhập:
     * - Nếu server có danh sách hợp lệ (đủ cả Thu & Chi) -> ghi đè local.
     * - Nếu server trống nhưng local đã từng tùy chỉnh -> đẩy local lên server.
     */
    fun syncOnLogin(userId: String, onDone: () -> Unit = {}) {
        val token = RemoteSessionStore.getToken(appContext)
        if (token.isNullOrBlank()) {
            mainHandler.post(onDone)
            return
        }

        executor.execute {
            try {
                val remote = RemoteCategoryClient.fetchCategories(appContext, token)
                if (remote != null) {
                    if (remote.isNotEmpty()) {
                        val book = CategoryBook(remote)
                        if (book.forType(TransactionType.EXPENSE).isNotEmpty() &&
                            book.forType(TransactionType.INCOME).isNotEmpty()
                        ) {
                            saveLocal(userId, remote)
                        }
                    } else if (prefs.contains(key(userId))) {
                        val local = load(userId)
                        RemoteCategoryClient.pushCategories(appContext, token, local.categories)
                    }
                }
            } finally {
                mainHandler.post(onDone)
            }
        }
    }

    private fun saveLocal(userId: String, categories: List<TxCategory>) {
        val arr = JSONArray()
        for (c in categories) {
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("name", c.name)
                    .put("type", c.type.dbValue)
                    .put("color", c.colorHex)
                    .put("emoji", c.emoji),
            )
        }
        prefs.edit().putString(key(userId), arr.toString()).apply()
    }

    private fun key(userId: String) = "cats_$userId"

    companion object {
        const val PREFS_NAME = "spendly_category_prefs"

        @Volatile
        private var instance: CategoryRepository? = null

        fun getInstance(context: Context): CategoryRepository =
            instance ?: synchronized(this) {
                instance ?: CategoryRepository(context.applicationContext).also { instance = it }
            }
    }
}