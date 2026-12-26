package com.example.spendly.presentation.transaction.add

import com.example.spendly.utils.ThemeColors
import android.app.DatePickerDialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import com.example.spendly.MainActivity
import com.example.spendly.R
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.transaction.CategoryRepository
import com.example.spendly.data.transaction.TransactionRepository
import com.example.spendly.databinding.FragmentExpenseEntryBinding
import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.DateLabels
import com.example.spendly.domain.transaction.MoneyFormat
import com.example.spendly.domain.transaction.Transaction
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.domain.transaction.TransactionValidator
import com.example.spendly.domain.transaction.TxFormError
import com.example.spendly.domain.transaction.Worth
import com.example.spendly.presentation.review.ExpenseReviewFragment
import com.example.spendly.presentation.auth.login.LoginFragment
import com.example.spendly.presentation.transaction.TransactionActions
import com.example.spendly.presentation.transaction.TransactionUi
import com.example.spendly.utils.NavigationHelper
import java.time.LocalDate
import com.example.spendly.databinding.ItemCategoryChipBinding

/**
 * Màn hình ghi giao dịch (khoản chi / khoản thu). Dùng chung cho thêm mới và sửa:
 * sửa khi có đối số [ARG_ID].
 */
class ExpenseEntryFragment : Fragment() {

    private var _binding: FragmentExpenseEntryBinding? = null
    private val binding get() = _binding!!

    private val today: LocalDate = LocalDate.now()
    private var type = TransactionType.EXPENSE
    private var book: CategoryBook = CategoryBook.DEFAULT
    private var categoryId: String = CategoryBook.DEFAULT.forType(TransactionType.EXPENSE).first().id
    // Giữ nguyên đánh giá cũ khi sửa giao dịch (form này không chỉnh phần đánh giá).
    private var keepWorth: Worth = Worth.NONE
    private var keepWorthReasons: String = ""
    private var date: LocalDate = today

    private var editingId: Long = 0L
    private val isEditing get() = editingId > 0L
    private val returnTo: NavigationHelper.Destination
        get() = runCatching {
            NavigationHelper.Destination.valueOf(arguments?.getString(ARG_RETURN_TO).orEmpty())
        }.getOrDefault(NavigationHelper.Destination.HOME)

    private lateinit var userId: String
    private val repo get() = TransactionRepository.getInstance(requireContext())

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentExpenseEntryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val user = AuthRepository.getInstance(requireContext()).currentUser()
        if (user == null) {
            // Phiên đăng nhập đã mất: quay về đăng nhập, không ghi giao dịch cho "không ai".
            (activity as? MainActivity)?.navigateToFragment(LoginFragment())
            return
        }
        userId = user.id
        book = CategoryRepository.getInstance(requireContext()).load(userId)
        editingId = arguments?.getLong(ARG_ID, 0L) ?: 0L

        if (savedInstanceState != null) {
            type = TransactionType.fromDb(savedInstanceState.getString(STATE_TYPE).orEmpty())
            categoryId = savedInstanceState.getString(STATE_CATEGORY) ?: categoryId
            date = LocalDate.ofEpochDay(savedInstanceState.getLong(STATE_DATE, today.toEpochDay()))
        } else if (isEditing) {
            if (!loadTransactionForEdit()) return
        } else {
            applyPrefill()
        }

