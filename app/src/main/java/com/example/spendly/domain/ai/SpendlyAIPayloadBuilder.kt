package com.example.spendly.domain.ai

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToLong

object SpendlyAIPayloadBuilder {

    data class TxRecord(
        val id: Long,
        val isIncome: Boolean,
        val amount: Long,
        val categoryName: String,
        val title: String,
        val dateIso: String, // Định dạng yyyy-MM-dd
        val worthLabel: String = "", // "Đáng", "Tạm được", "Hối tiếc" hoặc ""
        val worthReason: String = ""
    )

    data class CategoryLimitRecord(
        val categoryName: String,
        val limitAmount: Long
    )

    fun buildPayload(
        userDisplayName: String,
        monthlyBudget: Long,
        transactions: List<TxRecord>,
        categoryLimits: List<CategoryLimitRecord> = emptyList(),
        today: LocalDate = LocalDate.now()
    ): JSONObject {
        val currentMonth = YearMonth.from(today)
        val daysElapsed = today.dayOfMonth.coerceAtLeast(1)
        val totalDaysInMonth = currentMonth.lengthOfMonth()

        val parsedTx = transactions.mapNotNull { tx ->
            runCatching { LocalDate.parse(tx.dateIso) }.getOrNull()?.let { date ->
                tx to date
            }
        }

        val currentMonthTx = parsedTx.filter { (_, date) -> YearMonth.from(date) == currentMonth }
        val currentIncome = currentMonthTx.filter { it.first.isIncome }.sumOf { it.first.amount }
        val currentExpenses = currentMonthTx.filter { !it.first.isIncome }
        val currentExpenseTotal = currentExpenses.sumOf { it.first.amount }

        val dailyAvgThisMonth = currentExpenseTotal / daysElapsed
        val projectedMonthEnd = dailyAvgThisMonth * totalDaysInMonth

        // Phân bổ theo danh mục tháng hiện tại + so với hạn mức
        val limitMap = categoryLimits.associate { it.categoryName to it.limitAmount }
        val expenseByCategory = currentExpenses
            .groupBy { it.first.categoryName }
            .mapValues { (_, items) -> items.sumOf { it.first.amount } }

        val categoryJson = JSONObject()
        expenseByCategory.entries
            .sortedByDescending { it.value }
            .forEach { (catName, spent) ->
                val limit = limitMap[catName] ?: 0L
                val pct = if (limit > 0) ((spent * 1000.0 / limit).roundToLong() / 10.0) else null
                categoryJson.put(catName, JSONObject().apply {
                    put("da_chi", spent)
                    if (limit > 0) {
                        put("han_muc", limit)
                        put("ty_le_pct", pct)
                    }
                })
            }

        // Xu hướng 4 tháng gần nhất (gồm tháng hiện tại + 3 tháng trước)
        val historyMonthsJson = JSONArray()
        val prevMonthsTotals = mutableListOf<Long>()
        for (i in 3 downTo 1) {
            val ym = currentMonth.minusMonths(i.toLong())
            val monthTx = parsedTx.filter { (_, date) -> YearMonth.from(date) == ym }
            val mIncome = monthTx.filter { it.first.isIncome }.sumOf { it.first.amount }
            val mExpense = monthTx.filter { !it.first.isIncome }.sumOf { it.first.amount }
            if (mIncome > 0 || mExpense > 0) {
                prevMonthsTotals.add(mExpense)
                val topCat = monthTx
                    .filter { !it.first.isIncome }
                    .groupBy { it.first.categoryName }
                    .maxByOrNull { (_, list) -> list.sumOf { it.first.amount } }
                    ?.key ?: "Chưa có"

                historyMonthsJson.put(JSONObject().apply {
                    put("thang", ym.toString())
                    put("tong_thu", mIncome)
                    put("tong_chi", mExpense)
                    put("danh_muc_cao_nhat", topCat)
                })
            }
        }

        // Thói quen cuối tuần vs ngày thường (trong 90 ngày gần nhất)
        val cutoff90 = today.minusDays(90)
        val recent90Expenses = parsedTx.filter { (tx, date) -> !tx.isIncome && !date.isBefore(cutoff90) }
        val weekendTx = recent90Expenses.filter { (_, d) ->
            d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY
        }
        val weekdayTx = recent90Expenses.filter { (_, d) ->
            d.dayOfWeek != DayOfWeek.SATURDAY && d.dayOfWeek != DayOfWeek.SUNDAY
        }
        val weekendAvgPerTx = if (weekendTx.isNotEmpty()) weekendTx.sumOf { it.first.amount } / weekendTx.size else 0L
        val weekdayAvgPerTx = if (weekdayTx.isNotEmpty()) weekdayTx.sumOf { it.first.amount } / weekdayTx.size else 0L

        // Khoản chi hối tiếc trong tháng
        val regretTx = currentExpenses.filter {
            it.first.worthLabel.equals("REGRET", ignoreCase=true) ||
            it.first.worthLabel.equals("Hối tiếc", ignoreCase = true)
        }
        val regretTotal = regretTx.sumOf { it.first.amount }
        val regretReasons = regretTx.mapNotNull { it.first.worthReason.takeIf { r -> r.isNotBlank() } }.distinct()

        // 15 giao dịch gần nhất để AI trích dẫn cụ thể khi được hỏi
        val recent30Json = JSONArray()
        parsedTx
            .sortedWith(compareByDescending<Pair<TxRecord, LocalDate>> { it.second }.thenByDescending { it.first.id })
            .take(30)
            .forEach { (tx, _) ->
                recent30Json.put(JSONObject().apply {
                    put("ngay", tx.dateIso)
                    put("loai", if (tx.isIncome) "Thu" else "Chi")
                    put("danh_muc", tx.categoryName)
                    put("tieu_de", tx.title)
                    put("so_tien", tx.amount)
                    if (tx.worthLabel.isNotBlank()) put("cam_nhan", tx.worthLabel)
                })
            }

        val budgetUsedPct = if (monthlyBudget > 0) {
            (currentExpenseTotal * 1000.0 / monthlyBudget).roundToLong() / 10.0
        } else 0.0

        return JSONObject().apply {
            put("tai_khoan", userDisplayName)
            put("ngay_hien_tai", today.toString())
            put("thang_hien_tai", JSONObject().apply {
                put("tong_thu", currentIncome)
                put("tong_chi", currentExpenseTotal)
                put("so_du_rong", currentIncome - currentExpenseTotal)
                put("ngan_sach_thang", monthlyBudget)
                put("ty_le_dung_ngan_sach_pct", budgetUsedPct)
                put("chi_trung_binh_ngay", dailyAvgThisMonth)
                put("du_kien_chi_cuoi_thang_theo_toc_do", projectedMonthEnd)
                put("chi_theo_danh_muc", categoryJson)
            })
            put("thoi_quen_chi_tieu", JSONObject().apply {
                put("cac_thang_truoc", historyMonthsJson)
                put("trung_binh_chi_moi_thang_truoc", if (prevMonthsTotals.isNotEmpty()) prevMonthsTotals.average().roundToLong() else 0L)
                put("trung_binh_moi_lan_chi_cuoi_tuan", weekendAvgPerTx)
                put("trung_binh_moi_lan_chi_ngay_thuong", weekdayAvgPerTx)
                put("so_khoan_hoi_tiec_thang_nay", regretTx.size)
                put("tong_tien_hoi_tiec_thang_nay", regretTotal)
                put("ly_do_hoi_tiec_thuong_gap", JSONArray(regretReasons))
            })
            put("giao_dich_gan_nhat", recent30Json)
        }
    }
}