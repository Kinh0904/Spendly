package com.example.spendly.data.remote

import android.content.Context
import java.util.UUID

object AiGuestQuotaStore {
    const val FREE_TURN_LIMIT = 5
    private const val PREFS_NAME = "spendly_ai_guest_quota"
    private const val KEY_USED = "guest_ai_used_count"
    private const val KEY_DEVICE_ID = "guest_device_id"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getUsedCount(context: Context): Int =
        prefs(context).getInt(KEY_USED, 0)

    fun getRemaining(context: Context, limit: Int = FREE_TURN_LIMIT): Int =
        (limit - getUsedCount(context)).coerceAtLeast(0)

    fun canUseFreeTurn(context: Context, limit: Int = FREE_TURN_LIMIT): Boolean =
        getRemaining(context, limit) > 0

    /** Chỉ gọi SAU KHI server trả về kết quả AI thành công. */
    fun consumeTurn(context: Context) {
        val next = getUsedCount(context) + 1
        prefs(context).edit().putInt(KEY_USED, next).apply()
    }

    /** Đồng bộ nếu server báo hết lượt (HTTP 403/429). */
    fun markExhausted(context: Context, limit: Int = FREE_TURN_LIMIT) {
        prefs(context).edit().putInt(KEY_USED, limit).apply()
    }

    fun getOrCreateDeviceId(context: Context): String {
        val p = prefs(context)
        val existing = p.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString()
        p.edit().putString(KEY_DEVICE_ID, generated).apply()
        return generated
    }
}