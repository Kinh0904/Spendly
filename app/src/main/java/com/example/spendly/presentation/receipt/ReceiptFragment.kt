package com.example.spendly.presentation.receipt

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.example.spendly.MainActivity
import com.example.spendly.databinding.FragmentReceiptBinding
import com.example.spendly.presentation.transaction.add.ExpenseEntryFragment
import com.example.spendly.utils.NavigationHelper
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Màn "Quét hóa đơn". Phiên bản này CHƯA có camera và nhận dạng chữ (OCR) nên không tự đọc được hóa đơn
 * và không lưu giao dịch giả: mọi lựa chọn đều dẫn tới form ghi chi tiêu để người dùng nhập tay.
 */
class ReceiptFragment : Fragment() {

    private var _binding: FragmentReceiptBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentReceiptBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.flashButton.visibility = View.GONE // không có camera nên không có đèn flash
        binding.closeScanner.setOnClickListener { parentFragmentManager.popBackStack() }
        binding.manualReceipt.setOnClickListener { openManualEntry() }
        binding.historyButton.setOnClickListener {
            (activity as? MainActivity)?.let { NavigationHelper.navigateTo(it, NavigationHelper.Destination.HISTORY) }
        }
        val explain = View.OnClickListener { explainThenManual() }
        binding.captureReceipt.setOnClickListener(explain)
        binding.galleryButton.setOnClickListener(explain)
        binding.aiReceipt.setOnClickListener(explain)
    }

    private fun explainThenManual() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Chưa đọc được hóa đơn tự động")
            .setMessage(
                "Phiên bản hiện tại của Spendly chưa có camera và nhận dạng chữ trên hóa đơn, " +
                    "nên mình không tự điền số tiền được. Bạn nhập số tiền và danh mục giúp mình nhé.",
            )
            .setNegativeButton("Đóng", null)
            .setPositiveButton("Nhập thủ công") { _, _ -> openManualEntry() }
            .show()
    }

    private fun openManualEntry() {
        // Thay màn hình quét bằng form để nút quay lại về đúng nơi đã mở "Quét hóa đơn".
        parentFragmentManager.popBackStack()
        (activity as? MainActivity)?.navigateToFragment(ExpenseEntryFragment.newAdd(NavigationHelper.Destination.HOME))
    }

    override fun onDestroyView() { super.onDestroyView(); _binding = null }
}
