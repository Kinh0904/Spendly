package com.example.spendly.presentation.voice

import android.Manifest
import android.app.DatePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.spendly.MainActivity
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.transaction.CategoryRepository
import com.example.spendly.databinding.FragmentVoiceExpenseBinding
import com.example.spendly.domain.nlp.Confidence
import com.example.spendly.domain.nlp.ExpenseParser
import com.example.spendly.domain.nlp.ParsedExpense
import com.example.spendly.domain.transaction.CategoryBook
import com.example.spendly.domain.transaction.DateLabels
import com.example.spendly.domain.transaction.MoneyFormat
import com.example.spendly.domain.transaction.TransactionType
import com.example.spendly.domain.transaction.TransactionValidator
import com.example.spendly.presentation.transaction.TransactionActions
import com.example.spendly.presentation.transaction.add.ExpenseEntryFragment
import com.example.spendly.utils.NavigationHelper
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.time.LocalDate

/**
 * Ghi chi tiêu bằng giọng nói: SpeechRecognizer của hệ thống (vi-VN) -> bộ phân tích câu tiếng Việt
 * -> thẻ xem lại để người dùng sửa/xác nhận trước khi lưu. Không lưu bản ghi âm.
 * Bộ phân tích dựa trên quy tắc nên có thể nhận sai; vì vậy luôn cần bước xác nhận.
 */
class VoiceExpenseFragment : Fragment() {

    private var _binding: FragmentVoiceExpenseBinding? = null
    private val binding get() = _binding!!

    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private val today: LocalDate = LocalDate.now()

    private lateinit var userId: String
    private var book: CategoryBook = CategoryBook.DEFAULT

    // Giá trị đang xem lại (số tiền/tên lấy từ ô nhập khi lưu).
    private var reviewType = TransactionType.EXPENSE
    private var reviewCategoryId: String? = null
    private var reviewDate: LocalDate = today

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening()
        else showError("Chưa có quyền dùng micro", "Bạn có thể bật quyền micro trong Cài đặt của máy, hoặc gõ câu vào ô bên dưới ở màn hình trước.")
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentVoiceExpenseBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val user = AuthRepository.getInstance(requireContext()).currentUser() ?: return
        userId = user.id
        book = CategoryRepository.getInstance(requireContext()).load(userId)

