package com.example.spendly.presentation.review

import com.example.spendly.utils.ThemeColors
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.example.spendly.MainActivity
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.transaction.CategoryRepository
import com.example.spendly.data.transaction.TransactionRepository
import com.example.spendly.databinding.FragmentRegretJournalBinding
import com.example.spendly.databinding.ItemHomeRowBinding
import com.example.spendly.domain.transaction.DateLabels
import com.example.spendly.domain.transaction.MoneyFormat
import com.example.spendly.domain.transaction.Period
import com.example.spendly.domain.transaction.RegretCalculator
import com.example.spendly.domain.transaction.StatisticsCalculator
import com.example.spendly.domain.transaction.Worth
import com.example.spendly.presentation.transaction.TransactionUi
import com.example.spendly.presentation.transaction.add.ExpenseEntryFragment
import java.time.LocalDate

/** Nhật ký hối tiếc: tổng tiền hối tiếc trong tháng, lý do hay gặp và danh sách các khoản đã đánh dấu. */
class RegretJournalFragment : Fragment() {

    private var _binding: FragmentRegretJournalBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentRegretJournalBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.navBack.setOnClickListener { parentFragmentManager.popBackStack() }

        val ctx = requireContext()
        val user = AuthRepository.getInstance(ctx).currentUser() ?: return
        val today = LocalDate.now()
        val all = TransactionRepository.getInstance(ctx).getAll(user.id)
        val book = CategoryRepository.getInstance(ctx).load(user.id)

        val s = RegretCalculator.summarize(all, StatisticsCalculator.rangeOf(Period.MONTH, today))
        binding.tvJournalTotal.text = MoneyFormat.vnd(s.regretTotal)
        binding.tvJournalSub.text = when {
            s.regretCount == 0 && s.reviewedCount == 0 -> "Bạn chưa đánh giá khoản chi nào trong tháng này"
            s.regretCount == 0 -> "Chưa có khoản nào hối tiếc (đã đánh giá ${s.reviewedCount} khoản)"
            else -> "${s.regretCount} khoản hối tiếc · ${s.regretPercent}% tổng chi tháng"
        }
        if (s.topReasons.isNotEmpty()) {
            binding.tvJournalReasons.text = "Lý do hay gặp: " + s.topReasons.take(3).joinToString(", ") { "${it.first} (${it.second})" }
            binding.tvJournalReasons.visibility = View.VISIBLE
        }
        if (s.topCategories.isNotEmpty()) {
            binding.tvJournalCategories.text = "Tốn nhất ở: " + s.topCategories.take(3).joinToString(", ") {
                "${book.byIdOrOther(it.first, com.example.spendly.domain.transaction.TransactionType.EXPENSE).name} (${MoneyFormat.vnd(it.second)})"
            }
            binding.tvJournalCategories.visibility = View.VISIBLE
        }

        val regrets = all.filter { it.worth == Worth.REGRET }
        binding.tvJournalEmpty.visibility = if (regrets.isEmpty()) View.VISIBLE else View.GONE
        binding.layoutJournalItems.visibility = if (regrets.isEmpty()) View.GONE else View.VISIBLE
        regrets.forEach { tx ->
            val cat = book.byIdOrOther(tx.categoryId, tx.type)
            val row = ItemHomeRowBinding.inflate(layoutInflater, binding.layoutJournalItems, false)
            row.ivHomeRowIcon.setImageResource(TransactionUi.iconRes(cat.id))
            row.ivHomeRowIcon.imageTintList = ColorStateList.valueOf(Color.parseColor(cat.colorHex))
            row.ivHomeRowIcon.backgroundTintList = ColorStateList.valueOf(TransactionUi.softColor(cat.colorHex))
            row.tvHomeRowTitle.text = tx.title
            val reasons = if (tx.reasonList.isEmpty()) "" else " · ${tx.reasonList.joinToString(", ")}"
            row.tvHomeRowSub.text = DateLabels.relative(tx.date, today) + reasons
            row.tvHomeRowTrailing.text = MoneyFormat.signed(tx.amount, tx.type)
            row.tvHomeRowTrailing.setTextColor(TransactionUi.amountColor(row.root.context, tx.type))
            row.root.setOnClickListener {
                (activity as? MainActivity)?.navigateToFragment(ExpenseEntryFragment.newEdit(tx.id))
            }
            binding.layoutJournalItems.addView(row.root)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
