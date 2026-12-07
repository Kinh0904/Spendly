package com.example.spendly.utils

import android.app.Activity
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.example.spendly.R

/**
 * Giao diện của app: chế độ Sáng/Tối/Hệ thống và màu nhấn (Tím/Xanh dương/Xanh lá/Cam).
 * Lưu trong SharedPreferences; màu nhấn được áp dụng bằng ThemeOverlay trước khi dựng màn hình.
 */
object ThemeManager {

    private const val PREFS_NAME = "spendly_theme_prefs"
    private const val KEY_THEME_MODE = "key_theme_mode"
    private const val KEY_ACCENT = "key_accent"

    const val MODE_SYSTEM = 0
    const val MODE_LIGHT = 1
    const val MODE_DARK = 2

    const val ACCENT_PURPLE = "purple"
    const val ACCENT_BLUE = "blue"
    const val ACCENT_GREEN = "green"
    const val ACCENT_ORANGE = "orange"

    fun initTheme(context: Context) {
        applyThemeMode(getThemeMode(context))
    }

    /** Gọi trong Activity.onCreate TRƯỚC setContentView để màu nhấn đã chọn có hiệu lực cho mọi màn hình. */
    fun applyAccent(activity: Activity) {
        activity.theme.applyStyle(overlayFor(getAccent(activity)), true)
    }

    fun getThemeMode(context: Context): Int =
        prefs(context).getInt(KEY_THEME_MODE, MODE_SYSTEM)

    /** Đổi sáng/tối: AppCompat tự tạo lại Activity nên mọi màn hình đổi màu ngay. */
    fun setThemeMode(context: Context, mode: Int) {
        prefs(context).edit().putInt(KEY_THEME_MODE, mode).apply()
        applyThemeMode(mode)
    }

    fun getAccent(context: Context): String =
        prefs(context).getString(KEY_ACCENT, ACCENT_PURPLE) ?: ACCENT_PURPLE

    /** Đổi màu nhấn: lưu rồi tạo lại Activity để áp dụng ngay. */
    fun setAccent(activity: Activity, accent: String) {
        if (getAccent(activity) == accent) return
        prefs(activity).edit().putString(KEY_ACCENT, accent).apply()
        activity.recreate()
    }

    private fun overlayFor(accent: String): Int = when (accent) {
        ACCENT_BLUE -> R.style.ThemeOverlay_Spendly_Accent_Blue
        ACCENT_GREEN -> R.style.ThemeOverlay_Spendly_Accent_Green
        ACCENT_ORANGE -> R.style.ThemeOverlay_Spendly_Accent_Orange
        else -> R.style.ThemeOverlay_Spendly_Accent_Purple
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun applyThemeMode(mode: Int) {
        AppCompatDelegate.setDefaultNightMode(
            when (mode) {
                MODE_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                MODE_DARK -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            },
        )
    }
}
