package com.example.spendly.presentation.settings

import android.graphics.Color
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
        activeView.setTextColor(Color.parseColor("#27243A"))
        activeView.setTypeface(null, android.graphics.Typeface.BOLD)
    }

    private fun resetPill(tv: TextView) {
        tv.background = null
        tv.setTextColor(Color.parseColor("#7A768F"))
        tv.setTypeface(null, android.graphics.Typeface.NORMAL)
    }

    private fun setupAccentSelector() {
        binding.btnAccentPurple.setOnClickListener {
            ThemeManager.setAccentColor(requireContext(), ThemeManager.ACCENT_PURPLE)
            Toast.makeText(requireContext(), "Đã chọn màu Tím", Toast.LENGTH_SHORT).show()
        }

        binding.btnAccentBlue.setOnClickListener {
            ThemeManager.setAccentColor(requireContext(), ThemeManager.ACCENT_BLUE)
            Toast.makeText(requireContext(), "Đã chọn màu Xanh dương", Toast.LENGTH_SHORT).show()
        }

        binding.btnAccentGreen.setOnClickListener {
            ThemeManager.setAccentColor(requireContext(), ThemeManager.ACCENT_GREEN)
            Toast.makeText(requireContext(), "Đã chọn màu Xanh lá", Toast.LENGTH_SHORT).show()
        }

        binding.btnAccentOrange.setOnClickListener {
            ThemeManager.setAccentColor(requireContext(), ThemeManager.ACCENT_ORANGE)
            Toast.makeText(requireContext(), "Đã chọn màu Cam", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupShortcutListeners() {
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

        binding.btnLogout.setOnClickListener { confirmLogout() }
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
