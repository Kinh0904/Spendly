package com.example.spendly.domain.transaction

import java.time.LocalDate

enum class TxFormError { AMOUNT_EMPTY, AMOUNT_INVALID, TITLE_TOO_LONG, NOTE_TOO_LONG, DATE_TOO_FAR }

data class TxFormResult(
    val amount: Long?,
    val title: String,
    val note: String,
    val errors: Set<TxFormError>,
) {
    val isValid: Boolean get() = errors.isEmpty() && amount != null
}

object TransactionValidator {
    const val MAX_TITLE = 60
    const val MAX_NOTE = 200

    /** Cho ghi trước tối đa 1 năm (khoản dự kiến), xa hơn coi như chọn nhầm ngày. */
    const val MAX_FUTURE_DAYS = 366L

    /**
     * Kiểm tra dữ liệu người dùng nhập ở form. Tên để trống thì lấy tên danh mục
     * (xử lý ở [resolveTitle]) nên không bắt buộc.
     */
    fun validate(amountInput: String, title: String, note: String, date: LocalDate, today: LocalDate): TxFormResult {
        val errors = mutableSetOf<TxFormError>()
        val digitsOnly = amountInput.any { it in '0'..'9' }
        val amount = MoneyFormat.parse(amountInput)
        if (amountInput.isBlank() || !digitsOnly) errors += TxFormError.AMOUNT_EMPTY
        else if (amount == null) errors += TxFormError.AMOUNT_INVALID

        val t = title.trim()
        val n = note.trim()
        if (t.length > MAX_TITLE) errors += TxFormError.TITLE_TOO_LONG
        if (n.length > MAX_NOTE) errors += TxFormError.NOTE_TOO_LONG
        if (date.isAfter(today.plusDays(MAX_FUTURE_DAYS))) errors += TxFormError.DATE_TOO_FAR
        return TxFormResult(amount, t, n, errors)
    }

    fun resolveTitle(title: String, category: TxCategory): String =
        title.trim().ifEmpty { category.name }
}
