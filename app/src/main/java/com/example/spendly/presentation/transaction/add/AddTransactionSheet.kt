package com.example.spendly.presentation.transaction.add

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import com.example.spendly.MainActivity
import com.example.spendly.R
import com.example.spendly.presentation.receipt.ReceiptFragment
import com.example.spendly.presentation.voice.VoiceExpenseFragment
import com.example.spendly.utils.NavigationHelper
import com.example.spendly.utils.ThemeColors
import com.google.android.material.bottomsheet.BottomSheetDialog

/**
 * Bottom sheet "Thêm giao dịch": nhập thủ công / giọng nói / quét hóa đơn.
 * Dùng chung cho nút + giữa thanh điều hướng và nút + ở khối "Thêm chi tiêu nhanh" của Trang chủ.
 */
object AddTransactionSheet {

    fun show(host: MainActivity, origin: NavigationHelper.Destination) {
        val dialog = BottomSheetDialog(host)
        val view = LayoutInflater.from(host).inflate(R.layout.sheet_add_transaction, null, false)

        fun bind(id: Int, open: () -> Unit) {
            view.findViewById<View>(id).setOnClickListener {
                dialog.dismiss()
                open()
            }
        }
        bind(R.id.sheet_manual) { host.navigateToFragment(ExpenseEntryFragment.newAdd(origin)) }
        bind(R.id.sheet_voice) { host.navigateToFragment(VoiceExpenseFragment()) }
        bind(R.id.sheet_receipt) { host.navigateToFragment(ReceiptFragment()) }

        dialog.setContentView(view)
        dialog.setOnShowListener {
            // Giữ góc bo của sheet Material, chỉ đổi màu nền cho khớp nền thẻ của app (sáng/tối).
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                ?.backgroundTintList = ColorStateList.valueOf(ThemeColors.surface(host))
        }
        dialog.show()
    }
}
