package com.example.spendly.presentation.assistant

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.fragment.app.Fragment
import com.example.spendly.MainActivity
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.remote.AiChatHistoryStore
import com.example.spendly.data.remote.ReportAiClient
import com.example.spendly.data.transaction.BudgetStore
import com.example.spendly.data.transaction.CategoryRepository
import com.example.spendly.data.transaction.TransactionRepository
import com.example.spendly.databinding.FragmentAssistantBinding
import com.example.spendly.domain.ai.SpendlyAIPayloadBuilder
import com.example.spendly.domain.nlp.AssistantContext
import com.example.spendly.domain.nlp.AssistantEngine
import com.example.spendly.domain.nlp.ParsedExpense
import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.DateLabels
import com.example.spendly.domain.transaction.MoneyFormat
import com.example.spendly.presentation.transaction.TransactionActions
import com.example.spendly.presentation.transaction.add.ExpenseEntryFragment
import com.example.spendly.utils.NavigationHelper
import com.example.spendly.utils.ThemeColors
import java.time.LocalDate
import androidx.core.view.WindowInsetsCompat


class AssistantFragment : Fragment() {

    private var _binding: FragmentAssistantBinding? = null
    private val binding get() = _binding!!

    private lateinit var userId: String
    private var userDisplayName: String = "Người dùng"
    private var book: CategoryBook = CategoryBook.DEFAULT
    private var draft: ParsedExpense? = null

    private lateinit var reportAiClient: ReportAiClient
    private val aiHistory = mutableListOf<ReportAiClient.ChatHistoryItem>()
    private var isWaitingAi = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAssistantBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val ctx = requireContext()
        val user = AuthRepository.getInstance(ctx).currentUser() ?: return
        userId = user.id
        userDisplayName = user.displayName.ifBlank { user.fullName }
        book = CategoryRepository.getInstance(ctx).load(userId)
        reportAiClient = ReportAiClient(ctx)

        // Khôi phục lịch sử chat đã lưu theo từng tài khoản
        val savedHistory = AiChatHistoryStore.load(ctx, userId)
        savedHistory.forEach { item ->
            addBubble(item.content, mine = item.role == "user")
        }
        aiHistory.clear()
        aiHistory.addAll(savedHistory.takeLast(6))

