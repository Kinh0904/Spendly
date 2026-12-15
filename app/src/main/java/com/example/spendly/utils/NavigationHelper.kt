package com.example.spendly.utils

import android.graphics.Typeface
import android.view.View
import android.widget.TextView
import com.example.spendly.MainActivity
import com.example.spendly.databinding.ViewToolbarBinding
import com.example.spendly.presentation.history.HistoryFragment
import com.example.spendly.presentation.home.HomeFragment
import com.example.spendly.presentation.settings.SettingsFragment
import com.example.spendly.presentation.statistics.StatisticsFragment
import com.example.spendly.presentation.transaction.add.AddTransactionSheet

object NavigationHelper {

    /**
     * Gắn sự kiện cho thanh điều hướng dưới bằng ViewBinding.
     * [toolbar] là binding của thẻ <include layout="@layout/view_toolbar"> trong màn hình (vd. binding.viewToolbar).
     * [scrollView] (tùy chọn) là vùng cuộn chính của tab: cuộn xuống thì thu bong bóng AI lại, cuộn lên thì hiện lại.
     */
    fun setupBottomToolbar(toolbar: ViewToolbarBinding, currentDestination: Destination, scrollView: View? = null) {
        val host = toolbar.root.context as? MainActivity

        // Tab đang chọn đổi màu theo màu nhấn (icon + chữ + viên thuốc nền), các tab khác xám.
        with(toolbar.navHome) { markSelected(navPill, navIcon, navLabel, currentDestination == Destination.HOME) }
        with(toolbar.navHistory) { markSelected(navPill, navIcon, navLabel, currentDestination == Destination.HISTORY) }
        with(toolbar.navStatistics) { markSelected(navPill, navIcon, navLabel, currentDestination == Destination.STATISTICS) }
        with(toolbar.navSettings) { markSelected(navPill, navIcon, navLabel, currentDestination == Destination.SETTINGS) }

        toolbar.navHome.root.setOnClickListener {
            if (currentDestination != Destination.HOME) host?.navigateToFragment(HomeFragment())
        }
        toolbar.navHistory.root.setOnClickListener {
            if (currentDestination != Destination.HISTORY) host?.navigateToFragment(HistoryFragment())
        }
        toolbar.navAdd.root.setOnClickListener {
            host?.let { AddTransactionSheet.show(it, currentDestination) }
        }
        toolbar.navStatistics.root.setOnClickListener {
            if (currentDestination != Destination.STATISTICS) host?.navigateToFragment(StatisticsFragment())
        }
        toolbar.navSettings.root.setOnClickListener {
            if (currentDestination != Destination.SETTINGS) host?.navigateToFragment(SettingsFragment())
        }

        scrollView?.setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            host?.onContentScrolled(scrollY - oldScrollY)
        }
    }

    private fun markSelected(pill: View, icon: View, label: TextView, selected: Boolean) {
        pill.isSelected = selected
        icon.isSelected = selected
        label.isSelected = selected
        label.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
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
