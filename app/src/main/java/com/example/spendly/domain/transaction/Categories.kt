package com.example.spendly.domain.transaction

/** Danh mục mặc định (khớp màn hình "Danh mục" trong thiết kế: 6 danh mục chi + danh mục thu). */
data class TxCategory(
    val id: String,
    val name: String,
    val type: TransactionType,
    val colorHex: String,
    val emoji: String = "",
)

object Categories {
    val expense = listOf(
        TxCategory("food", "Ăn uống", TransactionType.EXPENSE, "#FF7675", "🍴"),
        TxCategory("shopping", "Mua sắm", TransactionType.EXPENSE, "#FDCB6E", "🛍️"),
        TxCategory("bills", "Hóa đơn", TransactionType.EXPENSE, "#00B894", "💡"),
        TxCategory("transport", "Đi lại", TransactionType.EXPENSE, "#74B9FF", "🚗"),
        TxCategory("entertainment", "Giải trí", TransactionType.EXPENSE, "#A29BFE", "🎮"),
        TxCategory("other", "Khác", TransactionType.EXPENSE, "#A4B0BE", "•••"),
    )

    val income = listOf(
        TxCategory("salary", "Lương", TransactionType.INCOME, "#00B894", "💼"),
        TxCategory("bonus", "Thưởng", TransactionType.INCOME, "#55EFC4", "🏆"),
        TxCategory("gift", "Được tặng", TransactionType.INCOME, "#FD79A8", "🎁"),
        TxCategory("other_income", "Thu khác", TransactionType.INCOME, "#A4B0BE", "•••"),
    )

    val all: List<TxCategory> = expense + income

    fun forType(type: TransactionType): List<TxCategory> =
        if (type == TransactionType.EXPENSE) expense else income

    fun byId(id: String): TxCategory? = all.firstOrNull { it.id == id }

    /** Danh mục không tồn tại (dữ liệu cũ/hỏng) thì rơi về "Khác" cùng loại, không làm app crash. */
    fun byIdOrOther(id: String, type: TransactionType): TxCategory =
        byId(id) ?: forType(type).last()
}
