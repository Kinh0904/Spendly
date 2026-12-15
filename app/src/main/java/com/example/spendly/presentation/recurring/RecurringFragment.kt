package com.example.spendly.presentation.recurring

import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.example.spendly.R
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.recurring.RecurringRunner
import com.example.spendly.data.recurring.RecurringStore
import com.example.spendly.data.transaction.CategoryRepository
import com.example.spendly.databinding.FragmentRecurringBinding
import com.example.spendly.domain.recurring.RecurringError
import com.example.spendly.domain.recurring.RecurringPlanner
import com.example.spendly.domain.recurring.RecurringRule
import com.example.spendly.domain.recurring.RecurringValidator
import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.MoneyFormat
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.presentation.common.MoneyInput
import com.example.spendly.utils.NavigationHelper
import com.example.spendly.utils.ThemeColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID
import com.example.spendly.utils.HasBottomToolbar

/** Quản lý các khoản thu/chi lặp lại hằng tháng (tiền nhà, internet, lương...). Mở từ Cài đặt. */
class RecurringFragment : Fragment(), HasBottomToolbar {

    private var _binding: FragmentRecurringBinding? = null
    private val binding get() = _binding!!

    private lateinit var userId: String
    private lateinit var book: CategoryBook
    private val store get() = RecurringStore.getInstance(requireContext())
    private val dateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentRecurringBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val user = AuthRepository.getInstance(requireContext()).currentUser()
        if (user == null) {
            parentFragmentManager.popBackStack()
            return
        }
        userId = user.id
        book = CategoryRepository.getInstance(requireContext()).load(userId)
        NavigationHelper.setupBottomToolbar(binding.viewToolbar, NavigationHelper.Destination.SETTINGS)
        binding.navBack.setOnClickListener { parentFragmentManager.popBackStack() }
        binding.btnAdd.setOnClickListener { showForm(null) }
        render()
    }

    private fun render() {
        val rules = store.load(userId)
        binding.tvEmpty.visibility = if (rules.isEmpty()) View.VISIBLE else View.GONE
        binding.listContainer.removeAllViews()
        val today = LocalDate.now()
        rules.forEach { rule -> binding.listContainer.addView(rowFor(rule, today)) }
    }

    private fun rowFor(rule: RecurringRule, today: LocalDate): View {
        val ctx = requireContext()
        val dp = resources.displayMetrics.density
        val cat = book.byIdOrOther(rule.categoryId, rule.type)
        val sign = if (rule.type == TransactionType.EXPENSE) "-" else "+"
        val next = if (rule.active) {
            "Lần tới: ${RecurringPlanner.nextDate(rule, today).format(dateFormat)}"
        } else {
            "Đang tạm dừng"
        }
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_spendly_notice_info)
            setPadding((14 * dp).toInt(), (12 * dp).toInt(), (14 * dp).toInt(), (12 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = (10 * dp).toInt() }
            isClickable = true
            isFocusable = true
            alpha = if (rule.active) 1f else 0.6f
            addView(label("${cat.emoji} ${rule.title}", 15f, true))
            addView(label("$sign${MoneyFormat.vnd(rule.amount)} · ngày ${rule.dayOfMonth} hằng tháng", 13f, false))
            addView(label(next, 12f, false, muted = true))
            setOnClickListener { showActions(rule) }
        }
    }

    private fun label(text: String, size: Float, bold: Boolean, muted: Boolean = false) = TextView(requireContext()).apply {
        this.text = text
        textSize = size
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setTextColor(requireContext().getColor(if (muted) R.color.spendly_muted else R.color.spendly_text))
    }

    private fun showActions(rule: RecurringRule) {
        val toggle = if (rule.active) "Tạm dừng" else "Tiếp tục"
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(rule.title)
            .setItems(arrayOf("Sửa", toggle, "Xóa")) { _, which ->
                when (which) {
                    0 -> showForm(rule)
                    1 -> {
                        store.update(userId) { list -> list.map { if (it.id == rule.id) it.copy(active = !it.active) else it } }
                        render()
                    }
                    else -> confirmDelete(rule)
                }
            }
            .show()
    }

    private fun confirmDelete(rule: RecurringRule) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Xóa khoản định kỳ?")
            .setMessage("Các giao dịch đã được tạo trước đó vẫn giữ nguyên trong Lịch sử.")
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Xóa") { _, _ ->
                store.update(userId) { list -> list.filter { it.id != rule.id } }
                render()
            }
            .show()
    }

    /** Hộp thoại thêm ([existing] = null) hoặc sửa một khoản định kỳ. */
    private fun showForm(existing: RecurringRule?) {
        val ctx = requireContext()
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()

        val typeSpinner = Spinner(ctx).apply {
            adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, listOf("Khoản chi", "Khoản thu"))
            setSelection(if (existing?.type == TransactionType.INCOME) 1 else 0)
        }
        val categorySpinner = Spinner(ctx)
        var categories = book.forType(TransactionType.EXPENSE)
        fun fillCategories(type: TransactionType, selectId: String?) {
            categories = book.forType(type)
            categorySpinner.adapter = ArrayAdapter(
                ctx, android.R.layout.simple_spinner_dropdown_item, categories.map { "${it.emoji} ${it.name}" },
            )
            val index = categories.indexOfFirst { it.id == selectId }
            if (index >= 0) categorySpinner.setSelection(index)
        }
        fillCategories(existing?.type ?: TransactionType.EXPENSE, existing?.categoryId)
        typeSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val type = if (position == 1) TransactionType.INCOME else TransactionType.EXPENSE
                if (type != (categories.firstOrNull()?.type)) fillCategories(type, null)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        val titleEdit = EditText(ctx).apply {
            hint = "Tên khoản (ví dụ: Tiền nhà)"
            filters = arrayOf(InputFilter.LengthFilter(RecurringValidator.MAX_TITLE))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            existing?.let { setText(it.title) }
        }
        val amountEdit = EditText(ctx).apply {
            hint = "Số tiền (đ)"
            MoneyInput.attach(this)
            existing?.let { setText(MoneyFormat.group(it.amount)) }
        }
        val dayEdit = EditText(ctx).apply {
            hint = "Ngày trong tháng (1-31)"
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(InputFilter.LengthFilter(2))
            setText((existing?.dayOfMonth ?: LocalDate.now().dayOfMonth).toString())
        }
        val error = TextView(ctx).apply {
            setTextColor(ThemeColors.danger(ctx))
            visibility = View.GONE
        }
        val form = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
            addView(typeSpinner)
            addView(categorySpinner)
            addView(titleEdit)
            addView(amountEdit)
            addView(dayEdit)
            addView(error)
        }

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle(if (existing == null) "Thêm khoản định kỳ" else "Sửa khoản định kỳ")
            .setView(form)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Lưu", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val type = if (typeSpinner.selectedItemPosition == 1) TransactionType.INCOME else TransactionType.EXPENSE
                val amount = MoneyFormat.parse(amountEdit.text.toString()) ?: 0L
                val title = titleEdit.text.toString().trim()
                val day = dayEdit.text.toString().toIntOrNull() ?: 0
                val problem = RecurringValidator.validate(amount, title, day)
                if (problem != null) {
                    error.text = messageFor(problem)
                    error.visibility = View.VISIBLE
                    return@setOnClickListener
                }
                val category = categories.getOrNull(categorySpinner.selectedItemPosition) ?: return@setOnClickListener
                save(existing, type, amount, title, category.id, day)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun save(existing: RecurringRule?, type: TransactionType, amount: Long, title: String, categoryId: String, day: Int) {
        val today = LocalDate.now()
        if (existing == null) {
            val rule = RecurringRule(UUID.randomUUID().toString(), type, amount, categoryId, title, day, today)
            store.update(userId) { it + rule }
        } else {
            store.update(userId) { list ->
                list.map { old ->
                    if (old.id != existing.id) return@map old
                    // Đã tạo khoản của tháng này rồi thì thay đổi (nhất là đổi ngày) chỉ áp dụng từ tháng sau, tránh tạo trùng.
                    val generatedThisMonth = old.lastGenerated?.let { it.year == today.year && it.month == today.month } == true
                    old.copy(
                        type = type, amount = amount, title = title, categoryId = categoryId, dayOfMonth = day,
                        lastGenerated = if (generatedThisMonth) today.withDayOfMonth(today.lengthOfMonth()) else old.lastGenerated,
                    )
                }
            }
        }
        val created = RecurringRunner.runFor(requireContext(), userId, today)
        if (created > 0) Toast.makeText(requireContext(), "Đã tạo $created giao dịch định kỳ", Toast.LENGTH_SHORT).show()
        render()
    }

    private fun messageFor(error: RecurringError) = when (error) {
        RecurringError.AMOUNT_INVALID -> "Số tiền phải lớn hơn 0"
        RecurringError.TITLE_EMPTY -> "Vui lòng nhập tên khoản"
        RecurringError.TITLE_TOO_LONG -> "Tên khoản tối đa ${RecurringValidator.MAX_TITLE} ký tự"
        RecurringError.DAY_INVALID -> "Ngày trong tháng phải từ 1 đến 31"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
