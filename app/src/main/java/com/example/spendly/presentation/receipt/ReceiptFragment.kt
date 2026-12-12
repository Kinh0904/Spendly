package com.example.spendly.presentation.receipt

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import com.example.spendly.MainActivity
import com.example.spendly.R
import com.example.spendly.databinding.FragmentReceiptBinding
import com.example.spendly.domain.receipt.ReceiptParser
import com.example.spendly.domain.receipt.ReceiptResult
import com.example.spendly.domain.transaction.MoneyFormat
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.presentation.transaction.add.ExpenseEntryFragment
import com.example.spendly.utils.NavigationHelper
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Màn "Quét hóa đơn": chụp ảnh (hoặc chọn từ thư viện), nhận dạng chữ ngay trên máy bằng ML Kit,
 * đọc ra số tiền / ngày / cửa hàng rồi mở form chi tiêu đã điền sẵn để người dùng xem lại và lưu.
 * Ảnh chụp chỉ nằm trong bộ nhớ tạm và bị xóa sau khi đọc xong; không có gì được gửi ra ngoài.
 */
class ReceiptFragment : Fragment() {

    private var _binding: FragmentReceiptBinding? = null
    private val binding get() = _binding!!

    private val recognizerLazy = lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val recognizer get() = recognizerLazy.value

    /** Tệp ảnh do camera ghi vào; nhớ lại qua onSaveInstanceState vì tiến trình có thể bị hệ thống thu hồi khi đang chụp. */
    private var photoFile: File? = null

    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val file = photoFile
        if (saved && file != null) {
            recognize(Uri.fromFile(file))
        } else {
            deletePhoto()
        }
    }

    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) recognize(uri)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentReceiptBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        savedInstanceState?.getString(STATE_PHOTO)?.let { photoFile = File(it) }
        binding.flashButton.visibility = View.GONE // chụp bằng ứng dụng camera của máy nên không điều khiển được đèn flash
        binding.closeScanner.setOnClickListener { parentFragmentManager.popBackStack() }
        binding.manualReceipt.setOnClickListener { openManualEntry() }
        binding.historyButton.setOnClickListener {
            (activity as? MainActivity)?.let { NavigationHelper.navigateTo(it, NavigationHelper.Destination.HISTORY) }
        }
        binding.captureReceipt.setOnClickListener { launchCamera() }
        binding.aiReceipt.setOnClickListener { launchCamera() }
        binding.galleryButton.setOnClickListener {
            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        photoFile?.let { outState.putString(STATE_PHOTO, it.absolutePath) }
    }

    private fun launchCamera() {
        val ctx = requireContext()
        try {
            val dir = File(ctx.cacheDir, "receipts").apply { mkdirs() }
            val file = File.createTempFile("receipt_", ".jpg", dir)
            photoFile = file
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            takePicture.launch(uri)
        } catch (e: Exception) {
            // Máy không có ứng dụng camera hoặc không tạo được tệp tạm.
            Toast.makeText(ctx, "Không mở được camera. Bạn có thể chọn ảnh từ Thư viện.", Toast.LENGTH_LONG).show()
        }
    }

    private fun recognize(uri: Uri) {
        val ctx = requireContext()
        setBusy(true)
        val image = try {
            InputImage.fromFilePath(ctx, uri)
        } catch (e: IOException) {
            setBusy(false)
            showUnreadable()
            return
        }
        recognizer.process(image)
            .addOnSuccessListener { result ->
                if (!isAdded || _binding == null) return@addOnSuccessListener
                setBusy(false)
                onTextRead(result.text)
            }
            .addOnFailureListener {
                if (!isAdded || _binding == null) return@addOnFailureListener
                setBusy(false)
                showUnreadable()
            }
            .addOnCompleteListener { deletePhoto() }
    }

    private fun onTextRead(text: String) {
        val today = LocalDate.now()
        val result = ReceiptParser.parse(text, today)
        if (result.amount == null) {
            showUnreadable()
        } else {
            showConfirm(result, result.amount, today)
        }
    }

    /** Màn "Xác nhận kết quả": cho người dùng thấy máy đọc được gì trước khi điền vào form. */
    private fun showConfirm(result: ReceiptResult, amount: Long, today: LocalDate) {
        val date = result.date ?: today
        val dateText = date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + if (result.date == null) " (hôm nay)" else ""
        val lines = buildList {
            add("Số tiền: ${MoneyFormat.vnd(amount)}")
            add("Ngày: $dateText")
            add("Cửa hàng: ${result.merchant ?: "không đọc được"}")
            if (!result.confident) {
                add("")
                add("Không thấy dòng \"Tổng cộng\", đây là số lớn nhất trên hóa đơn. Hãy kiểm tra lại số tiền.")
            }
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(if (result.confident) "Đã đọc hóa đơn" else "Cần kiểm tra lại")
            .setMessage(lines.joinToString("\n"))
            .setNegativeButton("Chụp lại", null)
            .setPositiveButton("Điền vào form") { _, _ -> openPrefilled(result, amount, date) }
            .show()
    }

    private fun showUnreadable() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Không đọc được số tiền")
            .setMessage("Hãy chụp lại rõ hơn (đủ sáng, thẳng, thấy dòng Tổng cộng), hoặc nhập thủ công.")
            .setNegativeButton("Chụp lại", null)
            .setPositiveButton("Nhập thủ công") { _, _ -> openManualEntry() }
            .show()
    }

    private fun setBusy(busy: Boolean) {
        val b = _binding ?: return
        b.captureReceipt.isEnabled = !busy
        b.galleryButton.isEnabled = !busy
        b.aiReceipt.isEnabled = !busy
        b.scanCaption.setText(if (busy) R.string.receipt_reading else R.string.receipt_caption)
    }

    private fun deletePhoto() {
        photoFile?.delete()
        photoFile = null
    }

    private fun openPrefilled(result: ReceiptResult, amount: Long, date: LocalDate) {
        // Thay màn hình quét bằng form để nút quay lại về đúng nơi đã mở "Quét hóa đơn".
        parentFragmentManager.popBackStack()
        (activity as? MainActivity)?.navigateToFragment(
            ExpenseEntryFragment.newAddPrefilled(
                amount = amount,
                title = result.merchant,
                categoryId = result.categoryId,
                type = TransactionType.EXPENSE,
                date = date,
            ),
        )
    }

    private fun openManualEntry() {
        parentFragmentManager.popBackStack()
        (activity as? MainActivity)?.navigateToFragment(ExpenseEntryFragment.newAdd(NavigationHelper.Destination.HOME))
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onDestroy() {
        super.onDestroy()
        if (recognizerLazy.isInitialized()) recognizer.close()
    }

    private companion object {
        const val STATE_PHOTO = "state_photo"
    }
}
