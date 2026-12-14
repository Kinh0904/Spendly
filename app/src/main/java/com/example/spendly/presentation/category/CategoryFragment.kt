package com.example.spendly.presentation.category

import com.example.spendly.utils.ThemeColors
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputFilter
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.example.spendly.MainActivity
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.transaction.BudgetStore
import com.example.spendly.data.transaction.CategoryRepository
import com.example.spendly.data.transaction.TransactionRepository
import com.example.spendly.databinding.FragmentCategoryBinding
import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.CategoryError
import com.example.spendly.domain.transaction.CategoryException
import com.example.spendly.domain.transaction.MoneyFormat
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.domain.transaction.TxCategory
import com.example.spendly.presentation.common.MoneyInput
import com.example.spendly.presentation.transaction.add.BudgetFragment
import com.example.spendly.utils.NavigationHelper
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.example.spendly.utils.HasBottomToolbar

/** Quản lý danh mục thu/chi của tài khoản đang đăng nhập: thêm, sửa, xóa (chuyển giao dịch sang danh mục khác), hạn mức tháng. */
class CategoryFragment : Fragment(), HasBottomToolbar {

    private var _binding: FragmentCategoryBinding? = null
    private val binding get() = _binding!!

    private var selectedType = TransactionType.EXPENSE
    private lateinit var userId: String
    private lateinit var book: CategoryBook
    private val categoryRepo get() = CategoryRepository.getInstance(requireContext())
    private val txRepo get() = TransactionRepository.getInstance(requireContext())
    private val budgetStore get() = BudgetStore.getInstance(requireContext())

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentCategoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val user = AuthRepository.getInstance(requireContext()).currentUser() ?: return
        userId = user.id
        book = categoryRepo.load(userId)
        savedInstanceState?.getString(STATE_TYPE)?.let { selectedType = TransactionType.fromDb(it) }