        binding.chatScroll.addOnLayoutChangeListener { _, _, _, _, bottom, _, _, _, oldBottom ->
            if (bottom < oldBottom) {
                binding.chatScroll.post { binding.chatScroll.fullScroll(View.FOCUS_DOWN) }
            }
        }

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
        if (isWaitingAi) return
        val msg = binding.messageInput.text.toString().trim()
        if (msg.isEmpty()) return
        binding.messageInput.text?.clear()
        ask(msg)
    }

    private fun ask(text: String) {
        if (isWaitingAi) return
        val ctx = requireContext()
        val transactions = TransactionRepository.getInstance(ctx).getAll(userId)
        val monthlyBudget = BudgetStore.getInstance(ctx).getMonthly(userId)
        val categoryLimits = BudgetStore.getInstance(ctx).getCategoryLimits(userId)

        val context = AssistantContext(
            transactions = transactions,
            monthlyBudget = monthlyBudget,
            categoryLimits = categoryLimits,
            book = book,
            today = LocalDate.now(),
        )
        val offlineReply = AssistantEngine.reply(text, context)
        addBubble(text, mine = true)
        AiChatHistoryStore.append(ctx, userId, "user", text)

        // Nếu là câu nhập khoản chi (có số tiền -> tạo bản nháp), xử lý ngay tại chỗ không cần gọi AI.
        if (offlineReply.draft != null) {
            addBubble(offlineReply.text, mine = false)
            AiChatHistoryStore.append(ctx, userId, "assistant", offlineReply.text)
            draft = offlineReply.draft
            showDraft()
            return
        }

        draft = null
        showDraft()

        // Đóng gói dữ liệu thói quen chi tiêu theo đúng userId
        val txRecords = transactions.map { tx ->
            SpendlyAIPayloadBuilder.TxRecord(
                id = tx.id,
                isIncome = tx.type.name == "INCOME",
                amount = tx.amount,
                categoryName = book.byId(tx.categoryId)?.name ?: "Khác",
                title = tx.title,
                dateIso = tx.date.toString(),
                worthLabel = tx.worth?.name.orEmpty(),
            )
        }
        val limitRecords = categoryLimits.mapNotNull { (catId, limit) ->
            book.byId(catId)?.name?.let { SpendlyAIPayloadBuilder.CategoryLimitRecord(it, limit) }
        }
        val payload = SpendlyAIPayloadBuilder.buildPayload(
            userDisplayName = userDisplayName,
            monthlyBudget = monthlyBudget ?: 0L,
            transactions = txRecords,
            categoryLimits = limitRecords,
            today = LocalDate.now(),
        )

        isWaitingAi = true
        binding.sendMessage.isEnabled = false
        val loadingBubble = addBubble("Đang phân tích dữ liệu chi tiêu...", mine = false)
        val appCtx = ctx.applicationContext

        reportAiClient.askReport(
            userId = userId,
            question = text,
            reportData = payload,
            history = aiHistory,
            callback = object : ReportAiClient.Callback {
                override fun onSuccess(answer: String) {
                    AiChatHistoryStore.append(appCtx, userId, "assistant", answer)
                    if (_binding == null) return
                    isWaitingAi = false
                    binding.sendMessage.isEnabled = true
                    loadingBubble.text = answer
                    aiHistory.add(ReportAiClient.ChatHistoryItem("user", text))
                    aiHistory.add(ReportAiClient.ChatHistoryItem("assistant", answer))
                    if (aiHistory.size > 6) {
                        val trimmed = aiHistory.takeLast(6)
                        aiHistory.clear()
                        aiHistory.addAll(trimmed)
                    }
                    binding.chatScroll.post { binding.chatScroll.fullScroll(View.FOCUS_DOWN) }
                }

                override fun onError(message: String) {
                    AiChatHistoryStore.append(appCtx, userId, "assistant", offlineReply.text)
                    if (_binding == null) return
                    isWaitingAi = false
                    binding.sendMessage.isEnabled = true
                    // Mất mạng hoặc server tắt -> tự lùi về trợ lý quy tắc offline
                    loadingBubble.text = "${offlineReply.text}\n\n(Đang dùng chế độ offline: $message)"
                    binding.chatScroll.post { binding.chatScroll.fullScroll(View.FOCUS_DOWN) }
                }
            },
        )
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
        if (d.categoryId == null) { editDraft(); return }
        val saved = TransactionActions.quickSave(requireContext(), userId, book, d.amount, d.title, d.categoryId, d.type, d.date)
        if (saved == null) {
            Toast.makeText(requireContext(), "Không lưu được, vui lòng thử lại", Toast.LENGTH_LONG).show()
            return
        }
        draft = null
        showDraft()
        val msg = "Đã lưu ${MoneyFormat.vnd(saved.amount)} vào lịch sử của bạn."
        addBubble(msg, mine = false)
        AiChatHistoryStore.append(requireContext(), userId, "assistant", msg)
    }

    private fun editDraft() {
        val d = draft ?: return
        (activity as? MainActivity)?.navigateToFragment(
            ExpenseEntryFragment.newAddPrefilled(d.amount, d.title, d.categoryId, d.type, d.date, NavigationHelper.Destination.HOME),
        )
    }

    private fun addBubble(text: String, mine: Boolean): TextView {
        val tv = TextView(requireContext()).apply {
            this.text = text
            textSize = 14f
            val c = requireContext()
            setTextColor(if (mine) ThemeColors.onPrimary(c) else ThemeColors.text(c))
            setPadding(dp(14), dp(11), dp(14), dp(11))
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
        return tv
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onDestroyView() {
        super.onDestroyView()
        if (::reportAiClient.isInitialized) {
            reportAiClient.shutdown()
        }
        _binding = null
    }
}