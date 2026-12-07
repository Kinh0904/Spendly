package com.example.spendly.presentation.review

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import com.example.spendly.MainActivity
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.transaction.CategoryRepository
import com.example.spendly.data.transaction.TransactionRepository
import com.example.spendly.databinding.FragmentExpenseReviewBinding
import com.example.spendly.domain.transaction.DateLabels
import com.example.spendly.domain.transaction.MoneyFormat
import com.example.spendly.domain.transaction.Transaction
import com.example.spendly.domain.transaction.Worth
import com.google.android.material.chip.Chip
import java.time.LocalDate

/** Đánh giá một khoản chi đã ghi: đáng / tạm được / hối tiếc, kèm lý do (tùy chọn). */
class ExpenseReviewFragment : Fragment() {

    private var _binding: FragmentExpenseReviewBinding? = null
    private val binding get() = _binding!!

    private var worth: Worth = Worth.NONE
    private var tx: Transaction? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentExpenseReviewBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val ctx = requireContext()
        val user = AuthRepository.getInstance(ctx).currentUser()
        val id = arguments?.getLong(ARG_ID, 0L) ?: 0L
        val loaded = if (user == null) null else TransactionRepository.getInstance(ctx).get(user.id, id)
        if (user == null || loaded == null) {
            Toast.makeText(ctx, "Không tìm thấy khoản chi này", Toast.LENGTH_SHORT).show()
            parentFragmentManager.popBackStack()
            return
        }
        tx = loaded
        worth = savedInstanceState?.getString(STATE_WORTH)?.let { Worth.fromDb(it) } ?: loaded.worth

        val cat = CategoryRepository.getInstance(ctx).load(user.id).byIdOrOther(loaded.categoryId, loaded.type)
        binding.reviewSummary.text = "${cat.emoji} ${loaded.title}\n" +
            "${DateLabels.relative(loaded.date, LocalDate.now())} · −${MoneyFormat.vnd(loaded.amount)}"

        val ratings = mapOf(
            Worth.GOOD to binding.ratingGood,
            Worth.OKAY to binding.ratingOkay,
            Worth.REGRET to binding.ratingRegret,
        )
        ratings.forEach { (w, button) ->
            button.setOnClickListener { worth = w; button.isChecked = true }
        }
        ratings[worth]?.isChecked = true

        val chips = reasonChips()
        val previous = loaded.reasonList.toSet()
        chips.forEach { it.isChecked = it.text.toString() in previous }

        binding.navBack.setOnClickListener { parentFragmentManager.popBackStack() }
        binding.skipReview.setOnClickListener { parentFragmentManager.popBackStack() }
        binding.closeReview.setOnClickListener { parentFragmentManager.popBackStack() }
        binding.saveReview.setOnClickListener { save(user.id, chips) }
        binding.viewJournal.setOnClickListener {
            (activity as? MainActivity)?.navigateToFragment(RegretJournalFragment())
        }
    }

    private fun reasonChips(): List<Chip> = listOf(
        binding.reasonImpulse, binding.reasonUnneeded, binding.reasonExpensive,
        binding.reasonTired, binding.reasonFriends, binding.reasonOther,
    )

    private fun save(userId: String, chips: List<Chip>) {
        val current = tx ?: return
        if (worth == Worth.NONE) {
            Toast.makeText(requireContext(), "Hãy chọn cảm nhận của bạn", Toast.LENGTH_SHORT).show()
            return
        }
        val reasons = chips.filter { it.isChecked }.map { it.text.toString() }
        val ok = TransactionRepository.getInstance(requireContext()).setReview(userId, current.id, worth, reasons)
        if (!ok) {
            Toast.makeText(requireContext(), "Không lưu được, vui lòng thử lại", Toast.LENGTH_LONG).show()
            return
        }
        binding.reviewForm.visibility = View.GONE
        binding.reviewSuccess.visibility = View.VISIBLE
        // Chỉ khoản "hối tiếc" mới có chỗ trong nhật ký hối tiếc.
        binding.viewJournal.visibility = if (worth == Worth.REGRET) View.VISIBLE else View.GONE
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_WORTH, worth.dbValue)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_ID = "transaction_id"
        private const val STATE_WORTH = "state_worth"

        fun newInstance(transactionId: Long) =
            ExpenseReviewFragment().apply { arguments = bundleOf(ARG_ID to transactionId) }
    }
}
