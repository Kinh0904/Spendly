package com.example.spendly.data.recurring

import android.content.Context

/** Bật/tắt nhắc nhở và nhớ những thông báo đã gửi để không nhắc lặp lại. */
class ReminderPrefs(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Mặc định tắt: người dùng phải tự bật (và cấp quyền thông báo trên Android 13+). */
    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    fun sentKeys(userId: String): Set<String> =
        prefs.getStringSet(sentKey(userId), emptySet()).orEmpty().toSet()

    fun markSent(userId: String, keys: Collection<String>) {
        if (keys.isEmpty()) return
        // Giữ danh sách gọn: khóa nhắc theo ngày/tháng cũ không còn ý nghĩa nên chỉ giữ phần mới nhất.
        val merged = (sentKeys(userId) + keys).sortedDescending().take(MAX_KEYS).toSet()
        prefs.edit().putStringSet(sentKey(userId), merged).apply()
    }

    private fun sentKey(userId: String) = "sent_$userId"

    companion object {
        const val PREFS_NAME = "spendly_reminder_prefs"
        private const val KEY_ENABLED = "enabled"
        private const val MAX_KEYS = 200
    }
}
