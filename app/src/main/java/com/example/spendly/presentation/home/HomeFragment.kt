package com.example.spendly.presentation.home

import com.example.spendly.data.recurring.RecurringRunner
import com.example.spendly.utils.ThemeColors
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.example.spendly.R
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.transaction.BudgetStore
import com.example.spendly.data.transaction.CategoryRepository
import com.example.spendly.data.transaction.TransactionRepository
import com.example.spendly.databinding.FragmentHomeBinding
import com.example.spendly.databinding.ItemHomeRowBinding
import com.example.spendly.domain.transaction.BudgetCalculator
import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.RegretCalculator
import com.example.spendly.domain.transaction.DateLabels
import com.example.spendly.domain.transaction.MoneyFormat
import com.example.spendly.domain.transaction.Period
import com.example.spendly.domain.transaction.StatisticsCalculator
import com.example.spendly.domain.transaction.Transaction
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.presentation.transaction.TransactionUi
import java.time.LocalDate
import com.example.spendly.utils.NavigationHelper
import com.example.spendly.utils.SampleDataLoader
import com.example.spendly.MainActivity
import com.example.spendly.presentation.review.ExpenseReviewFragment
import com.example.spendly.presentation.transaction.add.BudgetFragment
import com.example.spendly.presentation.receipt.ReceiptFragment
import com.example.spendly.presentation.voice.VoiceExpenseFragment
import com.example.spendly.presentation.transaction.add.AddTransactionSheet
import androidx.core.graphics.ColorUtils
import com.example.spendly.utils.HasBottomToolbar

class HomeFragment : Fragment(), HasBottomToolbar {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private var book: CategoryBook = CategoryBook.DEFAULT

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
        NavigationHelper.setupBottomToolbar(binding.bottomToolbar, NavigationHelper.Destination.HOME, binding.homeScroll)
        AuthRepository.getInstance(requireContext()).currentUser()?.let { user ->
            binding.viewHomeHeader.tvGreetingTitle.text = getString(R.string.spendly_greeting, user.displayName)
        }
        bindSpendingData()
        binding.viewQuickaddSection.btnQuickAddMic.setOnClickListener { (activity as? MainActivity)?.navigateToFragment(VoiceExpenseFragment()) }
        binding.viewQuickaddSection.btnQuickAddPlus.setOnClickListener {
            (activity as? MainActivity)?.let { AddTransactionSheet.show(it, NavigationHelper.Destination.HOME) }
        }
        binding.viewUtilitiesSection.cardBudget.setOnClickListener { (activity as? MainActivity)?.navigateToFragment(BudgetFragment()) }
        binding.viewUtilitiesSection.cardScanNotification.setOnClickListener { (activity as? MainActivity)?.navigateToFragment(ReceiptFragment()) }
        binding.viewUtilitiesSection.cardExpenseReport.setOnClickListener { (activity as? MainActivity)?.let { NavigationHelper.navigateTo(it, NavigationHelper.Destination.STATISTICS) } }
        binding.viewUtilitiesSection.cardSettingsUtility.setOnClickListener { (activity as? MainActivity)?.let { NavigationHelper.navigateTo(it, NavigationHelper.Destination.SETTINGS) } }

        // Tìm kiếm → Lịch sử (có ô tìm); ảnh hồ sơ → Cài đặt.
        binding.viewHomeHeader.btnHeaderSearch.setOnClickListener { (activity as? MainActivity)?.let { NavigationHelper.navigateTo(it, NavigationHelper.Destination.HISTORY) } }
        binding.viewHomeHeader.btnHeaderProfile.setOnClickListener { (activity as? MainActivity)?.let { NavigationHelper.navigateTo(it, NavigationHelper.Destination.SETTINGS) } }

