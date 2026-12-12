package com.example.spendly.presentation.settings

import com.example.spendly.data.recurring.Notifier
import com.example.spendly.data.recurring.RecurringStore
import com.example.spendly.data.recurring.ReminderPrefs
import android.Manifest
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import com.example.spendly.utils.ThemeColors
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.example.spendly.R
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.transaction.BudgetStore
import com.example.spendly.data.transaction.CategoryRepository
import com.example.spendly.data.transaction.TransactionRepository
import com.example.spendly.domain.transaction.CsvExporter
import com.example.spendly.presentation.review.RegretJournalFragment
import java.time.LocalDate
import com.example.spendly.databinding.FragmentSettingsBinding
import com.example.spendly.presentation.auth.login.LoginFragment
import com.example.spendly.utils.SampleDataLoader
import com.example.spendly.utils.ThemeManager

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    /** Hộp thoại "Lưu thành…" của hệ thống: không cần cấp quyền bộ nhớ. */
    private val createCsv = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) writeCsv(uri)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        com.example.spendly.utils.NavigationHelper.setupBottomToolbar(
            binding.root,
            com.example.spendly.utils.NavigationHelper.Destination.SETTINGS
        )
        setupThemeSelector()
        setupAccentSelector()
        setupShortcutListeners()
    }

    private fun setupThemeSelector() {
        val currentMode = ThemeManager.getThemeMode(requireContext())
        highlightModePill(currentMode)

        binding.btnModeLight.setOnClickListener {
            ThemeManager.setThemeMode(requireContext(), ThemeManager.MODE_LIGHT)
            highlightModePill(ThemeManager.MODE_LIGHT)
        }

        binding.btnModeDark.setOnClickListener {
            ThemeManager.setThemeMode(requireContext(), ThemeManager.MODE_DARK)
            highlightModePill(ThemeManager.MODE_DARK)
        }

        binding.btnModeSystem.setOnClickListener {
            ThemeManager.setThemeMode(requireContext(), ThemeManager.MODE_SYSTEM)
            highlightModePill(ThemeManager.MODE_SYSTEM)
        }
    }

    private fun highlightModePill(mode: Int) {
        resetPill(binding.btnModeLight)
        resetPill(binding.btnModeDark)
        resetPill(binding.btnModeSystem)

        val activeView = when (mode) {
            ThemeManager.MODE_LIGHT -> binding.btnModeLight
            ThemeManager.MODE_DARK -> binding.btnModeDark
            else -> binding.btnModeSystem
        }

        activeView.setBackgroundResource(R.drawable.bg_statistics_pill_active)
        activeView.setTextColor(ThemeColors.text(requireContext()))
        activeView.setTypeface(null, android.graphics.Typeface.BOLD)
    }

    private fun resetPill(tv: TextView) {
        tv.background = null
        tv.setTextColor(ThemeColors.muted(requireContext()))
        tv.setTypeface(null, android.graphics.Typeface.NORMAL)
    }

    private fun setupAccentSelector() {
        val current = ThemeManager.getAccent(requireContext())
        binding.checkPurple.visibility = if (current == ThemeManager.ACCENT_PURPLE) View.VISIBLE else View.GONE
        binding.checkBlue.visibility = if (current == ThemeManager.ACCENT_BLUE) View.VISIBLE else View.GONE
        binding.checkGreen.visibility = if (current == ThemeManager.ACCENT_GREEN) View.VISIBLE else View.GONE
        binding.checkOrange.visibility = if (current == ThemeManager.ACCENT_ORANGE) View.VISIBLE else View.GONE

        // Đổi màu nhấn sẽ tạo lại Activity nên toàn bộ app (kể cả thanh điều hướng) đổi màu ngay.
        binding.btnAccentPurple.setOnClickListener { ThemeManager.setAccent(requireActivity(), ThemeManager.ACCENT_PURPLE) }
        binding.btnAccentBlue.setOnClickListener { ThemeManager.setAccent(requireActivity(), ThemeManager.ACCENT_BLUE) }
        binding.btnAccentGreen.setOnClickListener { ThemeManager.setAccent(requireActivity(), ThemeManager.ACCENT_GREEN) }
        binding.btnAccentOrange.setOnClickListener { ThemeManager.setAccent(requireActivity(), ThemeManager.ACCENT_ORANGE) }
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            ReminderPrefs(requireContext()).enabled = true
        } else {
            _binding?.switchReminders?.isChecked = false
            Toast.makeText(requireContext(), R.string.reminder_permission_denied, Toast.LENGTH_LONG).show()
        }
    }

    private fun setupReminderSwitch() {
        val prefs = ReminderPrefs(requireContext())
        // Hiện đúng trạng thái thật: đã bật trong app và hệ thống vẫn cho phép thông báo.
        binding.switchReminders.isChecked = prefs.enabled && Notifier.canNotify(requireContext())
        binding.switchReminders.setOnCheckedChangeListener { button, checked ->
            if (!button.isPressed) return@setOnCheckedChangeListener // bỏ qua khi code tự đặt lại trạng thái
            if (!checked) {
                prefs.enabled = false
            } else if (Notifier.canNotify(requireContext())) {
                prefs.enabled = true
            } else if (Build.VERSION.SDK_INT >= 33) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                button.isChecked = false
                Toast.makeText(requireContext(), R.string.reminder_permission_denied, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun setupShortcutListeners() {
        setupReminderSwitch()
        binding.btnRecurring.setOnClickListener {
            (activity as? com.example.spendly.MainActivity)?.navigateToFragment(com.example.spendly.presentation.recurring.RecurringFragment())
        }
        binding.btnAccount.setOnClickListener {
            (activity as? com.example.spendly.MainActivity)?.navigateToFragment(com.example.spendly.presentation.auth.AccountFragment())
        }

        binding.btnCategoryManagement.setOnClickListener {
            (activity as? com.example.spendly.MainActivity)?.navigateToFragment(com.example.spendly.presentation.category.CategoryFragment())
        }

        binding.btnBudgetSettings.setOnClickListener {
            (activity as? com.example.spendly.MainActivity)?.navigateToFragment(com.example.spendly.presentation.transaction.add.BudgetFragment())
        }

        binding.btnRegretJournal.setOnClickListener {
            (activity as? com.example.spendly.MainActivity)?.navigateToFragment(RegretJournalFragment())
        }
        binding.btnExportCsv.setOnClickListener { startExport() }
        binding.btnDeleteData.setOnClickListener { confirmDeleteData() }
        binding.btnLoadSample.setOnClickListener { confirmLoadSample() }
        binding.btnRemoveSample.setOnClickListener { removeSample() }
        binding.btnLogout.setOnClickListener { confirmLogout() }
    }

    private fun startExport() {
        val user = AuthRepository.getInstance(requireContext()).currentUser() ?: return
        if (TransactionRepository.getInstance(requireContext()).getAll(user.id).isEmpty()) {
            Toast.makeText(requireContext(), "Chưa có giao dịch nào để xuất", Toast.LENGTH_SHORT).show()
            return
        }
        createCsv.launch("spendly-giao-dich-${LocalDate.now()}.csv")
    }

    private fun writeCsv(uri: android.net.Uri) {
        val ctx = requireContext()
        val user = AuthRepository.getInstance(ctx).currentUser() ?: return
        try {
            val txs = TransactionRepository.getInstance(ctx).getAll(user.id)
            val csv = CsvExporter.toCsv(txs, CategoryRepository.getInstance(ctx).load(user.id))
            val out = ctx.contentResolver.openOutputStream(uri) ?: throw java.io.IOException("Không mở được tệp đích")
            out.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
            Toast.makeText(ctx, "Đã xuất ${txs.size} giao dịch", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(ctx, "Không xuất được tệp, vui lòng thử lại", Toast.LENGTH_LONG).show()
        }
    }

    private fun confirmLoadSample() {
        AlertDialog.Builder(requireContext())
            .setTitle("Nạp dữ liệu mẫu?")
            .setMessage("Thêm khoảng 3 tháng giao dịch mẫu (ghi chú \"Dữ liệu mẫu\") vào tài khoản này để xem thử Trang chủ, Thống kê, Nhật ký hối tiếc. Giao dịch thật của bạn được giữ nguyên, và bạn có thể xóa riêng dữ liệu mẫu bất cứ lúc nào.")
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Nạp") { _, _ ->
                val ctx = requireContext()
                val user = AuthRepository.getInstance(ctx).currentUser() ?: return@setPositiveButton
                val n = SampleDataLoader.load(ctx, user.id)
                Toast.makeText(ctx, "Đã thêm $n giao dịch mẫu", Toast.LENGTH_LONG).show()
            }
            .show()
    }

    private fun removeSample() {
        val ctx = requireContext()
        val user = AuthRepository.getInstance(ctx).currentUser() ?: return
        val n = SampleDataLoader.remove(ctx, user.id)
        Toast.makeText(ctx, if (n == 0) "Không có dữ liệu mẫu để xóa" else "Đã xóa $n giao dịch mẫu", Toast.LENGTH_LONG).show()
    }

    /** Xóa giao dịch, ngân sách, hạn mức và danh mục tự tạo của tài khoản này (không đụng tới tài khoản đăng nhập). */
    private fun confirmDeleteData() {
        AlertDialog.Builder(requireContext())
            .setTitle("Xóa toàn bộ dữ liệu?")
            .setMessage("Mọi giao dịch, ngân sách, hạn mức và danh mục tự tạo của tài khoản này sẽ bị xóa, không khôi phục được. Tài khoản đăng nhập vẫn giữ nguyên. Bạn có thể xuất CSV trước để lưu lại.")
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Xóa hết") { _, _ ->
                val ctx = requireContext()
                val user = AuthRepository.getInstance(ctx).currentUser() ?: return@setPositiveButton
                val n = TransactionRepository.getInstance(ctx).deleteAll(user.id)
                BudgetStore.getInstance(ctx).clear(user.id)
                RecurringStore.getInstance(ctx).clear(user.id)
                CategoryRepository.getInstance(ctx).reset(user.id)
                Toast.makeText(ctx, "Đã xóa $n giao dịch và đặt lại danh mục", Toast.LENGTH_LONG).show()
            }
            .show()
    }

    private fun confirmLogout() {
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle(R.string.spendly_logout_title)
            .setMessage(R.string.spendly_logout_description)
            .setNegativeButton(R.string.spendly_stay, null)
            .setPositiveButton(R.string.spendly_logout) { _, _ ->
                AuthRepository.getInstance(requireContext()).logout()
                (activity as? com.example.spendly.MainActivity)?.navigateToFragment(LoginFragment())
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
