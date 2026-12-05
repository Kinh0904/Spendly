package com.example.spendly.presentation.transaction

import android.graphics.Color
import androidx.annotation.DrawableRes
import androidx.core.graphics.ColorUtils
import com.example.spendly.R
import com.example.spendly.domain.transaction.TransactionType

/** Ánh xạ danh mục/loại giao dịch sang icon và màu hiển thị. */
object TransactionUi {

    const val EXPENSE_COLOR = "#FF6B6B"
    const val INCOME_COLOR = "#00B894"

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

    fun amountColor(type: TransactionType): Int =
        Color.parseColor(if (type == TransactionType.INCOME) INCOME_COLOR else EXPENSE_COLOR)

    /** Nền nhạt của icon: cùng màu danh mục nhưng trong suốt. */
    fun softColor(colorHex: String): Int = ColorUtils.setAlphaComponent(Color.parseColor(colorHex), 40)
}
