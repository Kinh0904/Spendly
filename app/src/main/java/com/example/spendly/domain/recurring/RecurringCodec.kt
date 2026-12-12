package com.example.spendly.domain.recurring

import com.example.spendly.domain.transaction.TransactionType
import java.net.URLDecoder
import java.net.URLEncoder
import java.time.LocalDate

/**
 * Lưu danh sách quy tắc thành văn bản, mỗi quy tắc một dòng, các trường cách nhau bằng dấu '|'.
 * Tiêu đề được mã hóa URL nên có chứa '|' hay xuống dòng cũng không làm hỏng dữ liệu.
 * Dòng hỏng bị bỏ qua thay vì làm ứng dụng lỗi.
 */
object RecurringCodec {

    fun encode(rules: List<RecurringRule>): String = rules.joinToString("\n") { r ->
        listOf(
            r.id,
            r.type.dbValue,
            r.amount.toString(),
            r.categoryId,
            r.dayOfMonth.toString(),
            r.startDate.toString(),
            r.lastGenerated?.toString().orEmpty(),
            if (r.active) "1" else "0",
            URLEncoder.encode(r.title, "UTF-8"),
        ).joinToString("|")
    }

    fun decode(raw: String?): List<RecurringRule> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lines().mapNotNull { line ->
            try {
                val p = line.split("|")
                if (p.size != 9) return@mapNotNull null
                RecurringRule(
                    id = p[0],
                    type = TransactionType.fromDb(p[1]),
                    amount = p[2].toLong(),
                    categoryId = p[3],
                    dayOfMonth = p[4].toInt(),
                    startDate = LocalDate.parse(p[5]),
                    lastGenerated = p[6].takeIf { it.isNotEmpty() }?.let(LocalDate::parse),
                    active = p[7] == "1",
                    title = URLDecoder.decode(p[8], "UTF-8"),
                ).takeIf { it.id.isNotEmpty() && it.amount > 0 && it.dayOfMonth in 1..31 }
            } catch (e: Exception) {
                null
            }
        }
    }
}
