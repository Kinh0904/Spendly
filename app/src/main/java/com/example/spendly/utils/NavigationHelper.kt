package com.example.spendly.utils

import android.graphics.Typeface
import android.view.View
import android.widget.TextView
import com.example.spendly.MainActivity
import com.example.spendly.R
import com.example.spendly.presentation.history.HistoryFragment
import com.example.spendly.presentation.home.HomeFragment
import com.example.spendly.presentation.settings.SettingsFragment
import com.example.spendly.presentation.statistics.StatisticsFragment
import com.example.spendly.presentation.category.CategoryFragment
import com.example.spendly.presentation.transaction.add.BudgetFragment
import com.example.spendly.presentation.assistant.AssistantFragment
import com.example.spendly.presentation.receipt.ReceiptFragment
import com.example.spendly.presentation.transaction.add.ExpenseEntryFragment
import com.example.spendly.presentation.voice.VoiceExpenseFragment

object NavigationHelper {

    fun setupBottomToolbar(rootView: View, currentDestination: Destination) {
        val navHome = rootView.findViewById<View>(R.id.nav_home)
        val navHistory = rootView.findViewById<View>(R.id.nav_history)
        val navAdd = rootView.findViewById<View>(R.id.nav_add)
        val navStatistics = rootView.findViewById<View>(R.id.nav_statistics)
        val navSettings = rootView.findViewById<View>(R.id.nav_settings)

        // Tab đang chọn đổi màu theo màu nhấn (icon + chữ + viên thuốc nền), các tab khác xám.
        markSelected(navHome, currentDestination == Destination.HOME)
        markSelected(navHistory, currentDestination == Destination.HISTORY)
        markSelected(navStatistics, currentDestination == Destination.STATISTICS)
        markSelected(navSettings, currentDestination == Destination.SETTINGS)

        navHome?.setOnClickListener {
            if (currentDestination != Destination.HOME) {
                (rootView.context as? MainActivity)?.navigateToFragment(HomeFragment())
            }
        }

        navHistory?.setOnClickListener {
            if (currentDestination != Destination.HISTORY) {
                (rootView.context as? MainActivity)?.navigateToFragment(HistoryFragment())
            }
        }

        navAdd?.setOnClickListener {
            androidx.appcompat.app.AlertDialog.Builder(rootView.context)
                .setTitle("Thêm giao dịch")
                .setItems(arrayOf("Nhập thủ công", "Ghi bằng giọng nói", "Quét hóa đơn")) { _, which ->
                    val host = rootView.context as? MainActivity ?: return@setItems
                    when (which) {
                        0 -> host.navigateToFragment(ExpenseEntryFragment.newAdd(currentDestination))
                        1 -> host.navigateToFragment(VoiceExpenseFragment())
                        else -> host.navigateToFragment(ReceiptFragment())
                    }
                }.show()
        }

        navStatistics?.setOnClickListener {
            if (currentDestination != Destination.STATISTICS) {
                (rootView.context as? MainActivity)?.navigateToFragment(StatisticsFragment())
            }
        }

        navSettings?.setOnClickListener {
            if (currentDestination != Destination.SETTINGS) {
                (rootView.context as? MainActivity)?.navigateToFragment(SettingsFragment())
            }
        }
    }

    private fun markSelected(item: View?, selected: Boolean) {
        item ?: return
        item.findViewById<View>(R.id.nav_pill)?.isSelected = selected
        item.findViewById<View>(R.id.nav_icon)?.isSelected = selected
        item.findViewById<TextView>(R.id.nav_label)?.apply {
            isSelected = selected
            setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    /** Chuyển tới một màn hình chính (dùng khi cần quay về từ form, không có back stack). */
    fun navigateTo(host: MainActivity, destination: Destination) {
        host.navigateToFragment(
            when (destination) {
                Destination.HOME -> HomeFragment()
                Destination.HISTORY -> HistoryFragment()
                Destination.STATISTICS -> StatisticsFragment()
                Destination.SETTINGS -> SettingsFragment()
            },
        )
    }

    enum class Destination {
        HOME, HISTORY, STATISTICS, SETTINGS
    }
}