        binding.navBack.setOnClickListener { goBack() }
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = goBack()
            },
        )

        binding.tvEntryTitle.setText(if (isEditing) R.string.entry_title_edit else R.string.entry_title_add)
        binding.btnDelete.visibility = if (isEditing) View.VISIBLE else View.GONE
        binding.btnReview.setOnClickListener {
            (activity as? MainActivity)?.navigateToFragment(ExpenseReviewFragment.newInstance(editingId))
        }

        binding.etAmount.addTextChangedListener(MoneyTextWatcher(binding.etAmount) {
            binding.tvAmountError.visibility = View.GONE
        })
        binding.etTitle.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                binding.etTitle.error = null
            }
        })
        binding.btnTypeExpense.setOnClickListener { selectType(TransactionType.EXPENSE) }
        binding.btnTypeIncome.setOnClickListener { selectType(TransactionType.INCOME) }
        binding.tvDate.setOnClickListener { pickDate() }
        binding.btnSave.setOnClickListener { save() }
        binding.btnDelete.setOnClickListener { confirmDelete() }

        renderType()
        renderCategories()
        renderDate()
    }

    /** Điền sẵn form từ kết quả nhận giọng nói / trợ lý (người dùng vẫn xem và sửa trước khi lưu). */
    private fun applyPrefill() {
        val a = arguments ?: return
        val amount = a.getLong(ARG_PRE_AMOUNT, 0L)
        if (amount <= 0L) {
            // Chỉ chọn sẵn danh mục (từ lối tắt ở Trang chủ), chưa có số tiền.
            a.getString(ARG_PRE_CATEGORY)?.let { id -> if (book.byId(id)?.type == type) categoryId = id }
            return
        }
        type = TransactionType.fromDb(a.getString(ARG_PRE_TYPE).orEmpty())
        a.getString(ARG_PRE_CATEGORY)?.let { id -> if (book.byId(id)?.type == type) categoryId = id }
        if (book.forType(type).none { it.id == categoryId }) categoryId = book.forType(type).first().id
        a.getString(ARG_PRE_TITLE)?.let { binding.etTitle.setText(it) }
        binding.etAmount.setText(MoneyFormat.group(amount))
        val day = a.getLong(ARG_PRE_DATE, today.toEpochDay())
        date = LocalDate.ofEpochDay(day).takeIf { !it.isAfter(today.plusDays(TransactionValidator.MAX_FUTURE_DAYS)) } ?: today
    }

    /** @return false nếu không tìm thấy giao dịch (đã chuyển màn hình đi). */
    private fun loadTransactionForEdit(): Boolean {
        val tx = repo.get(userId, editingId)
        if (tx == null) {
            Toast.makeText(requireContext(), R.string.entry_not_found, Toast.LENGTH_SHORT).show()
            goBack()
            return false
        }
        type = tx.type
        categoryId = tx.categoryId
        date = tx.date
        binding.etAmount.setText(tx.amount.toString())
        binding.etTitle.setText(tx.title)
        binding.etNote.setText(tx.note)
        keepWorth = tx.worth
        keepWorthReasons = tx.worthReasons
        binding.btnReview.visibility = if (tx.type == TransactionType.EXPENSE) View.VISIBLE else View.GONE
        return true
    }

    private fun selectType(newType: TransactionType) {
        if (newType == type) return
        type = newType
        // Danh mục của loại cũ không dùng được cho loại mới.
        categoryId = book.forType(type).first().id
        renderType()
        renderCategories()
    }

    private fun renderType() {
        val expense = type == TransactionType.EXPENSE
        styleToggle(binding.btnTypeExpense, expense)
        styleToggle(binding.btnTypeIncome, !expense)
    }

    private fun styleToggle(tv: TextView, active: Boolean) {
        if (active) {
            tv.setBackgroundResource(R.drawable.bg_statistics_pill_active)
            tv.setTextColor(ThemeColors.text(requireContext()))
            tv.setTypeface(null, Typeface.BOLD)
        } else {
            tv.background = null
            tv.setTextColor(ThemeColors.muted(requireContext()))
            tv.setTypeface(null, Typeface.NORMAL)
        }
    }

    private fun renderCategories() {
        val group = binding.chipGroupCategory
        group.removeAllViews()
        val inflater = LayoutInflater.from(requireContext())
        book.forType(type).forEach { cat ->
            val chip = ItemCategoryChipBinding.inflate(inflater, group, false).root
            chip.id = View.generateViewId()
            chip.text = cat.name
            chip.chipIcon = ContextCompat.getDrawable(requireContext(), TransactionUi.iconRes(cat.id))
            chip.chipIconTint = ColorStateList.valueOf(Color.parseColor(cat.colorHex))
            chip.setOnCheckedChangeListener { _, checked -> if (checked) categoryId = cat.id }
            group.addView(chip)
            if (cat.id == categoryId) chip.isChecked = true
        }
        // categoryId không thuộc loại hiện tại (dữ liệu cũ/hỏng): chọn mục đầu cho khỏi lưu sai.
        if (book.forType(type).none { it.id == categoryId }) {
            (group.getChildAt(0) as? com.google.android.material.chip.Chip)?.isChecked = true
        }
    }

    private fun pickDate() {
        val dialog = DatePickerDialog(
            requireContext(),
            { _, y, m, d ->
                date = LocalDate.of(y, m + 1, d)
                renderDate()
            },
            date.year, date.monthValue - 1, date.dayOfMonth,
        )
        val zone = java.time.ZoneId.systemDefault()
        dialog.datePicker.maxDate = today.plusDays(TransactionValidator.MAX_FUTURE_DAYS)
            .atStartOfDay(zone).toInstant().toEpochMilli()
        dialog.show()
    }

    private fun renderDate() {
        binding.tvDate.text = getString(R.string.entry_date_format, DateLabels.relative(date, today), DateLabels.full(date))
    }

    private fun save() {
        val result = TransactionValidator.validate(
            amountInput = binding.etAmount.text.toString(),
            title = binding.etTitle.text.toString(),
            note = binding.etNote.text.toString(),
            date = date,
            today = today,
            categoryId = categoryId,
            type = type,
            book = book,
        )
        if (!result.isValid) {
            showErrors(result.errors)
            return
        }
        val category = book.byId(categoryId)?.takeIf { it.type == type } ?: run {
            Toast.makeText(requireContext(), "Danh mục không hợp lệ với loại thu/chi đã chọn", Toast.LENGTH_LONG).show()
            return
        }
        val tx = Transaction(
            id = editingId,
            userId = userId,
            type = type,
            amount = result.amount!!,
            categoryId = category.id,
            title = result.title,
            note = result.note,
            date = date,
            worth = if (type == TransactionType.EXPENSE) keepWorth else Worth.NONE,
            worthReasons = if (type == TransactionType.EXPENSE) keepWorthReasons else "",
        )
        val ok = if (isEditing) repo.update(tx) else repo.add(tx) > 0L
        if (!ok) {
            Toast.makeText(requireContext(), R.string.entry_save_failed, Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(requireContext(), R.string.entry_saved, Toast.LENGTH_SHORT).show()
        warnIfOverLimit(tx)
        goBack()
    }

    private fun warnIfOverLimit(tx: Transaction) = TransactionActions.warnIfOverLimit(requireContext(), userId, tx, book)

    private fun showErrors(errors: Set<TxFormError>) {
        val amountMsg = when {
            TxFormError.AMOUNT_EMPTY in errors -> R.string.entry_err_amount_empty
            TxFormError.AMOUNT_INVALID in errors -> R.string.entry_err_amount_invalid
            else -> null
        }
        if (amountMsg != null) {
            binding.tvAmountError.setText(amountMsg)
            binding.tvAmountError.visibility = View.VISIBLE
            binding.etAmount.requestFocus()
        }

        val titleErr = when {
            TxFormError.TITLE_EMPTY in errors -> "Vui lòng nhập nội dung giao dịch"
            TxFormError.TITLE_TOO_LONG in errors -> getString(R.string.entry_err_title)
            else -> null
        }
        if (titleErr != null) {
            binding.etTitle.error = titleErr
            if (amountMsg == null) binding.etTitle.requestFocus()
        }

        val other = when {
            TxFormError.CATEGORY_INVALID in errors -> "Danh mục không hợp lệ với loại thu/chi đã chọn"
            TxFormError.DATE_TOO_FAR in errors -> getString(R.string.entry_err_date)
            TxFormError.NOTE_TOO_LONG in errors -> getString(R.string.entry_err_note)
            else -> null
        }
        if (other != null) Toast.makeText(requireContext(), other, Toast.LENGTH_LONG).show()
    }

    private fun confirmDelete() {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.entry_delete_title)
            .setMessage(R.string.entry_delete_message)
            .setNegativeButton(R.string.entry_cancel, null)
            .setPositiveButton(R.string.entry_delete_confirm) { _, _ ->
                if (repo.delete(userId, editingId)) {
                    Toast.makeText(requireContext(), R.string.entry_deleted, Toast.LENGTH_SHORT).show()
                    goBack()
                } else {
                    Toast.makeText(requireContext(), R.string.entry_save_failed, Toast.LENGTH_LONG).show()
                }
            }
            .show()
    }

    private fun goBack() {
        val host = activity as? MainActivity ?: return
        // Sửa giao dịch thì quay lại Lịch sử, thêm mới thì về màn hình đã mở form.
        NavigationHelper.navigateTo(host, if (isEditing) NavigationHelper.Destination.HISTORY else returnTo)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_TYPE, type.dbValue)
        outState.putString(STATE_CATEGORY, categoryId)
        outState.putLong(STATE_DATE, date.toEpochDay())
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    /** Hiển thị số tiền có dấu chấm ngăn cách khi đang gõ: 45000 -> 45.000. */
    private class MoneyTextWatcher(private val edit: EditText, private val onChanged: () -> Unit) : TextWatcher {
        private var busy = false
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        override fun afterTextChanged(s: Editable?) {
            if (busy) return
            busy = true
            val digits = s.toString().filter { it in '0'..'9' }.take(12).trimStart('0')
            val formatted = if (digits.isEmpty()) "" else MoneyFormat.group(digits.toLong())
            if (formatted != s.toString()) {
                edit.setText(formatted)
                edit.setSelection(formatted.length)
            }
            busy = false
            onChanged()
        }
    }

    companion object {
        private const val ARG_ID = "transaction_id"
        private const val ARG_RETURN_TO = "return_to"
        private const val ARG_PRE_AMOUNT = "pre_amount"
        private const val ARG_PRE_TITLE = "pre_title"
        private const val ARG_PRE_CATEGORY = "pre_category"
        private const val ARG_PRE_TYPE = "pre_type"
        private const val ARG_PRE_DATE = "pre_date"
        private const val STATE_TYPE = "state_type"
        private const val STATE_CATEGORY = "state_category"
        private const val STATE_DATE = "state_date"

        /** Form thêm mới; [returnTo] là màn hình quay về sau khi lưu/hủy. */
        fun newAdd(returnTo: NavigationHelper.Destination = NavigationHelper.Destination.HOME) =
            ExpenseEntryFragment().apply { arguments = bundleOf(ARG_RETURN_TO to returnTo.name) }

        /** Form thêm chi tiêu mới với danh mục chọn sẵn (lối tắt danh mục ở Trang chủ). */
        fun newAddInCategory(categoryId: String, returnTo: NavigationHelper.Destination = NavigationHelper.Destination.HOME) =
            ExpenseEntryFragment().apply { arguments = bundleOf(ARG_RETURN_TO to returnTo.name, ARG_PRE_CATEGORY to categoryId) }

        /** Form thêm mới đã điền sẵn (từ giọng nói / trợ lý); người dùng xem lại rồi mới lưu. */
        fun newAddPrefilled(
            amount: Long,
            title: String?,
            categoryId: String?,
            type: TransactionType,
            date: LocalDate,
            returnTo: NavigationHelper.Destination = NavigationHelper.Destination.HOME,
        ) = ExpenseEntryFragment().apply {
            arguments = bundleOf(
                ARG_RETURN_TO to returnTo.name, ARG_PRE_AMOUNT to amount, ARG_PRE_TITLE to title,
                ARG_PRE_CATEGORY to categoryId, ARG_PRE_TYPE to type.dbValue, ARG_PRE_DATE to date.toEpochDay(),
            )
        }

        fun newEdit(transactionId: Long) =
            ExpenseEntryFragment().apply { arguments = bundleOf(ARG_ID to transactionId) }
    }
}