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