        NavigationHelper.setupBottomToolbar(binding.root, NavigationHelper.Destination.HOME)
        binding.navBack.setOnClickListener { parentFragmentManager.popBackStack() }
        binding.startVoice.setOnClickListener { onStartClicked() }
        binding.parseText.setOnClickListener { onParseTyped() }
        binding.tryAgain.setOnClickListener { showReady() }
        binding.repeatVoice.setOnClickListener { showReady() }
        binding.manualEntry.setOnClickListener {
            (activity as? MainActivity)?.navigateToFragment(ExpenseEntryFragment.newAdd(NavigationHelper.Destination.HOME))
        }
        binding.saveVoice.setOnClickListener { onSave() }
        binding.reviewCategory.setOnClickListener { pickCategory() }
        binding.reviewDate.setOnClickListener { pickDate() }
        binding.voiceExample.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Bạn có thể nói…")
                .setMessage(
                    "• Ăn sáng bốn lăm nghìn → 45.000 đ\n• Cà phê 30k → 30.000 đ\n• Hôm qua ăn phở 45 nghìn\n" +
                        "• Một củ rưỡi tiền trọ → 1.500.000 đ\n• Nhận lương 15 triệu → khoản thu\n\n" +
                        "Mình chỉ phân tích theo quy tắc, nên bạn luôn được xem lại trước khi lưu.",
                )
                .setPositiveButton("Đóng", null).show()
        }
        binding.reviewAmount.addTextChangedListener(object : TextWatcher {
            private var busy = false
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (busy) return
                busy = true
                val digits = s.toString().filter { it in '0'..'9' }.take(12).trimStart('0')
                val f = if (digits.isEmpty()) "" else MoneyFormat.group(digits.toLong())
                if (f != s.toString()) { binding.reviewAmount.setText(f); binding.reviewAmount.setSelection(f.length) }
                busy = false
            }
        })
        showReady()
    }

    // ---------------------------------------------------------------- nghe

    private fun onStartClicked() {
        if (listening) { stopListening(); return }
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startListening()
        } else {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Cho phép dùng micro")
                .setMessage("Spendly dùng giọng nói để tách số tiền và danh mục; không lưu bản ghi âm.")
                .setNegativeButton("Để sau", null)
                .setPositiveButton("Cho phép") { _, _ -> micPermission.launch(Manifest.permission.RECORD_AUDIO) }
                .show()
        }
    }

    private fun startListening() {
        val ctx = requireContext()
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            showError(
                "Máy chưa hỗ trợ nhận giọng nói",
                "Thiết bị này không có dịch vụ nhận giọng nói. Bạn có thể gõ câu vào ô ở màn hình trước hoặc nhập tay.",
            )
            return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(ctx).also { it.setRecognitionListener(listener) }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        listening = true
        binding.voiceStatus.text = "Đang nghe… hãy nói khoản chi của bạn"
        binding.startVoice.text = "Dừng"
        recognizer?.startListening(intent)
    }

    private fun stopListening() {
        recognizer?.stopListening()
    }

    private fun resetListeningUi() {
        listening = false
        _binding?.let {
            it.startVoice.text = "Bắt đầu ghi"
            it.voiceStatus.text = "Chạm để nói"
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
            _binding?.voiceStatus?.text = "“$text”"
        }

        override fun onResults(results: Bundle?) {
            resetListeningUi()
            val options = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            handleSentences(options)
        }

        override fun onError(error: Int) {
            resetListeningUi()
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                    showError("Mình chưa nghe rõ", "Thử nói ngắn hơn, ví dụ ‘cà phê 30k’")
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                    showError("Chưa có quyền dùng micro", "Hãy cấp quyền micro cho Spendly trong Cài đặt của máy.")
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
                    showError("Không nhận được giọng nói", "Dịch vụ nhận giọng nói của máy cần kết nối mạng. Kiểm tra mạng rồi thử lại, hoặc nhập tay.")
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                    showError("Dịch vụ đang bận", "Đợi vài giây rồi thử lại.")
                else -> showError("Không nhận được giọng nói", "Bạn thử lại hoặc nhập tay nhé.")
            }
        }
    }

    // ------------------------------------------------------- phân tích câu

    private fun onParseTyped() {
        val text = binding.voiceTextInput.text.toString().trim()
        if (text.isEmpty()) {
            Toast.makeText(requireContext(), "Hãy gõ một câu, ví dụ: trưa nay ăn bún bò 45k", Toast.LENGTH_SHORT).show()
            return
        }
        (requireContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
            ?.hideSoftInputFromWindow(binding.root.windowToken, 0)
        handleSentences(listOf(text))
    }

    /** Thử lần lượt các kết quả nhận dạng, lấy kết quả đầu tiên tách được số tiền. */
    private fun handleSentences(options: List<String>) {
        for (sentence in options) {
            val parsed = ExpenseParser.parse(sentence, today, book)
            if (parsed != null) { showReview(sentence, parsed); return }
        }
        val heard = options.firstOrNull()
        showError(
            if (heard == null) "Mình chưa nghe rõ" else "Chưa thấy số tiền",
            if (heard == null) "Thử nói ngắn hơn, ví dụ ‘cà phê 30k’"
            else "Mình nghe được: “$heard”\nHãy nói kèm số tiền, ví dụ ‘cà phê 30k’.",
        )
    }

    // -------------------------------------------------------------- hiển thị

    private fun showReady() {
        binding.voiceReady.visibility = View.VISIBLE
        binding.voiceError.visibility = View.GONE
        binding.voiceReview.visibility = View.GONE
    }

    private fun showError(title: String, desc: String) {
        _binding ?: return
        binding.errorTitle.text = title
        binding.errorDesc.text = desc
        binding.voiceReady.visibility = View.GONE
        binding.voiceReview.visibility = View.GONE
        binding.voiceError.visibility = View.VISIBLE
    }

    private fun showReview(sentence: String, p: ParsedExpense) {
        reviewType = p.type
        reviewCategoryId = p.categoryId?.takeIf { book.byId(it)?.type == p.type }
        reviewDate = p.date
        binding.transcript.text = "🎙  Câu đã nói: $sentence"
        binding.reviewAmount.setText(MoneyFormat.group(p.amount))
        binding.reviewTitle.setText(p.title.orEmpty())
        renderCategory()
        renderDate()

        val warnings = mutableListOf<String>()
        if (p.confidence == Confidence.LOW) warnings += "Câu có nhiều số tiền, mình chọn một số — hãy kiểm tra lại."
        if (p.confidence == Confidence.MEDIUM) warnings += "Mình đoán đây là số tiền theo nghìn đồng — hãy kiểm tra lại."
        if (p.isLarge) warnings += "Số tiền khá lớn (${MoneyFormat.vnd(p.amount)}), kiểm tra kỹ trước khi lưu."
        if (reviewCategoryId == null) warnings += "Chưa đoán được danh mục, hãy chọn một danh mục."
        binding.reviewWarning.text = warnings.joinToString("\n")
        binding.reviewWarning.visibility = if (warnings.isEmpty()) View.GONE else View.VISIBLE

        binding.voiceReady.visibility = View.GONE
        binding.voiceError.visibility = View.GONE
        binding.voiceReview.visibility = View.VISIBLE
    }

    private fun renderCategory() {
        val name = reviewCategoryId?.let { book.byId(it)?.name } ?: "chạm để chọn"
        val kind = if (reviewType == TransactionType.INCOME) "Khoản thu" else "Khoản chi"
        binding.reviewCategory.text = "$kind · Danh mục: $name  ›"
    }

    private fun renderDate() {
        binding.reviewDate.text = "Ngày: ${DateLabels.relative(reviewDate, today)} (${DateLabels.full(reviewDate)})  ›"
    }

    private fun pickCategory() {
        val all = book.forType(TransactionType.EXPENSE) + book.forType(TransactionType.INCOME)
        val items = all.map { (if (it.type == TransactionType.INCOME) "Thu · " else "Chi · ") + it.name }.toTypedArray()
        MaterialAlertDialogBuilder(requireContext()).setTitle("Chọn danh mục")
            .setItems(items) { _, i ->
                reviewType = all[i].type
                reviewCategoryId = all[i].id
                renderCategory()
            }.show()
    }

    private fun pickDate() {
        val dialog = DatePickerDialog(
            requireContext(),
            { _, y, m, d -> reviewDate = LocalDate.of(y, m + 1, d); renderDate() },
            reviewDate.year, reviewDate.monthValue - 1, reviewDate.dayOfMonth,
        )
        dialog.datePicker.maxDate = today.plusDays(TransactionValidator.MAX_FUTURE_DAYS)
            .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        dialog.show()
    }

    // ------------------------------------------------------------------- lưu

    private fun onSave() {
        val amount = MoneyFormat.parse(binding.reviewAmount.text.toString())
        if (amount == null) {
            Toast.makeText(requireContext(), "Số tiền không hợp lệ", Toast.LENGTH_SHORT).show()
            return
        }
        if (reviewCategoryId == null) {
            Toast.makeText(requireContext(), "Hãy chọn danh mục", Toast.LENGTH_SHORT).show()
            return
        }
        if (amount >= ParsedExpense.LARGE_AMOUNT) {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Xác nhận số tiền")
                .setMessage("Lưu ${MoneyFormat.vnd(amount)}? Giọng nói có thể bị nhận sai chữ số.")
                .setNegativeButton("Kiểm tra lại", null)
                .setPositiveButton("Lưu") { _, _ -> doSave(amount) }
                .show()
        } else doSave(amount)
    }

    private fun doSave(amount: Long) {
        val saved = TransactionActions.quickSave(
            requireContext(), userId, book, amount,
            binding.reviewTitle.text.toString(), reviewCategoryId, reviewType, reviewDate,
        )
        if (saved == null) {
            Toast.makeText(requireContext(), "Không lưu được, vui lòng thử lại", Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(requireContext(), "Đã lưu ${MoneyFormat.vnd(saved.amount)}", Toast.LENGTH_SHORT).show()
        (activity as? MainActivity)?.let { NavigationHelper.navigateTo(it, NavigationHelper.Destination.HOME) }
    }

    override fun onDestroyView() {
        recognizer?.destroy()
        recognizer = null
        listening = false
        super.onDestroyView()
        _binding = null
    }
}
