package com.example.spendly.utils

import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import com.example.spendly.MainActivity
import com.example.spendly.R
import com.example.spendly.presentation.history.HistoryFragment
import com.example.spendly.presentation.home.HomeFragment
import com.example.spendly.presentation.settings.SettingsFragment
import com.example.spendly.presentation.statistics.StatisticsFragment
import com.example.spendly.presentation.category.CategoryFragment
import com.example.spendly.presentation.transaction.add.BudgetFragment
import com.example.spendly.presentation.assistant.AssistantFragment
import com.example.spendly.presentation.transaction.add.AddTransactionSheet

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
            val host = rootView.context as? MainActivity ?: return@setOnClickListener
            AddTransactionSheet.show(host, currentDestination)
        }

        // Cuộn nội dung xuống thì thu bong bóng AI lại để không che dòng cuối; cuộn lên thì hiện lại.
        findScrollView(rootView)?.setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            (rootView.context as? MainActivity)?.onContentScrolled(scrollY - oldScrollY)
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

    /** ScrollView/NestedScrollView đầu tiên trong màn hình (tìm theo chiều sâu). */
    private fun findScrollView(view: View): View? {
        if (view is ScrollView || view is NestedScrollView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) findScrollView(view.getChildAt(i))?.let { return it }
        }
        return null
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
