package com.example.spendly.data.recurring

import android.content.Context
import com.example.spendly.domain.recurring.RecurringCodec
import com.example.spendly.domain.recurring.RecurringRule

/** Quy tắc giao dịch định kỳ của từng tài khoản, lưu bằng SharedPreferences riêng của ứng dụng. */
class RecurringStore private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun load(userId: String): List<RecurringRule> = RecurringCodec.decode(prefs.getString(key(userId), null))

    @Synchronized
    fun save(userId: String, rules: List<RecurringRule>) {
        prefs.edit().apply {
            if (rules.isEmpty()) remove(key(userId)) else putString(key(userId), RecurringCodec.encode(rules))
        }.apply()
    }

    /** Đọc, sửa rồi ghi trong một khối đồng bộ để giao diện và worker nền không ghi đè lẫn nhau. */
    @Synchronized
    fun update(userId: String, change: (List<RecurringRule>) -> List<RecurringRule>) {
        save(userId, change(load(userId)))
    }

    /** Dùng khi "xóa toàn bộ dữ liệu". */
    fun clear(userId: String) = save(userId, emptyList())

    private fun key(userId: String) = "recurring_$userId"

    companion object {
        const val PREFS_NAME = "spendly_recurring_prefs"

        @Volatile
        private var instance: RecurringStore? = null

        fun getInstance(context: Context): RecurringStore =
            instance ?: synchronized(this) {
                instance ?: RecurringStore(context.applicationContext).also { instance = it }
            }
    }
}