        // Lối tắt danh mục: mở form thêm chi tiêu với danh mục đã chọn sẵn.
        val shortcuts = mapOf(
            binding.viewQuickaddSection.catFood to "food",
            binding.viewQuickaddSection.catShopping to "shopping",
            binding.viewQuickaddSection.catTransport to "transport",
            binding.viewQuickaddSection.catOther to "other",
        )
        for ((tile, id) in shortcuts) tile.setOnClickListener {
            (activity as? MainActivity)?.navigateToFragment(
                com.example.spendly.presentation.transaction.add.ExpenseEntryFragment.newAddInCategory(id),
            )
        }
    }

    /** Điền số liệu thật của người dùng đang đăng nhập vào các thẻ trên Trang chủ. */
    private fun bindSpendingData() {
        val user = AuthRepository.getInstance(requireContext()).currentUser() ?: return
        val today = LocalDate.now()
        RecurringRunner.runFor(requireContext(), user.id, today) // tạo các khoản định kỳ đã đến hạn trước khi tính số liệu
        val all = TransactionRepository.getInstance(requireContext()).getAll(user.id)
        book = CategoryRepository.getInstance(requireContext()).load(user.id)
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

        bindHeaderDate(today)
        bindToday(all, today)
        bindRecent(all, today)
        bindCategories(month.categories, month.total)
        bindAlerts(user.id, all, today)
        bindSampleBanner(user.id, all)
    }

    /** Tài khoản trống thì hiện banner nạp dữ liệu mẫu; nạp xong vẽ lại Trang chủ. */
    private fun bindSampleBanner(userId: String, all: List<Transaction>) {
        val banner = binding.tvHomeSampleBanner
        if (all.isNotEmpty()) {
            banner.visibility = View.GONE
            return
        }
        banner.visibility = View.VISIBLE
        banner.setOnClickListener {
            SampleDataLoader.load(requireContext(), userId)
            bindSpendingData()
        }
    }

    private fun bindHeaderDate(today: LocalDate) {
        val header = binding.viewHomeHeader
        header.tvHeaderDate.text = DateLabels.headerDate(today)
        val hour = java.time.LocalTime.now().hour
        header.tvHeaderDaySegment.text = DateLabels.daySegmentName(hour)
        header.tvHeaderDaySegment.setCompoundDrawablesRelativeWithIntrinsicBounds(
            if (DateLabels.isDaytime(hour)) R.drawable.ic_sun else R.drawable.ic_moon, 0, 0, 0,
        )
    }

    /** Thẻ "Chi hôm nay": tổng và tối đa 3 khoản chi mới nhất trong ngày. */
    private fun bindToday(all: List<Transaction>, today: LocalDate) {
        val card = binding.viewDashboardRow.viewTodaySpendingCard
        val todays = all.filter { it.type == TransactionType.EXPENSE && it.date == today }
        val rows = listOf(
            card.rowToday1 to (card.tvTodayTitle1 to card.tvTodayAmount1),
            card.rowToday2 to (card.tvTodayTitle2 to card.tvTodayAmount2),
            card.rowToday3 to (card.tvTodayTitle3 to card.tvTodayAmount3),
        )
        card.tvTodayEmpty.visibility = if (todays.isEmpty()) View.VISIBLE else View.GONE
        card.tvTodaySub.text = if (todays.isEmpty()) "" else
            "${todays.size} khoản · ${MoneyFormat.vnd(todays.sumOf { it.amount })}"
        rows.forEachIndexed { i, (row, texts) ->
            val tx = todays.getOrNull(i)
            row.visibility = if (tx == null) View.GONE else View.VISIBLE
            if (tx != null) {
                texts.first.text = tx.title
                texts.second.text = MoneyFormat.vnd(tx.amount)
            }
        }
    }

    /** Banner cảnh báo hạn mức danh mục và nhắc đánh giá khoản chi gần đây. */
    private fun bindAlerts(userId: String, all: List<Transaction>, today: LocalDate) {
        val limits = BudgetStore.getInstance(requireContext()).getCategoryLimits(userId)
        val over = BudgetCalculator.overLimit(BudgetCalculator.categoryStatuses(all, limits, today, book))
        val alert = binding.tvHomeLimitAlert
        if (over.isEmpty()) {
            alert.visibility = View.GONE
        } else {
            val first = over.first()
            val more = if (over.size > 1) " (và ${over.size - 1} danh mục khác)" else ""
            alert.text = "${first.category.name} đã vượt hạn mức ${MoneyFormat.vnd(first.overBy)}$more"
            alert.visibility = View.VISIBLE
            alert.setOnClickListener { (activity as? MainActivity)?.navigateToFragment(BudgetFragment()) }
        }

        val pending = RegretCalculator.pendingReviews(all, today)
        val prompt = binding.tvHomeReviewPrompt
        if (pending.isEmpty()) {
            prompt.visibility = View.GONE
        } else {
            val tx = pending.first()
            prompt.text = "Khoản \"${tx.title}\" (${MoneyFormat.vnd(tx.amount)}) có đáng không? Chạm để đánh giá" +
                if (pending.size > 1) " · còn ${pending.size - 1} khoản khác" else ""
            prompt.visibility = View.VISIBLE
            prompt.setOnClickListener {
                (activity as? MainActivity)?.navigateToFragment(ExpenseReviewFragment.newInstance(tx.id))
            }
        }
    }

    private fun bindComparison(view: android.widget.TextView, percent: Int?, suffix: String) {
        when {
            percent == null -> {
                view.text = getString(R.string.home_no_comparison)
                view.setTextColor(ThemeColors.muted(requireContext()))
            }
            percent > 0 -> {
                view.text = "↑ $percent%$suffix"
                view.setTextColor(ThemeColors.danger(requireContext())) // chi nhiều hơn: màu cảnh báo
            }
            percent < 0 -> {
                view.text = "↓ ${-percent}%$suffix"
                view.setTextColor(ThemeColors.success(requireContext())) // chi ít hơn: màu tốt
            }
            else -> {
                view.text = "→ 0%$suffix"
                view.setTextColor(ThemeColors.muted(requireContext()))
            }
        }
    }

    /**
     * 6 cột nhỏ T.. là tổng chi 6 tháng gần nhất; cột cuối (tháng này) tô đậm.
     * Cột tháng trước dùng màu nhấn pha trong suốt: thẻ nền đã là colorPrimaryContainer,
     * nếu tô cột bằng đúng màu đó thì cột "biến mất" (lỗi cũ: chỉ thấy 1 cột).
     */
    private fun bindMonthBars(container: android.widget.LinearLayout, all: List<Transaction>, today: LocalDate) {
        val ctx = requireContext()
        val totals = StatisticsCalculator.lastMonthsTotals(all, today, 6)
        val max = totals.maxOf { it.second }.coerceAtLeast(1L)
        val density = resources.displayMetrics.density
        val primary = ThemeColors.primary(ctx)
        val past = ColorUtils.setAlphaComponent(primary, 70)
        totals.forEachIndexed { i, (ym, total) ->
            val col = container.getChildAt(i) as? android.view.ViewGroup ?: return@forEachIndexed
            val bar = col.getChildAt(0)
            val label = col.getChildAt(1) as? android.widget.TextView
            val current = i == totals.lastIndex
            val heightDp = 6 + 34f * total / max
            bar.layoutParams = bar.layoutParams.also { it.height = (heightDp * density).toInt() }
            bar.backgroundTintList = ColorStateList.valueOf(if (current) primary else past)
            label?.text = "T${ym.monthValue}"
            label?.setTextColor(if (current) primary else ThemeColors.muted(ctx))
            label?.setTypeface(null, if (current) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
        }
    }

    private fun bindRecent(all: List<Transaction>, today: LocalDate) {
        val card = binding.viewRecentSection.viewRecentActivityCard
        card.layoutRecentItems.removeAllViews()
        val recent = all.take(4) // getAll đã sắp mới nhất trước
        card.tvRecentEmpty.visibility = if (recent.isEmpty()) View.VISIBLE else View.GONE
        recent.forEach { tx ->
            val cat = book.byIdOrOther(tx.categoryId, tx.type)
            val row = ItemHomeRowBinding.inflate(layoutInflater, card.layoutRecentItems, false)
            row.ivHomeRowIcon.setImageResource(TransactionUi.iconRes(cat.id))
            row.ivHomeRowIcon.imageTintList = ColorStateList.valueOf(Color.parseColor(cat.colorHex))
            row.ivHomeRowIcon.backgroundTintList = ColorStateList.valueOf(TransactionUi.softColor(cat.colorHex))
            row.tvHomeRowTitle.text = tx.title
            row.tvHomeRowSub.text = DateLabels.relative(tx.date, today)
            row.tvHomeRowTrailing.text = MoneyFormat.signed(tx.amount, tx.type)
            row.tvHomeRowTrailing.setTextColor(TransactionUi.amountColor(requireContext(), tx.type))
            card.layoutRecentItems.addView(row.root)
        }
    }

    private fun bindCategories(shares: List<com.example.spendly.domain.transaction.CategoryShare>, total: Long) {
        val card = binding.viewRecentSection.viewRecentCategoriesCard
        card.layoutCategoryItems.removeAllViews()
        val top = shares.take(5)
        card.tvCategoryEmpty.visibility = if (top.isEmpty()) View.VISIBLE else View.GONE
        top.forEach { share ->
            val cat = book.byIdOrOther(share.categoryId, TransactionType.EXPENSE)
            val row = ItemHomeRowBinding.inflate(layoutInflater, card.layoutCategoryItems, false)
            row.ivHomeRowIcon.setImageResource(TransactionUi.iconRes(cat.id))
            row.ivHomeRowIcon.imageTintList = ColorStateList.valueOf(Color.parseColor(cat.colorHex))
            row.ivHomeRowIcon.backgroundTintList = ColorStateList.valueOf(TransactionUi.softColor(cat.colorHex))
            row.tvHomeRowTitle.text = cat.name
            row.tvHomeRowSub.text = MoneyFormat.vnd(share.amount)
            row.tvHomeRowTrailing.text = "${share.percent}%"
            row.tvHomeRowTrailing.setTextColor(ThemeColors.muted(requireContext()))
            card.layoutCategoryItems.addView(row.root)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
