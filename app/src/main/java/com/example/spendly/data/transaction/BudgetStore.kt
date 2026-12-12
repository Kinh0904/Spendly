package com.example.spendly.data.transaction

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.example.spendly.data.remote.RemoteBudgetClient
import com.example.spendly.data.remote.RemoteSessionStore
import java.util.concurrent.Executors

/** Ngân sách tháng và hạn mức danh mục của từng tài khoản (offline-first + đồng bộ SQL Server). */
class BudgetStore private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Ngân sách tháng (đồng); null nếu người dùng chưa đặt. */
    fun getMonthly(userId: String): Long? =
        if (prefs.contains(key(userId))) prefs.getLong(key(userId), 0L).takeIf { it > 0L } else null

    fun setMonthly(userId: String, amount: Long?) {
        saveMonthlyLocal(userId, amount)
        pushToServerAsync(userId)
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
        saveLimitsLocal(userId, map)
        pushToServerAsync(userId)
    }

    /** Khi xóa danh mục: bỏ hạn mức của nó. */
    fun removeCategoryLimit(userId: String, categoryId: String) = setCategoryLimit(userId, categoryId, null)

    /** Xóa ngân sách và mọi hạn mức của tài khoản (dùng khi "xóa dữ liệu"). */
    fun clear(userId: String) {
        prefs.edit().remove(key(userId)).remove(limitsKey(userId)).apply()
        pushToServerAsync(userId)
    }

    /**
     * Đồng bộ ngay khi đăng nhập:
     * - Nếu server có dữ liệu -> server làm chuẩn, ghi đè local.
     * - Nếu server chưa có gì nhưng local có -> đẩy local lên server (migrate từ offline).
     */
    fun syncOnLogin(userId: String, onDone: () -> Unit = {}) {
        val token = RemoteSessionStore.getToken(appContext)
        if (token.isNullOrBlank()) {
            mainHandler.post(onDone)
            return
        }

        executor.execute {
            try {
                val remote = RemoteBudgetClient.fetchBudgets(appContext, token)
                if (remote != null) {
                    val serverHasData = remote.monthlyBudget != null || remote.categoryLimits.isNotEmpty()
                    if (serverHasData) {
                        saveMonthlyLocal(userId, remote.monthlyBudget)
                        saveLimitsLocal(userId, remote.categoryLimits)
                    } else {
                        val localMonthly = getMonthly(userId)
                        val localLimits = getCategoryLimits(userId)
                        if (localMonthly != null || localLimits.isNotEmpty()) {
                            RemoteBudgetClient.pushBudgets(appContext, token, localMonthly, localLimits)
                        }
                    }
                }
            } finally {
                mainHandler.post(onDone)
            }
        }
    }

    private fun pushToServerAsync(userId: String) {
        val token = RemoteSessionStore.getToken(appContext) ?: return
        val monthly = getMonthly(userId)
        val limits = getCategoryLimits(userId)
        executor.execute {
            RemoteBudgetClient.pushBudgets(appContext, token, monthly, limits)
        }
    }

    private fun saveMonthlyLocal(userId: String, amount: Long?) {
        prefs.edit().apply {
            if (amount == null || amount <= 0L) remove(key(userId)) else putLong(key(userId), amount)
        }.apply()
    }

    private fun saveLimitsLocal(userId: String, map: Map<String, Long>) {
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