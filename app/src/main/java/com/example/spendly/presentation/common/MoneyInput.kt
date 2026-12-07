package com.example.spendly.presentation.common

import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import com.example.spendly.domain.transaction.MoneyFormat
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Ô nhập số tiền tự thêm dấu chấm ngăn cách (45000 -> 45.000) dùng trong các hộp thoại. */
object MoneyInput {

    fun attach(edit: EditText) {
        edit.inputType = InputType.TYPE_CLASS_NUMBER
        edit.addTextChangedListener(object : TextWatcher {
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
            }
        })
    }

    /**
     * Hộp thoại nhập một số tiền. [onResult] nhận số tiền hợp lệ, hoặc null khi người dùng bấm "Xóa"
     * (chỉ có nút này nếu [initial] != null).
     */
    fun prompt(
        context: Context,
        title: String,
        hint: String,
        initial: Long?,
        clearLabel: String,
        onResult: (Long?) -> Unit,
    ) {
        val edit = EditText(context).apply {
            this.hint = hint
            attach(this)
            initial?.let { setText(MoneyFormat.group(it)) }
        }
        val pad = (20 * context.resources.displayMetrics.density).toInt()
        val frame = FrameLayout(context).apply { setPadding(pad, pad / 2, pad, 0); addView(edit) }
        val builder = MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setView(frame)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Lưu", null)
        if (initial != null) builder.setNeutralButton(clearLabel) { _, _ -> onResult(null) }
        val dialog = builder.create()
        dialog.setOnShowListener {
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val value = MoneyFormat.parse(edit.text.toString())
                if (value == null) {
                    Toast.makeText(context, "Số tiền không hợp lệ", Toast.LENGTH_SHORT).show()
                } else {
                    onResult(value)
                    dialog.dismiss()
                }
            }
        }
        dialog.show()
    }
}
