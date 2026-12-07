package com.example.spendly.domain.transaction

import java.time.LocalDate

/** Loại giao dịch: khoản chi hoặc khoản thu. */
enum class TransactionType(val dbValue: String) {
    EXPENSE("EXPENSE"),
    INCOME("INCOME");

    companion object {
        fun fromDb(value: String): TransactionType =
            values().firstOrNull { it.dbValue == value } ?: EXPENSE
    }
}

/** Cảm nhận của người dùng về một khoản chi sau khi chi xong ("Nhật ký hối tiếc"). */
enum class Worth(val dbValue: String, val label: String) {
    NONE("", "Chưa đánh giá"),
    GOOD("GOOD", "Đáng"),
    OKAY("OKAY", "Tạm được"),
    REGRET("REGRET", "Hối tiếc");

    companion object {
        fun fromDb(value: String?): Worth = values().firstOrNull { it.dbValue == value } ?: NONE
    }
}

/**
 * Một giao dịch của người dùng.
 * [amount] là số tiền đồng (VND), luôn dương; chi hay thu do [type] quyết định.
 */
data class Transaction(
    val id: Long = 0L,
    val userId: String,
    val type: TransactionType,
    val amount: Long,
    val categoryId: String,
    val title: String,
    val note: String = "",
    val date: LocalDate,
    val worth: Worth = Worth.NONE,
    /** Lý do chọn "Hối tiếc"/"Tạm được", ngăn cách bằng dấu | (xem [reasonList]). */
    val worthReasons: String = "",
) {
    val reasonList: List<String> get() = worthReasons.split('|').filter { it.isNotBlank() }
}
