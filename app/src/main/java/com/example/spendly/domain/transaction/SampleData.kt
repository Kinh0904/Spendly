package com.example.spendly.domain.transaction

import java.time.LocalDate
import java.time.YearMonth

/**
 * Dữ liệu mẫu để xem thử app (không phải dữ liệu thật của người dùng).
 * Mọi giao dịch mẫu có ghi chú [NOTE] để nhận ra và xóa riêng được. Sinh theo quy luật cố định (không ngẫu nhiên),
 * 3 tháng gần nhất đến hết [today], không có ngày trong tương lai.
 */
object SampleData {

    const val NOTE = "Dữ liệu mẫu"
    const val MONTHLY_BUDGET = 8_000_000L
    val CATEGORY_LIMITS: Map<String, Long> = mapOf(
        "food" to 2_500_000L, "shopping" to 800_000L, "entertainment" to 500_000L, "transport" to 600_000L,
    )

    private val LUNCH = listOf("Cơm trưa" to 35_000L, "Bún bò" to 45_000L, "Phở" to 40_000L, "Cơm gà" to 55_000L, "Bánh mì" to 25_000L, "Mì cay" to 60_000L, "Cà phê" to 30_000L)
    private val DINNER = listOf("Ăn tối" to 50_000L, "Cơm tấm" to 45_000L, "Lẩu mini" to 85_000L, "Trà sữa" to 38_000L)

    fun generate(userId: String, today: LocalDate): List<Transaction> {
        val out = ArrayList<Transaction>()
        fun add(type: TransactionType, amount: Long, cat: String, title: String, date: LocalDate) {
            if (date.isAfter(today)) return
            out += Transaction(userId = userId, type = type, amount = amount, categoryId = cat, title = title, note = NOTE, date = date)
        }
        val thisMonth = YearMonth.from(today)
        for (offset in 2 downTo 0) {
            val ym = thisMonth.minusMonths(offset.toLong())
            // Ngày thứ d của tháng; tháng hiện tại không vượt quá hôm nay.
            fun day(d: Int): LocalDate = ym.atDay(minOf(d, ym.lengthOfMonth())).let { if (it.isAfter(today)) today else it }
            val last = if (offset == 0) today.dayOfMonth else ym.lengthOfMonth()

            add(TransactionType.INCOME, 6_500_000, "salary", "Lương part-time", day(5))
            if (offset == 1) add(TransactionType.INCOME, 1_000_000, "bonus", "Thưởng dự án", day(20))
            if (offset == 2) add(TransactionType.INCOME, 500_000, "gift", "Gia đình gửi", day(15))

            add(TransactionType.EXPENSE, 1_500_000, "bills", "Tiền trọ", day(1))
            add(TransactionType.EXPENSE, listOf(280_000L, 320_000L, 350_000L)[offset], "bills", "Điện nước", day(8))
            add(TransactionType.EXPENSE, 180_000, "bills", "Internet", day(10))
            add(TransactionType.EXPENSE, 70_000, "entertainment", "Netflix", day(20))
            add(TransactionType.EXPENSE, 110_000, "entertainment", "Xem phim", day(14))

            for (d in 1..last) {
                val date = ym.atDay(d)
                val (lt, la) = LUNCH[(d + offset) % LUNCH.size]
                add(TransactionType.EXPENSE, la, "food", lt, date)
                if (d % 2 == 0) {
                    val (dt, da) = DINNER[(d / 2 + offset) % DINNER.size]
                    add(TransactionType.EXPENSE, da, "food", dt, date)
                }
                if (d % 3 == 0) add(TransactionType.EXPENSE, 28_000L + 2_000L * (d % 4), "transport", "Grab đi học", date)
                if (d % 7 == 3) add(TransactionType.EXPENSE, 80_000, "transport", "Đổ xăng", date)
                if (date.dayOfWeek == java.time.DayOfWeek.SATURDAY) add(TransactionType.EXPENSE, 150_000L + 35_000L * (d % 3), "food", "Ăn với bạn", date)
            }

            if (offset == 0) {
                // Tháng này: hai khoản mua sắm làm danh mục vượt hạn mức để thấy cảnh báo.
                add(TransactionType.EXPENSE, 450_000, "shopping", "Áo khoác", day(2))
                add(TransactionType.EXPENSE, 520_000, "shopping", "Giày thể thao", day(3))
            } else {
                add(TransactionType.EXPENSE, 220_000, "shopping", "Sách và đồ dùng học tập", day(12))
                add(TransactionType.EXPENSE, 350_000, "shopping", "Quần áo", day(18))
            }
        }

        // Đánh giá "đáng/hối tiếc" cho các khoản chi cũ hơn 7 ngày; khoản gần đây để trống để Trang chủ nhắc đánh giá.
        var n = 0
        return out.map { tx ->
            if (tx.type != TransactionType.EXPENSE || tx.amount < 80_000 || tx.date.isAfter(today.minusDays(8))) return@map tx
            n++
            when (n % 5) {
                0 -> tx.copy(worth = Worth.REGRET, worthReasons = if (n % 2 == 0) "Bốc đồng|Giá cao" else "Không cần thiết")
                1, 2 -> tx.copy(worth = Worth.GOOD)
                3 -> tx.copy(worth = Worth.OKAY)
                else -> tx
            }
        }
    }
}
