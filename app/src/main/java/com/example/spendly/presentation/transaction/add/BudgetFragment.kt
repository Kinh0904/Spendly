package com.example.spendly.presentation.transaction.add

import com.example.spendly.utils.ThemeColors
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.transaction.BudgetStore
import com.example.spendly.data.transaction.CategoryRepository
import com.example.spendly.data.transaction.TransactionRepository
import com.example.spendly.databinding.FragmentBudgetBinding
import com.example.spendly.domain.transaction.BudgetCalculator
import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.CategoryLimitStatus
import com.example.spendly.domain.transaction.LimitLevel
import com.example.spendly.domain.transaction.MoneyFormat
import com.example.spendly.domain.transaction.Period
import com.example.spendly.domain.transaction.StatisticsCalculator
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.domain.transaction.TxCategory
import com.example.spendly.presentation.common.MoneyInput
import com.example.spendly.utils.NavigationHelper
import java.time.LocalDate
import com.example.spendly.utils.HasBottomToolbar

/** Ngân sách tháng này: tổng ngân sách và hạn mức theo từng danh mục, tính từ giao dịch thật. */
class BudgetFragment : Fragment(), HasBottomToolbar {

    private var _binding: FragmentBudgetBinding? = null
    private val binding get() = _binding!!

    private lateinit var userId: String
    private var book: CategoryBook = CategoryBook.DEFAULT
    private val store get() = BudgetStore.getInstance(requireContext())

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentBudgetBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val user = AuthRepository.getInstance(requireContext()).currentUser() ?: return
        userId = user.id
        book = CategoryRepository.getInstance(requireContext()).load(userId)

        binding.navBack.setOnClickListener { parentFragmentManager.popBackStack() }
        binding.setLimit.setOnClickListener { pickCategory() }
        binding.totalCard.setOnClickListener { editMonthly() }
        NavigationHelper.setupBottomToolbar(binding.viewToolbar, NavigationHelper.Destination.STATISTICS)
        render()
    }

    private fun render() {
        val today = LocalDate.now()
        binding.budgetTitle.text = "Ngân sách tháng ${today.monthValue}"
        val all = TransactionRepository.getInstance(requireContext()).getAll(userId)
        val spent = StatisticsCalculator.compute(all, Period.MONTH, today).total
        val monthly = store.getMonthly(userId)

        if (monthly == null) {
            binding.totalUsed.text = "Đã chi ${MoneyFormat.vnd(spent)}"
            binding.totalProgress.progress = 0
            binding.remaining.text = "Chạm vào thẻ này để đặt ngân sách tháng"
        } else {
            val pct = (spent * 100 / monthly).toInt()
            binding.totalUsed.text = "Đã dùng ${MoneyFormat.group(spent)} / ${MoneyFormat.vnd(monthly)}"
            binding.totalProgress.progress = pct.coerceAtMost(100)
            binding.remaining.text = if (spent > monthly) "Vượt ngân sách ${MoneyFormat.vnd(spent - monthly)}"
            else "Còn ${MoneyFormat.vnd(monthly - spent)}"
        }

        val statuses = BudgetCalculator.categoryStatuses(all, store.getCategoryLimits(userId), today, book)
        binding.budgetEmpty.visibility = if (statuses.isEmpty()) View.VISIBLE else View.GONE
        binding.budgetRows.removeAllViews()
        statuses.forEach { binding.budgetRows.addView(buildRow(it)) }
    }

    private fun buildRow(s: CategoryLimitStatus): View {
        val ctx = requireContext()
        val levelText = when (s.level) {
            LimitLevel.OVER -> "Vượt · ${s.percent}%"
            LimitLevel.NEAR -> "Gần hạn mức · ${s.percent}%"
            LimitLevel.SAFE -> "An toàn · ${s.percent}%"
        }
        val levelColor = when (s.level) {
            LimitLevel.OVER -> ThemeColors.danger(ctx)
            LimitLevel.NEAR -> ThemeColors.warning(ctx)
            LimitLevel.SAFE -> ThemeColors.success(ctx)
        }
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(ThemeColors.surface(ctx))
            isClickable = true
            setOnClickListener { editLimit(s.category) }
        }
        val line = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        line.addView(TextView(ctx).apply {
            text = "${s.category.emoji.ifBlank { "•" }}  ${s.category.name}"
            textSize = 14f; setTextColor(ThemeColors.text(ctx)); layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        line.addView(TextView(ctx).apply { text = levelText; textSize = 11f; setTextColor(levelColor) })
        row.addView(line)
        val detail = "${MoneyFormat.group(s.used)} / ${MoneyFormat.vnd(s.limit)}" +
            if (s.overBy > 0) " · vượt ${MoneyFormat.vnd(s.overBy)}" else ""
        row.addView(TextView(ctx).apply { text = detail; textSize = 12f; setTextColor(ThemeColors.muted(ctx)); setPadding(0, dp(6), 0, dp(7)) })
        row.addView(
            ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100; progress = s.percent.coerceAtMost(100)
                progressTintList = ColorStateList.valueOf(if (s.level == LimitLevel.OVER) ThemeColors.danger(ctx) else ThemeColors.primary(ctx))
            },
            LinearLayout.LayoutParams(-1, dp(6)),
        )
        val card = com.google.android.material.card.MaterialCardView(ctx).apply {
            radius = dp(18).toFloat(); cardElevation = 0f; setCardBackgroundColor(ThemeColors.surface(ctx)); addView(row)
        }
        return card.also { it.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) } }
    }

    private fun editMonthly() {
        MoneyInput.prompt(requireContext(), "Ngân sách tháng", "Số tiền mỗi tháng (đ)", store.getMonthly(userId), "Xóa ngân sách") {
            store.setMonthly(userId, it); render()
        }
    }

    /** Chọn danh mục chi để đặt hạn mức. */
    private fun pickCategory() {
        val cats = book.forType(TransactionType.EXPENSE)
        val limits = store.getCategoryLimits(userId)
        val items = cats.map { c -> c.name + (limits[c.id]?.let { "  ·  ${MoneyFormat.vnd(it)}" } ?: "") }.toTypedArray()
        AlertDialog.Builder(requireContext()).setTitle("Chọn danh mục")
            .setItems(items) { _, i -> editLimit(cats[i]) }.show()
    }

    private fun editLimit(cat: TxCategory) {
        MoneyInput.prompt(requireContext(), "Hạn mức · ${cat.name}", "Hạn mức tháng (đ)", store.getCategoryLimits(userId)[cat.id], "Xóa hạn mức") {
            store.setCategoryLimit(userId, cat.id, it); render()
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onDestroyView() { super.onDestroyView(); _binding = null }
}
