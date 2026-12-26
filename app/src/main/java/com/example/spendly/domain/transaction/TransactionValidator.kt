package com.example.spendly.domain.transaction

import java.time.LocalDate

enum class TxFormError {
    AMOUNT_EMPTY,
    AMOUNT_INVALID,
    TITLE_EMPTY,
    TITLE_TOO_LONG,
    NOTE_TOO_LONG,
    DATE_TOO_FAR,
    CATEGORY_INVALID,
}

data class TxFormResult(
    val amount: Long?,
    val title: String,
    val note: String,
    val errors: Set<TxFormError>,
) {
    val isValid: Boolean get() = errors.isEmpty() && amount != null && amount > 0L
}

object TransactionValidator {
    const val MAX_TITLE = 60
    const val MAX_NOTE = 200

    /** Cho ghi trước tối đa 1 năm (khoản dự kiến), xa hơn coi như chọn nhầm ngày. */
    const val MAX_FUTURE_DAYS = 366L

    /**
     * Kiểm tra đầy đủ 3 điều kiện khoản thu/chi:
     * 1. Số tiền hợp lệ và lớn hơn 0 (chặn rỗng, bằng 0, số âm, vượt giới hạn).
     * 2. Nội dung (title) không được trống/toàn khoảng trắng và <= MAX_TITLE ký tự.
     * 3. Danh mục (categoryId) phải tồn tại trong [book] và khớp loại [type] (Thu/Chi).
     */
    fun validate(
        amountInput: String,
        title: String,
        note: String,
        date: LocalDate,
        today: LocalDate,
        categoryId: String,
        type: TransactionType,
        book: CategoryBook = CategoryBook.DEFAULT,
    ): TxFormResult {
        val errors = mutableSetOf<TxFormError>()
        val rawAmount = amountInput.trim()
        val hasDigits = rawAmount.any { it in '0'..'9' }
        val isNegative = rawAmount.startsWith("-")
        val amount = if (isNegative) null else MoneyFormat.parse(rawAmount)

        if (rawAmount.isEmpty() || !hasDigits) {
            errors += TxFormError.AMOUNT_EMPTY
        } else if (amount == null || amount <= 0L) {
            errors += TxFormError.AMOUNT_INVALID
        }

        val t = title.trim()
        val n = note.trim()
        if (t.isEmpty()) errors += TxFormError.TITLE_EMPTY
        else if (t.length > MAX_TITLE) errors += TxFormError.TITLE_TOO_LONG

        if (n.length > MAX_NOTE) errors += TxFormError.NOTE_TOO_LONG
        if (date.isAfter(today.plusDays(MAX_FUTURE_DAYS))) errors += TxFormError.DATE_TOO_FAR

        val category = book.byId(categoryId.trim())
        if (category == null || category.type != type) {
            errors += TxFormError.CATEGORY_INVALID
        }

        return TxFormResult(amount, t, n, errors)
    }

    fun resolveTitle(title: String, category: TxCategory): String =
        title.trim().ifEmpty { category.name }
}