package com.example.spendly.domain.transaction

object MoneyFormat {

    /** 1234567 -> "1.234.567" (dấu chấm ngăn cách hàng nghìn, không phụ thuộc ngôn ngữ máy). */
    fun group(amount: Long): String {
        val negative = amount < 0
        val digits = if (amount == Long.MIN_VALUE) "9223372036854775808" else Math.abs(amount).toString()
        val sb = StringBuilder()
        digits.forEachIndexed { i, c ->
            if (i > 0 && (digits.length - i) % 3 == 0) sb.append('.')
            sb.append(c)
        }
        return (if (negative) "-" else "") + sb
    }

    /** 1234567 -> "1.234.567 đ". */
    fun vnd(amount: Long): String = group(amount) + " đ"

    /** Có dấu +/- trước số tiền để hiển thị trong danh sách giao dịch. */
    fun signed(amount: Long, type: TransactionType): String =
        (if (type == TransactionType.INCOME) "+" else "-") + vnd(amount)

    /**
     * Lấy số tiền từ chuỗi người dùng gõ ("45.000", "45,000 đ", "45000").
     * Chỉ giữ chữ số. Trả null nếu rỗng, bằng 0 hoặc quá lớn (> 100 tỷ đồng, coi như gõ nhầm).
     */
    fun parse(input: String): Long? {
        val digits = input.filter { it in '0'..'9' }
        if (digits.isEmpty() || digits.length > 12) return null
        val value = digits.toLong()
        return if (value in 1..MAX_AMOUNT) value else null
    }

    /** Rút gọn như thiết kế: 3.850.000 -> "3,85 triệu đ", 160.000 -> "160 nghìn đ". */
    fun compact(amount: Long): String {
        val abs = Math.abs(amount)
        return when {
            abs >= 1_000_000_000L -> decimal(amount / 1_000_000_000.0) + " tỷ đ"
            abs >= 1_000_000L -> decimal(amount / 1_000_000.0) + " triệu đ"
            abs >= 1_000L -> decimal(amount / 1_000.0) + " nghìn đ"
            else -> "$amount đ"
        }
    }

    /** Tối đa 2 chữ số thập phân, bỏ số 0 thừa, dấu phẩy kiểu Việt Nam. */
    private fun decimal(v: Double): String {
        val s = String.format(java.util.Locale.ROOT, "%.2f", v).trimEnd('0').trimEnd('.')
        return s.replace('.', ',')
    }

    const val MAX_AMOUNT = 100_000_000_000L
}
