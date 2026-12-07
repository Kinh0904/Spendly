package com.example.spendly.presentation.transaction

import android.content.Context
import android.graphics.Color
import androidx.annotation.DrawableRes
import androidx.core.graphics.ColorUtils
import com.example.spendly.R
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.utils.ThemeColors

/** Ánh xạ danh mục/loại giao dịch sang icon và màu hiển thị. */
object TransactionUi {

    @DrawableRes
    fun iconRes(categoryId: String): Int = when (categoryId) {
        "food" -> R.drawable.ic_utensils
        "shopping" -> R.drawable.ic_shopping
        "bills" -> R.drawable.ic_bolt
        "transport" -> R.drawable.ic_transport
        "entertainment" -> R.drawable.ic_book
        "salary", "bonus", "gift", "other_income" -> R.drawable.ic_add
        else -> R.drawable.ic_receipt
    }

    /** Thu: xanh lá, Chi: đỏ (theo giao diện sáng/tối hiện tại). */
    fun amountColor(context: Context, type: TransactionType): Int =
        if (type == TransactionType.INCOME) ThemeColors.success(context) else ThemeColors.danger(context)

    /** Nền nhạt của icon: cùng màu danh mục nhưng trong suốt. */
    fun softColor(colorHex: String): Int = ColorUtils.setAlphaComponent(Color.parseColor(colorHex), 40)
}
