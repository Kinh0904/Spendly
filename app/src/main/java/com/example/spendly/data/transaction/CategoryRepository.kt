package com.example.spendly.data.transaction

import android.content.Context
import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.domain.transaction.TxCategory
import org.json.JSONArray
import org.json.JSONObject

/**
 * Danh mục của từng tài khoản, lưu dạng JSON trong SharedPreferences.
 * Chưa có dữ liệu hoặc dữ liệu hỏng thì dùng danh mục mặc định, không làm app crash.
 */
class CategoryRepository private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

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
            // Mỗi loại phải còn ít nhất một danh mục, nếu không coi như hỏng.
            val book = CategoryBook(list)
            if (book.forType(TransactionType.EXPENSE).isEmpty() || book.forType(TransactionType.INCOME).isEmpty()) {
                CategoryBook.DEFAULT
            } else book
        } catch (e: Exception) {
            CategoryBook.DEFAULT
        }
    }

    fun save(userId: String, book: CategoryBook) {
        val arr = JSONArray()
        for (c in book.categories) {
            arr.put(
                JSONObject()
                    .put("id", c.id).put("name", c.name).put("type", c.type.dbValue)
                    .put("color", c.colorHex).put("emoji", c.emoji),
            )
        }
        prefs.edit().putString(key(userId), arr.toString()).apply()
    }

    /** Trả về danh mục mặc định (dùng khi "xóa dữ liệu"). */
    fun reset(userId: String) {
        prefs.edit().remove(key(userId)).apply()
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
