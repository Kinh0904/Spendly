package com.example.spendly.utils

import android.content.Context
import android.view.View
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import com.example.spendly.R
import com.google.android.material.color.MaterialColors

/**
 * Lấy màu theo giao diện hiện tại (sáng/tối + màu nhấn) cho code Kotlin vẽ động.
 * Dùng thay cho Color.parseColor("#...") để màu luôn khớp với layout XML.
 */
object ThemeColors {

    @ColorInt
    fun primary(context: Context): Int = attr(context, androidx.appcompat.R.attr.colorPrimary, 0xFF7C4DFF.toInt())

    @ColorInt
    fun onPrimary(context: Context): Int = attr(context, com.google.android.material.R.attr.colorOnPrimary, 0xFFFFFFFF.toInt())

    @ColorInt
    fun container(context: Context): Int = attr(context, com.google.android.material.R.attr.colorPrimaryContainer, 0xFFEFE9FF.toInt())

    @ColorInt fun text(context: Context): Int = ContextCompat.getColor(context, R.color.spendly_text)
    @ColorInt fun muted(context: Context): Int = ContextCompat.getColor(context, R.color.spendly_muted)
    @ColorInt fun surface(context: Context): Int = ContextCompat.getColor(context, R.color.spendly_surface)
    @ColorInt fun background(context: Context): Int = ContextCompat.getColor(context, R.color.spendly_bg)
    @ColorInt fun border(context: Context): Int = ContextCompat.getColor(context, R.color.spendly_border)
    @ColorInt fun success(context: Context): Int = ContextCompat.getColor(context, R.color.spendly_success)
    @ColorInt fun danger(context: Context): Int = ContextCompat.getColor(context, R.color.spendly_danger)
    @ColorInt fun warning(context: Context): Int = ContextCompat.getColor(context, R.color.spendly_warning)

    @ColorInt
    private fun attr(context: Context, @AttrRes attr: Int, @ColorInt fallback: Int): Int =
        MaterialColors.getColor(context, attr, fallback)

    @ColorInt
    fun primary(view: View): Int = primary(view.context)
}
