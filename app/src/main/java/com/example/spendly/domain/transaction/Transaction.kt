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
)
