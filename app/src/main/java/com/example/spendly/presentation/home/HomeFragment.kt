package com.example.spendly.presentation.home

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.example.spendly.R
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.transaction.TransactionRepository
import com.example.spendly.databinding.FragmentHomeBinding
import com.example.spendly.databinding.ItemHomeRowBinding
import com.example.spendly.domain.transaction.Categories
import com.example.spendly.domain.transaction.DateLabels
import com.example.spendly.domain.transaction.MoneyFormat
import com.example.spendly.domain.transaction.Period
import com.example.spendly.domain.transaction.StatisticsCalculator
import com.example.spendly.domain.transaction.Transaction
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.presentation.transaction.TransactionUi
import java.time.LocalDate
import com.example.spendly.utils.NavigationHelper
import com.example.spendly.MainActivity
import com.example.spendly.presentation.assistant.AssistantFragment
import com.example.spendly.presentation.category.CategoryFragment
import com.example.spendly.presentation.review.ExpenseReviewFragment
import com.example.spendly.presentation.transaction.add.BudgetFragment
import com.example.spendly.presentation.receipt.ReceiptFragment
import com.example.spendly.presentation.voice.VoiceExpenseFragment

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        NavigationHelper.setupBottomToolbar(binding.root, NavigationHelper.Destination.HOME)
        AuthRepository.getInstance(requireContext()).currentUser()?.let { user ->
            binding.viewHomeHeader.tvGreetingTitle.text = getString(R.string.spendly_greeting, user.displayName)
        }
        bindSpendingData()
        binding.viewQuickaddSection.btnQuickAddMic.setOnClickListener { (activity as? MainActivity)?.navigateToFragment(VoiceExpenseFragment()) }
        binding.viewQuickaddSection.btnQuickAddPlus.setOnClickListener {
            androidx.appcompat.app.AlertDialog.Builder(requireContext()).setTitle("Thêm giao dịch")
                .setItems(arrayOf("Nhập thủ công", "Ghi bằng giọng nói", "Quét hóa đơn")) { _, which ->
                    (activity as? MainActivity)?.navigateToFragment(when(which) { 0 -> com.example.spendly.presentation.transaction.add.ExpenseEntryFragment.newAdd(NavigationHelper.Destination.HOME); 1 -> VoiceExpenseFragment(); else -> ReceiptFragment() })
                }.show()
        }
        binding.viewUtilitiesSection.cardBudget.setOnClickListener { (activity as? MainActivity)?.navigateToFragment(BudgetFragment()) }
        binding.viewUtilitiesSection.cardScanNotification.setOnClickListener { (activity as? MainActivity)?.navigateToFragment(ReceiptFragment()) }
        binding.viewUtilitiesSection.cardExpenseReport.setOnClickListener { (activity as? MainActivity)?.navigateToFragment(AssistantFragment()) }
        binding.viewUtilitiesSection.cardSettingsUtility.setOnClickListener { (activity as? MainActivity)?.navigateToFragment(CategoryFragment()) }
    }

    /** Điền số liệu thật của người dùng đang đăng nhập vào các thẻ trên Trang chủ. */
    private fun bindSpendingData() {
        val user = AuthRepository.getInstance(requireContext()).currentUser() ?: return
        val today = LocalDate.now()
        val all = TransactionRepository.getInstance(requireContext()).getAll(user.id)
        val month = StatisticsCalculator.compute(all, Period.MONTH, today)
        val week = StatisticsCalculator.compute(all, Period.WEEK, today)

        val card = binding.viewMonthlySpendingCard
        card.tvMonthlyAmount.text = MoneyFormat.vnd(month.total)
        card.tvMonthlyPill.text = MoneyFormat.compact(month.total)
        bindComparison(card.tvMonthlyComparison, month.changePercent, "  so với tháng trước")
        bindMonthBars(card.layoutBarChart, all, today)

        val trend = binding.viewDashboardRow.viewSpendingTrendCard
        bindComparison(trend.tvTrendComparison, month.changePercent, " so với tháng trước")
        trend.tvTrendLabel.text = getString(R.string.home_this_week)
        trend.tvTrendAmount.text = MoneyFormat.compact(week.total)

        bindRecent(all, today)
        bindCategories(month.categories, month.total)
    }

    private fun bindComparison(view: android.widget.TextView, percent: Int?, suffix: String) {
        when {
            percent == null -> {
                view.text = getString(R.string.home_no_comparison)
                view.setTextColor(Color.parseColor("#7A7889"))
            }
            percent > 0 -> {
                view.text = "↑ $percent%$suffix"
                view.setTextColor(Color.parseColor(TransactionUi.EXPENSE_COLOR)) // chi nhiều hơn: màu cảnh báo
            }
            percent < 0 -> {
                view.text = "↓ ${-percent}%$suffix"
                view.setTextColor(Color.parseColor(TransactionUi.INCOME_COLOR)) // chi ít hơn: màu tốt
            }
            else -> {
                view.text = "→ 0%$suffix"
                view.setTextColor(Color.parseColor("#7A7889"))
            }
        }
    }

    /** 6 cột nhỏ T.. là tổng chi 6 tháng gần nhất; cột cuối (tháng này) tô đậm. */
    private fun bindMonthBars(container: android.widget.LinearLayout, all: List<Transaction>, today: LocalDate) {
        val totals = StatisticsCalculator.lastMonthsTotals(all, today, 6)
        val max = totals.maxOf { it.second }.coerceAtLeast(1L)
        val density = resources.displayMetrics.density
        totals.forEachIndexed { i, (ym, total) ->
            val col = container.getChildAt(i) as? android.view.ViewGroup ?: return@forEachIndexed
            val bar = col.getChildAt(0)
            val label = col.getChildAt(1) as? android.widget.TextView
            val heightDp = 4 + 36f * total / max
            bar.layoutParams = bar.layoutParams.also { it.height = (heightDp * density).toInt() }
            bar.backgroundTintList = ColorStateList.valueOf(Color.parseColor(if (i == totals.lastIndex) "#7C4DFF" else "#D1C7FB"))
            label?.text = "T${ym.monthValue}"
        }
    }

    private fun bindRecent(all: List<Transaction>, today: LocalDate) {
        val card = binding.viewRecentSection.viewRecentActivityCard
        card.layoutRecentItems.removeAllViews()
        val recent = all.take(4) // getAll đã sắp mới nhất trước
        card.tvRecentEmpty.visibility = if (recent.isEmpty()) View.VISIBLE else View.GONE
        recent.forEach { tx ->
            val cat = Categories.byIdOrOther(tx.categoryId, tx.type)
            val row = ItemHomeRowBinding.inflate(layoutInflater, card.layoutRecentItems, false)
            row.ivHomeRowIcon.setImageResource(TransactionUi.iconRes(cat.id))
            row.ivHomeRowIcon.imageTintList = ColorStateList.valueOf(Color.parseColor(cat.colorHex))
            row.ivHomeRowIcon.backgroundTintList = ColorStateList.valueOf(TransactionUi.softColor(cat.colorHex))
            row.tvHomeRowTitle.text = tx.title
            row.tvHomeRowSub.text = DateLabels.relative(tx.date, today)
            row.tvHomeRowTrailing.text = MoneyFormat.signed(tx.amount, tx.type)
            row.tvHomeRowTrailing.setTextColor(TransactionUi.amountColor(tx.type))
            card.layoutRecentItems.addView(row.root)
        }
    }

    private fun bindCategories(shares: List<com.example.spendly.domain.transaction.CategoryShare>, total: Long) {
        val card = binding.viewRecentSection.viewRecentCategoriesCard
        card.layoutCategoryItems.removeAllViews()
        val top = shares.take(5)
        card.tvCategoryEmpty.visibility = if (top.isEmpty()) View.VISIBLE else View.GONE
        top.forEach { share ->
            val cat = Categories.byIdOrOther(share.categoryId, TransactionType.EXPENSE)
            val row = ItemHomeRowBinding.inflate(layoutInflater, card.layoutCategoryItems, false)
            row.ivHomeRowIcon.setImageResource(TransactionUi.iconRes(cat.id))
            row.ivHomeRowIcon.imageTintList = ColorStateList.valueOf(Color.parseColor(cat.colorHex))
            row.ivHomeRowIcon.backgroundTintList = ColorStateList.valueOf(TransactionUi.softColor(cat.colorHex))
            row.tvHomeRowTitle.text = cat.name
            row.tvHomeRowSub.text = MoneyFormat.vnd(share.amount)
            row.tvHomeRowTrailing.text = "${share.percent}%"
            row.tvHomeRowTrailing.setTextColor(Color.parseColor("#7A7889"))
            card.layoutCategoryItems.addView(row.root)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
