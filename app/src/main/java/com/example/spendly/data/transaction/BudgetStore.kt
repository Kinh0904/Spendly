package com.example.spendly.data.transaction

import android.content.Context

/** Ngân sách tháng của từng tài khoản, lưu bằng SharedPreferences riêng của ứng dụng. */
class BudgetStore private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Ngân sách tháng (đồng); null nếu người dùng chưa đặt. */
    fun getMonthly(userId: String): Long? =
        if (prefs.contains(key(userId))) prefs.getLong(key(userId), 0L).takeIf { it > 0L } else null

    fun setMonthly(userId: String, amount: Long?) {
        prefs.edit().apply {
            if (amount == null || amount <= 0L) remove(key(userId)) else putLong(key(userId), amount)
        }.apply()
    }

    /** Hạn mức theo danh mục (đồng/tháng): categoryId -> số tiền. Chỉ gồm hạn mức > 0. */
    fun getCategoryLimits(userId: String): Map<String, Long> {
        val raw = prefs.getString(limitsKey(userId), null) ?: return emptyMap()
        val out = LinkedHashMap<String, Long>()
        for (part in raw.split(";")) {
            val i = part.lastIndexOf('=')
            if (i <= 0) continue
            val amount = part.substring(i + 1).toLongOrNull() ?: continue
            if (amount > 0L) out[part.substring(0, i)] = amount
        }
        return out
    }

    /** Đặt (hoặc bỏ nếu null/<=0) hạn mức của một danh mục. */
    fun setCategoryLimit(userId: String, categoryId: String, amount: Long?) {
        val map = LinkedHashMap(getCategoryLimits(userId))
        if (amount == null || amount <= 0L) map.remove(categoryId) else map[categoryId] = amount
        saveLimits(userId, map)
    }

    /** Khi xóa danh mục: bỏ hạn mức của nó. */
    fun removeCategoryLimit(userId: String, categoryId: String) = setCategoryLimit(userId, categoryId, null)

    /** Xóa ngân sách và mọi hạn mức của tài khoản (dùng khi "xóa dữ liệu"). */
    fun clear(userId: String) {
        prefs.edit().remove(key(userId)).remove(limitsKey(userId)).apply()
    }

    private fun saveLimits(userId: String, map: Map<String, Long>) {
        prefs.edit().apply {
            if (map.isEmpty()) remove(limitsKey(userId))
            else putString(limitsKey(userId), map.entries.joinToString(";") { "${it.key}=${it.value}" })
        }.apply()
    }

    private fun limitsKey(userId: String) = "category_limits_$userId"

    private fun key(userId: String) = "monthly_budget_$userId"

    companion object {
        const val PREFS_NAME = "spendly_budget_prefs"

        @Volatile
        private var instance: BudgetStore? = null

        fun getInstance(context: Context): BudgetStore =
            instance ?: synchronized(this) {
                instance ?: BudgetStore(context.applicationContext).also { instance = it }
            }
    }
}
