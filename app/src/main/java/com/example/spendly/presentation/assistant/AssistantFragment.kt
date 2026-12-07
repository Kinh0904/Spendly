package com.example.spendly.presentation.assistant

import com.example.spendly.utils.ThemeColors
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.example.spendly.MainActivity
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.transaction.BudgetStore
import com.example.spendly.data.transaction.CategoryRepository
import com.example.spendly.data.transaction.TransactionRepository
import com.example.spendly.databinding.FragmentAssistantBinding
import com.example.spendly.domain.nlp.AssistantContext
import com.example.spendly.domain.nlp.AssistantEngine
import com.example.spendly.domain.nlp.ParsedExpense
import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.DateLabels
import com.example.spendly.domain.transaction.MoneyFormat
import com.example.spendly.presentation.transaction.TransactionActions
import com.example.spendly.presentation.transaction.add.ExpenseEntryFragment
import com.example.spendly.utils.NavigationHelper
import java.time.LocalDate

/**
 * Trợ lý hỏi đáp về chi tiêu. Trả lời bằng quy tắc trên dữ liệu thật của người dùng (không dùng AI, không cần mạng);
 * câu nói có số tiền sẽ thành bản nháp khoản chi, chỉ được lưu khi người dùng bấm "Lưu".
 */
class AssistantFragment : Fragment() {

    private var _binding: FragmentAssistantBinding? = null
    private val binding get() = _binding!!

    private lateinit var userId: String
    private var book: CategoryBook = CategoryBook.DEFAULT
    private var draft: ParsedExpense? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAssistantBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val user = AuthRepository.getInstance(requireContext()).currentUser() ?: return
        userId = user.id
        book = CategoryRepository.getInstance(requireContext()).load(userId)

        binding.navBack.setOnClickListener { parentFragmentManager.popBackStack() }
        listOf(binding.askExpense, binding.askMost, binding.askBudget, binding.askTips).forEach { chip ->
            chip.setOnClickListener { ask(chip.text.toString()) }
        }
        binding.sendMessage.setOnClickListener { sendTyped() }
        binding.messageInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) { sendTyped(); true } else false
        }
        binding.saveDraft.setOnClickListener { saveDraft() }
        binding.editDraft.setOnClickListener { editDraft() }
        NavigationHelper.setupBottomToolbar(binding.root, NavigationHelper.Destination.HOME)
    }

    private fun sendTyped() {
        val msg = binding.messageInput.text.toString().trim()
        if (msg.isEmpty()) return
        binding.messageInput.text?.clear()
        ask(msg)
    }

    /** Đọc dữ liệu mới nhất mỗi lần hỏi để câu trả lời luôn khớp với giao dịch vừa ghi. */
    private fun ask(text: String) {
        val ctx = requireContext()
        val context = AssistantContext(
            transactions = TransactionRepository.getInstance(ctx).getAll(userId),
            monthlyBudget = BudgetStore.getInstance(ctx).getMonthly(userId),
            categoryLimits = BudgetStore.getInstance(ctx).getCategoryLimits(userId),
            book = book,
            today = LocalDate.now(),
        )
        val reply = AssistantEngine.reply(text, context)
        addBubble(text, mine = true)
        addBubble(reply.text, mine = false)
        draft = reply.draft
        showDraft()
    }

    private fun showDraft() {
        val d = draft
        if (d == null) { binding.draftCard.visibility = View.GONE; return }
        val cat = d.categoryId?.let { book.byId(it)?.name } ?: "chưa chọn danh mục"
        binding.draftText.text = "${MoneyFormat.vnd(d.amount)} · ${DateLabels.relative(d.date, LocalDate.now())} · $cat"
        binding.draftCard.visibility = View.VISIBLE
        binding.chatScroll.post { binding.chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun saveDraft() {
        val d = draft ?: return
        // Chưa đoán được danh mục thì để người dùng chọn trong form đầy đủ, không tự gán bừa.
        if (d.categoryId == null) { editDraft(); return }
        val saved = TransactionActions.quickSave(requireContext(), userId, book, d.amount, d.title, d.categoryId, d.type, d.date)
        if (saved == null) {
            Toast.makeText(requireContext(), "Không lưu được, vui lòng thử lại", Toast.LENGTH_LONG).show()
            return
        }
        draft = null
        showDraft()
        addBubble("Đã lưu ${MoneyFormat.vnd(saved.amount)} vào lịch sử của bạn.", mine = false)
    }

    private fun editDraft() {
        val d = draft ?: return
        (activity as? MainActivity)?.navigateToFragment(
            ExpenseEntryFragment.newAddPrefilled(d.amount, d.title, d.categoryId, d.type, d.date, NavigationHelper.Destination.HOME),
        )
    }

    private fun addBubble(text: String, mine: Boolean) {
        val tv = TextView(requireContext()).apply {
            this.text = text
            textSize = 14f
            val c = requireContext()
            setTextColor(if (mine) ThemeColors.onPrimary(c) else ThemeColors.text(c))
            setPadding(dp(14), dp(11), dp(14), dp(11))
            // Bong bóng bo tròn; góc phía người nói vuông lại như tin nhắn chat.
            val r = dp(18).toFloat(); val small = dp(4).toFloat()
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(if (mine) ThemeColors.primary(c) else ThemeColors.surface(c))
                cornerRadii = if (mine) floatArrayOf(r, r, r, r, small, small, r, r) else floatArrayOf(r, r, r, r, r, r, small, small)
            }
        }
        val lp = LinearLayout.LayoutParams(-2, -2).apply {
            topMargin = dp(7)
            if (mine) marginStart = dp(52) else marginEnd = dp(52)
            gravity = if (mine) Gravity.END else Gravity.START
        }
        binding.chatMessages.addView(tv, lp)
        binding.chatScroll.post { binding.chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onDestroyView() { super.onDestroyView(); _binding = null }
}
