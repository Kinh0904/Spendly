package com.example.spendly.domain.transaction

object CsvExporter {
    private const val BOM = "﻿" // để Excel đọc đúng tiếng Việt có dấu

    const val HEADER = "Ngày,Loại,Danh mục,Tên,Số tiền (đ),Ghi chú,Đánh giá"

    fun toCsv(transactions: List<Transaction>, book: CategoryBook): String {
        val sb = StringBuilder(BOM).append(HEADER).append("\r\n")
        transactions.sortedWith(compareBy<Transaction> { it.date }.thenBy { it.id }).forEach { t ->
            val cat = book.byIdOrOther(t.categoryId, t.type).name
            val type = if (t.type == TransactionType.INCOME) "Thu" else "Chi"
            sb.append(
                listOf(t.date.toString(), type, cat, t.title, t.amount.toString(), t.note, t.worth.label.takeIf { t.worth != Worth.NONE } ?: "")
                    .joinToString(",") { escape(it) },
            ).append("\r\n")
        }
        return sb.toString()
    }

    /**
     * Bọc dấu nháy khi cần, và chặn "CSV injection": ô bắt đầu bằng = + - @ sẽ bị Excel hiểu là công thức,
     * nên thêm dấu ' phía trước.
     */
    internal fun escape(raw: String): String {
        var v = raw
        if (v.isNotEmpty() && v[0] in "=+-@\t\r") v = "'$v"
        return if (v.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + v.replace("\"", "\"\"") + "\"" else v
    }
}
