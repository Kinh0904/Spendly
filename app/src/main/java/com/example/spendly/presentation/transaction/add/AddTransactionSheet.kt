package com.example.spendly.presentation.transaction.add

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import com.example.spendly.MainActivity
import com.example.spendly.databinding.SheetAddTransactionBinding
import com.example.spendly.presentation.receipt.ReceiptFragment
import com.example.spendly.presentation.voice.VoiceExpenseFragment
import com.example.spendly.utils.NavigationHelper
import com.example.spendly.utils.ThemeColors
import com.google.android.material.bottomsheet.BottomSheetDialog

/**
 * Bottom sheet "Thêm giao dịch": nhập thủ công / giọng nói / quét hóa đơn.
 * Dùng chung cho nút + giữa thanh điều hướng và nút + ở khối "Thêm chi tiêu nhanh" của Trang chủ.
 * Giao diện lấy qua ViewBinding (SheetAddTransactionBinding).
 */
object AddTransactionSheet {

    fun show(host: MainActivity, origin: NavigationHelper.Destination) {
        val dialog = BottomSheetDialog(host)
        val binding = SheetAddTransactionBinding.inflate(LayoutInflater.from(host))

        fun open(row: View, screen: () -> Unit) {
            row.setOnClickListener {
                dialog.dismiss()
                screen()
            }
        }
        open(binding.sheetManual) { host.navigateToFragment(ExpenseEntryFragment.newAdd(origin)) }
        open(binding.sheetVoice) { host.navigateToFragment(VoiceExpenseFragment()) }
        open(binding.sheetReceipt) { host.navigateToFragment(ReceiptFragment()) }

        dialog.setContentView(binding.root)
        dialog.setOnShowListener {
            // Khung sheet của Material là view cha trực tiếp của nội dung: giữ góc bo, chỉ đổi màu nền
            // cho khớp nền thẻ của app (sáng/tối).
            (binding.root.parent as? View)?.backgroundTintList = ColorStateList.valueOf(ThemeColors.surface(host))
        }
        dialog.show()
    }
}
