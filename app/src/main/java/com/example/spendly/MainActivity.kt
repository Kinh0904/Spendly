package com.example.spendly

import android.os.Bundle
import android.view.View
import androidx.appcompat.widget.TooltipCompat
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.recurring.DailyCheckWorker
import com.example.spendly.databinding.ActivityMainBinding
import com.example.spendly.presentation.assistant.AssistantFragment
import com.example.spendly.presentation.auth.ForgotPasswordFragment
import com.example.spendly.presentation.auth.login.LoginFragment
import com.example.spendly.presentation.auth.register.RegisterFragment
import com.example.spendly.presentation.history.HistoryFragment
import com.example.spendly.presentation.home.HomeFragment
import com.example.spendly.presentation.settings.SettingsFragment
import com.example.spendly.presentation.statistics.StatisticsFragment
import com.example.spendly.utils.HasBottomToolbar
import com.example.spendly.utils.ThemeManager

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager.initTheme(this)
        ThemeManager.applyAccent(this) // màu nhấn đã chọn, phải áp dụng trước khi dựng giao diện
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setupAssistantBubble()

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomPadding = maxOf(systemBars.bottom, ime.bottom)

            // Cạnh dưới không đệm ở gốc mà đệm cho vùng chứa màn hình; dải dưới thanh cử chỉ được tô
            // bằng nav_inset_bg (cùng màu thanh điều hướng) để thanh liền tới mép màn hình.
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
            binding.fragmentContainer.setPadding(0, 0, 0, bottomPadding)
            binding.navInsetBg.layoutParams = binding.navInsetBg.layoutParams.also { it.height = systemBars.bottom }
            binding.fabAssistant.translationY = -bottomPadding.toFloat()
            insets
        }

        // Vào thẳng Trang chủ (hỗ trợ cả chế độ khách lẫn đã đăng nhập).
        DailyCheckWorker.schedule(this)
        if (savedInstanceState == null) {
            navigateToFragment(HomeFragment())
        }
        // Chưa đăng nhập thì vào màn hình đăng nhập, đã đăng nhập (và chọn "Lưu đăng nhập") thì vào thẳng Trang chủ.
        /*val loggedIn = AuthRepository.getInstance(this).currentUser() != null
        DailyCheckWorker.schedule(this) // việc nền mỗi ngày: giao dịch định kỳ + nhắc nhở (KEEP: không tạo trùng)
        if (savedInstanceState == null) {
            navigateToFragment(if (loggedIn) HomeFragment() else LoginFragment())
        } else if (!loggedIn && !isAuthScreenShowing()) {
            // Tiến trình bị hệ thống thu hồi: phiên không lưu sẽ mất, không để lộ màn hình bên trong.
            navigateToFragment(LoginFragment())
        }*/
    }

    /** Bong bóng chat AI nổi trên các tab chính; chạm để mở trợ lý. Ẩn ở màn hình đăng nhập và các màn hình phụ. */
    private fun setupAssistantBubble() {
        val bubble = binding.fabAssistant
        val navStrip = binding.navInsetBg
        TooltipCompat.setTooltipText(bubble, getString(R.string.assistant_bubble_hint))
        bubble.setOnClickListener { navigateToFragment(AssistantFragment()) }
        supportFragmentManager.registerFragmentLifecycleCallbacks(object : FragmentManager.FragmentLifecycleCallbacks() {
            override fun onFragmentResumed(fm: FragmentManager, f: Fragment) {
                if (f.id != R.id.fragment_container) return // bỏ qua fragment con (bottom sheet, dialog)
                navStrip.visibility = if (f is HasBottomToolbar) View.VISIBLE else View.GONE
                if (isMainTab(f)) {
                    showBubble(bubble)
                } else {
                    bubble.animate().cancel()
                    bubble.visibility = View.GONE
                }
            }
        }, false)
    }

    private fun isMainTab(f: Fragment?): Boolean =
        f is HomeFragment || f is HistoryFragment || f is StatisticsFragment || f is SettingsFragment

    private fun showBubble(bubble: View) {
        if (bubble.visibility == View.VISIBLE && bubble.alpha == 1f) return
        bubble.animate().cancel()
        if (bubble.visibility != View.VISIBLE) {
            bubble.alpha = 0f
            bubble.scaleX = 0.6f
            bubble.scaleY = 0.6f
            bubble.visibility = View.VISIBLE
        }
        bubble.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(160).start()
    }

    /**
     * Gọi từ ScrollView của các tab chính: cuộn xuống thì thu bong bóng AI lại để không che nội dung,
     * cuộn lên thì hiện lại (xem NavigationHelper.setupBottomToolbar).
     */
    fun onContentScrolled(dy: Int) {
        if (!isMainTab(supportFragmentManager.findFragmentById(R.id.fragment_container))) return
        val bubble = binding.fabAssistant
        when {
            dy > SCROLL_SLOP && bubble.visibility == View.VISIBLE && bubble.alpha == 1f ->
                bubble.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(140)
                    .withEndAction { bubble.visibility = View.GONE }.start()
            dy < -SCROLL_SLOP -> showBubble(bubble)
        }
    }

    private fun isAuthScreenShowing(): Boolean {
        val current = supportFragmentManager.findFragmentById(R.id.fragment_container)
        return current is LoginFragment || current is RegisterFragment || current is ForgotPasswordFragment
    }

    /**
     * Màn hình cấp cao (Trang chủ, Lịch sử, Thống kê, Cài đặt, Đăng nhập/Đăng ký) thay thế hẳn và xóa back stack.
     * Màn hình phụ (nhập chi tiêu, danh mục, ngân sách, giọng nói...) được đẩy lên back stack
     * để nút mũi tên quay lại và nút Back của hệ thống đưa người dùng về đúng màn hình trước đó.
     */
    fun navigateToFragment(fragment: Fragment) {
        val fm = supportFragmentManager
        val topLevel = fragment is HomeFragment || fragment is HistoryFragment ||
            fragment is StatisticsFragment || fragment is SettingsFragment ||
            fragment is LoginFragment || fragment is RegisterFragment
        if (topLevel) fm.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        val tx = fm.beginTransaction()
            .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
            .replace(R.id.fragment_container, fragment)
        if (!topLevel) tx.addToBackStack(null)
        tx.commit()
    }

    private companion object {
        const val SCROLL_SLOP = 8 // px: bỏ qua rung tay nhỏ
    }
}