        binding.navBack.setOnClickListener { parentFragmentManager.popBackStack() }
        binding.tabExpense.setOnClickListener { selectedType = TransactionType.EXPENSE; render() }
        binding.tabIncome.setOnClickListener { selectedType = TransactionType.INCOME; render() }
        binding.addCategory.setOnClickListener { editCategory(null) }
        binding.budgetManagement.setOnClickListener { (activity as? MainActivity)?.navigateToFragment(BudgetFragment()) }
        NavigationHelper.setupBottomToolbar(binding.viewToolbar, NavigationHelper.Destination.SETTINGS)
        render()
    }

    private fun render() {
        val list = book.forType(selectedType)
        val expense = selectedType == TransactionType.EXPENSE
        styleTab(binding.tabExpense, expense, ThemeColors.danger(requireContext()))
        styleTab(binding.tabIncome, !expense, ThemeColors.success(requireContext()))
        binding.categoryCount.text = "${list.size} danh mục"

        val counts = txRepo.getAll(userId).groupingBy { it.categoryId }.eachCount()
        val limits = budgetStore.getCategoryLimits(userId)

        binding.categoryRows.removeAllViews()
        list.forEachIndexed { i, cat ->
            binding.categoryRows.addView(buildRow(cat, counts[cat.id] ?: 0, limits[cat.id]))
            if (i != list.lastIndex) binding.categoryRows.addView(View(requireContext()).apply {
                setBackgroundColor(ThemeColors.border(requireContext())); layoutParams = LinearLayout.LayoutParams(-1, dp(1))
            })
        }
    }

    private fun styleTab(tv: TextView, active: Boolean, activeColor: Int) {
        tv.setTextColor(if (active) activeColor else ThemeColors.muted(requireContext()))
        tv.setTypeface(null, if (active) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
        tv.setBackgroundColor(if (active) ThemeColors.surface(requireContext()) else Color.TRANSPARENT)
    }

    private fun buildRow(cat: TxCategory, count: Int, limit: Long?): View {
        val ctx = requireContext()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            isClickable = true
            setOnClickListener { editCategory(cat) }
        }
        val color = Color.parseColor(cat.colorHex)
        val icon = TextView(ctx).apply {
            text = cat.emoji.ifBlank { cat.name.take(1).uppercase() }
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(color)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(color, 40))
            }
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(14) }
        }
        val label = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        label.addView(TextView(ctx).apply { text = cat.name; textSize = 14f; setTextColor(ThemeColors.text(ctx)) })
        val sub = "$count giao dịch" + if (limit != null) " · Hạn mức ${MoneyFormat.vnd(limit)}/tháng" else ""
        label.addView(TextView(ctx).apply { text = sub; textSize = 11f; setTextColor(ThemeColors.muted(ctx)) })
        row.addView(icon); row.addView(label)
        row.addView(TextView(ctx).apply { text = "›"; textSize = 22f; setTextColor(ThemeColors.muted(ctx)) })
        return row
    }

    /** Hộp thoại thêm ([existing] == null) hoặc sửa một danh mục. */
    private fun editCategory(existing: TxCategory?) {
        val ctx = requireContext()
        val form = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val name = EditText(ctx).apply {
            hint = "Tên danh mục"; setText(existing?.name.orEmpty()); setSingleLine()
            filters = arrayOf(InputFilter.LengthFilter(CategoryBook.MAX_NAME))
        }
        val icon = EditText(ctx).apply { hint = "Biểu tượng (ví dụ 🐶)"; setText(existing?.emoji.orEmpty()); setSingleLine() }
        var color = existing?.colorHex ?: CategoryBook.PALETTE.first()
        val swatches = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(6), 0, dp(6)) }
        fun drawSwatches() {
            swatches.removeAllViews()
            CategoryBook.PALETTE.forEach { hex ->
                swatches.addView(View(ctx).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.parseColor(hex))
                        if (hex == color) setStroke(dp(3), ThemeColors.text(ctx))
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(8) }
                    setOnClickListener { color = hex; drawSwatches() }
                })
            }
        }
        drawSwatches()
        val isExpense = (existing?.type ?: selectedType) == TransactionType.EXPENSE
        val limitInput = EditText(ctx).apply { hint = "Hạn mức tháng (không bắt buộc)"; MoneyInput.attach(this) }
        existing?.let { c -> budgetStore.getCategoryLimits(userId)[c.id]?.let { limitInput.setText(MoneyFormat.group(it)) } }

        form.addView(label("Tên danh mục")); form.addView(name)
        form.addView(label("Biểu tượng")); form.addView(icon)
        form.addView(label("Màu")); form.addView(swatches)
        if (isExpense) { form.addView(label("Hạn mức chi tháng (đ)")); form.addView(limitInput) }

        // "Khác" là danh mục dự phòng cho giao dịch mất danh mục nên không cho xóa.
        val deletable = existing != null && existing.id != "other" && existing.id != "other_income"
        val builder = MaterialAlertDialogBuilder(ctx)
            .setTitle(if (existing == null) "Thêm danh mục" else "Sửa danh mục")
            .setView(form)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Lưu", null)
        if (deletable) builder.setNeutralButton("Xóa", null)
        val dialog = builder.create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val result = if (existing == null) {
                    book.withAdded(CategoryBook.newId(System.currentTimeMillis()), name.text.toString(), selectedType, color, icon.text.toString())
                } else {
                    book.withUpdated(existing.id, name.text.toString(), color, icon.text.toString())
                }
                result.onSuccess { newBook ->
                    val id = existing?.id ?: newBook.forType(selectedType).first { it.name == name.text.toString().trim() }.id
                    book = newBook
                    categoryRepo.save(userId, book)
                    if (isExpense) {
                        val limitText = limitInput.text.toString()
                        budgetStore.setCategoryLimit(userId, id, if (limitText.isBlank()) null else MoneyFormat.parse(limitText))
                    }
                    dialog.dismiss()
                    render()
                }.onFailure { e ->
                    name.error = errorText((e as? CategoryException)?.error)
                }
            }
            if (deletable) dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                dialog.dismiss(); confirmDelete(existing!!)
            }
        }
        dialog.show()
    }

    private fun errorText(e: CategoryError?) = when (e) {
        CategoryError.NAME_EMPTY -> "Vui lòng nhập tên danh mục"
        CategoryError.NAME_TOO_LONG -> "Tên tối đa ${CategoryBook.MAX_NAME} ký tự"
        CategoryError.NAME_DUPLICATE -> "Tên danh mục đã tồn tại"
        else -> "Không lưu được danh mục"
    }

    /** Xóa danh mục: giao dịch của nó được chuyển sang danh mục khác cùng loại, không mất dữ liệu. */
    private fun confirmDelete(cat: TxCategory) {
        val candidates = book.forType(cat.type).filter { it.id != cat.id }
        if (candidates.isEmpty()) {
            Toast.makeText(requireContext(), "Cần còn ít nhất một danh mục khác để chuyển giao dịch sang", Toast.LENGTH_SHORT).show()
            return
        }
        val count = txRepo.getAll(userId).count { it.categoryId == cat.id }
        var target = candidates.last() // thường là "Khác"
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Xóa “${cat.name}”?")
            .setMessage(
                if (count == 0) "Danh mục chưa có giao dịch nào."
                else "Chọn danh mục sẽ nhận $count giao dịch để không mất dữ liệu.",
            )
            .setSingleChoiceItems(candidates.map { it.name }.toTypedArray(), candidates.lastIndex) { _, which -> target = candidates[which] }
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Xóa") { _, _ ->
                book.withRemoved(cat.id, target.id).onSuccess { newBook ->
                    txRepo.reassignCategory(userId, cat.id, target.id)
                    budgetStore.removeCategoryLimit(userId, cat.id)
                    book = newBook
                    categoryRepo.save(userId, book)
                    render()
                    Toast.makeText(requireContext(), "Đã xóa. Giao dịch được chuyển sang ${target.name}", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(requireContext(), "Không xóa được danh mục", Toast.LENGTH_SHORT).show()
                }
            }.show()
    }

    private fun label(text: String) = TextView(requireContext()).apply { this.text = text; textSize = 13f; setPadding(0, dp(8), 0, 0) }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_TYPE, selectedType.dbValue)
    }

    override fun onDestroyView() { super.onDestroyView(); _binding = null }

    private companion object { const val STATE_TYPE = "state_type" }
}
