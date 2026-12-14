package com.example.spendly.presentation.statistics

import com.example.spendly.utils.ThemeColors
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import android.content.res.ColorStateList
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.example.spendly.R
import com.example.spendly.domain.transaction.MoneyFormat
import com.example.spendly.domain.transaction.Period
import com.example.spendly.databinding.FragmentStatisticsBinding
import com.example.spendly.databinding.ItemStatisticsCategoryBinding
import com.example.spendly.utils.HasBottomToolbar
import com.example.spendly.utils.NavigationHelper

class StatisticsFragment : Fragment(), HasBottomToolbar {

    private var _binding: FragmentStatisticsBinding? = null
    private val binding get() = _binding!!

    private lateinit var viewModel: StatisticsViewModel

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentStatisticsBinding.inflate(inflater, container, false)
        viewModel = ViewModelProvider(this)[StatisticsViewModel::class.java]
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        NavigationHelper.setupBottomToolbar(binding.viewToolbar, NavigationHelper.Destination.STATISTICS, binding.statisticsScroll)
        setupSelectorListeners()
        binding.budgetCard.root.setOnClickListener { showBudgetDialog() }
        observeViewModel()
    }

    private fun setupSelectorListeners() {
        val periodSelector = binding.periodSelector

        periodSelector.btnPeriodWeek.setOnClickListener {
            viewModel.setPeriod(Period.WEEK)
        }
        periodSelector.btnPeriodYear.setOnClickListener {
            viewModel.setPeriod(Period.YEAR)
        }
        periodSelector.btnPeriodMonth.setOnClickListener {
            viewModel.setPeriod(Period.MONTH)
        }

        periodSelector.btnChartTypeBar.setOnClickListener {
            viewModel.setChartType(ChartType.BAR)
        }
        periodSelector.btnChartTypePie.setOnClickListener {
            viewModel.setChartType(ChartType.PIE)
        }
    }

    private fun observeViewModel() {
        viewModel.uiState.observe(viewLifecycleOwner) { state ->
            renderPeriodSelector(state.period)
            renderChartTypeSelector(state.chartType)

            // Render Chart Card
            binding.chartCard.tvChartTotalLabel.text = state.totalLabel
            binding.chartCard.tvChartTotalAmount.text = state.totalAmountFormatted
            binding.chartCard.tvChartEmpty.visibility = if (state.isEmpty) View.VISIBLE else View.GONE

            if (state.chartType == ChartType.BAR) {
                binding.chartCard.barChartView.visibility = View.VISIBLE
                binding.chartCard.pieChartView.visibility = View.GONE
                binding.chartCard.barChartView.setData(state.barItems)

                // Show comparison card, hide category list
                binding.comparisonCard.root.visibility = View.VISIBLE
                binding.categoryList.root.visibility = View.GONE

                binding.comparisonCard.tvComparisonTitle.text = state.comparisonTitle
                binding.comparisonCard.tvComparisonPercent.text = state.comparisonPercent
                binding.comparisonCard.tvComparisonDesc.text = state.comparisonDesc
                renderTrend(state.comparisonTrend)
            } else {
                binding.chartCard.barChartView.visibility = View.GONE
                binding.chartCard.pieChartView.visibility = View.VISIBLE
                binding.chartCard.pieChartView.setData(state.pieSlices)
                // Không có chi tiêu thì không vẽ hình tròn rỗng.
                binding.chartCard.pieChartView.visibility = if (state.isEmpty) View.GONE else View.VISIBLE

                // Show category list, hide comparison card
                binding.comparisonCard.root.visibility = View.GONE
                binding.categoryList.root.visibility = View.VISIBLE

                renderCategoryList(state.categoryList)
            }

            // Render Budget Card
            binding.budgetCard.tvBudgetTitle.text = state.budgetTitle
            binding.budgetCard.tvBudgetUsed.text = state.budgetUsedText
            binding.budgetCard.progressBudget.progress = state.budgetProgress
            binding.budgetCard.tvBudgetRemaining.text = state.budgetRemainingText
            binding.budgetCard.tvBudgetHint.text = state.budgetHint
            binding.budgetCard.tvBudgetHint.visibility = if (state.budgetHint.isEmpty()) View.GONE else View.VISIBLE
            binding.budgetCard.progressBudget.setIndicatorColor(
                if (state.budgetOver) ThemeColors.danger(requireContext()) else ThemeColors.primary(requireContext()),
            )
            binding.budgetCard.tvBudgetRemaining.setTextColor(
                if (state.budgetOver) ThemeColors.danger(requireContext()) else ThemeColors.muted(requireContext()),
            )
            lastMonthlyBudget = state.monthlyBudget
        }
    }

    private var lastMonthlyBudget: Long? = null

    /** Chi ít hơn kỳ trước là tin tốt (xanh, mũi tên xuống); chi nhiều hơn là cảnh báo (đỏ, mũi tên lên). */
    private fun renderTrend(trend: Trend) {
        val card = binding.comparisonCard
        val color = when (trend) {
            Trend.DOWN -> ThemeColors.success(requireContext())
            Trend.UP -> ThemeColors.danger(requireContext())
            else -> ThemeColors.muted(requireContext())
        }
        card.tvComparisonPercent.setTextColor(color)
        card.ivComparisonIcon.imageTintList = ColorStateList.valueOf(color)
        card.ivComparisonIcon.scaleY = if (trend == Trend.UP) -1f else 1f
        card.ivComparisonIcon.visibility = if (trend == Trend.UNKNOWN || trend == Trend.SAME) View.INVISIBLE else View.VISIBLE
    }

    private fun showBudgetDialog() {
        val input = EditText(requireContext()).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            hint = getString(R.string.stats_budget_dialog_hint)
            lastMonthlyBudget?.let { setText(MoneyFormat.group(it)) }
            setSelection(text.length)
            addTextChangedListener(object : TextWatcher {
                private var busy = false
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) = Unit
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    if (busy) return
                    busy = true
                    val digits = s.toString().filter { it in '0'..'9' }.take(12).trimStart('0')
                    val f = if (digits.isEmpty()) "" else MoneyFormat.group(digits.toLong())
                    if (f != s.toString()) { setText(f); setSelection(f.length) }
                    busy = false
                }
            })
        }
        val pad = (20 * resources.displayMetrics.density).toInt()
        val container = android.widget.FrameLayout(requireContext()).apply {
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }
        val builder = AlertDialog.Builder(requireContext())
            .setTitle(R.string.stats_budget_dialog_title)
            .setView(container)
            .setNegativeButton(R.string.entry_cancel, null)
            .setPositiveButton(R.string.stats_budget_save) { _, _ ->
                val amount = MoneyFormat.parse(input.text.toString())
                if (amount == null) {
                    Toast.makeText(requireContext(), R.string.stats_budget_invalid, Toast.LENGTH_SHORT).show()
                } else {
                    viewModel.setMonthlyBudget(amount)
                }
            }
        if (lastMonthlyBudget != null) {
            builder.setNeutralButton(R.string.stats_budget_clear) { _, _ -> viewModel.setMonthlyBudget(null) }
        }
        builder.show()
    }

    private fun renderPeriodSelector(period: Period) {
        val ps = binding.periodSelector

        resetSelectorPill(ps.btnPeriodWeek)
        resetSelectorPill(ps.btnPeriodYear)
        resetSelectorPill(ps.btnPeriodMonth)

        when (period) {
            Period.WEEK -> highlightSelectorPill(ps.btnPeriodWeek)
            Period.MONTH -> highlightSelectorPill(ps.btnPeriodMonth)
            Period.YEAR -> highlightSelectorPill(ps.btnPeriodYear)
        }
    }

    private fun renderChartTypeSelector(chartType: ChartType) {
        val ps = binding.periodSelector

        resetSelectorPill(ps.btnChartTypeBar)
        resetSelectorPill(ps.btnChartTypePie)

        when (chartType) {
            ChartType.BAR -> highlightSelectorPill(ps.btnChartTypeBar)
            ChartType.PIE -> highlightSelectorPill(ps.btnChartTypePie)
        }
    }

    private fun highlightSelectorPill(textView: TextView) {
        textView.setBackgroundResource(R.drawable.bg_statistics_pill_active)
        textView.setTextColor(ThemeColors.text(requireContext()))
        textView.setTypeface(null, android.graphics.Typeface.BOLD)
    }

    private fun resetSelectorPill(textView: TextView) {
        textView.background = null
        textView.setTextColor(ThemeColors.muted(requireContext()))
        textView.setTypeface(null, android.graphics.Typeface.NORMAL)
    }

    private fun renderCategoryList(categories: List<CategoryDataItem>) {
        val container = binding.categoryList.layoutCategoryContainer
        container.removeAllViews()

        val inflater = LayoutInflater.from(requireContext())
        categories.forEach { item ->
            val itemBinding = ItemStatisticsCategoryBinding.inflate(inflater, container, false)
            itemBinding.viewCatColorDot.backgroundTintList = android.content.res.ColorStateList.valueOf(
                Color.parseColor(item.colorHex)
            )
            itemBinding.tvCatName.text = item.name
            itemBinding.tvCatPercent.text = item.percentage
            itemBinding.tvCatAmount.text = item.amountFormatted
            container.addView(itemBinding.root)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}