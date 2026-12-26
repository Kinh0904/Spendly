package com.example.spendly.presentation.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import com.example.spendly.data.auth.AuthError
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.auth.AuthResult
import com.example.spendly.databinding.FragmentAccountBinding
import com.example.spendly.domain.auth.AuthValidator
import com.example.spendly.utils.NavigationHelper
import com.example.spendly.utils.HasBottomToolbar

/** Màn "Tài khoản": sửa họ tên, email, số điện thoại và đổi mật khẩu. Mở từ Cài đặt. */
class AccountFragment : Fragment(), HasBottomToolbar {

    private var _binding: FragmentAccountBinding? = null
    private val binding get() = _binding!!

    private lateinit var repo: AuthRepository

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAccountBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        repo = AuthRepository.getInstance(requireContext())

        if (repo.currentUser() == null) {
            (activity as? com.example.spendly.MainActivity)
                ?.navigateToFragment(com.example.spendly.presentation.auth.login.LoginFragment())
            return
        }

        NavigationHelper.setupBottomToolbar(binding.viewToolbar, NavigationHelper.Destination.SETTINGS)
        binding.navBack.setOnClickListener { parentFragmentManager.popBackStack() }


        // Không điền lại khi xoay màn hình: EditText tự khôi phục nội dung người dùng đang sửa dở.
        if (savedInstanceState == null) {
            repo.currentUser()?.let {
                binding.etFullName.setText(it.fullName)
                binding.etEmail.setText(it.email)
                binding.etPhone.setText(it.phone.orEmpty())
            }
        }

        listOf(
            binding.etFullName to binding.tilFullName,
            binding.etEmail to binding.tilEmail,
            binding.etPhone to binding.tilPhone,
            binding.etCurrent to binding.tilCurrent,
            binding.etNew to binding.tilNew,
            binding.etConfirm to binding.tilConfirm,
        ).forEach { (edit, layout) -> edit.doAfterTextChanged { layout.error = null } }

        binding.btnSaveProfile.setOnClickListener { saveProfile() }
        binding.btnChangePassword.setOnClickListener { changePassword() }
    }

    private fun saveProfile() {
        val user = repo.currentUser() ?: return
        val name = binding.etFullName.text?.toString().orEmpty()
        val email = binding.etEmail.text?.toString().orEmpty()
        val phone = binding.etPhone.text?.toString().orEmpty()
        binding.tvProfileMessage.visibility = View.GONE
        binding.tvProfileError.visibility = View.GONE

        val nameError = AuthValidator.validateName(name)
        val emailError = AuthValidator.validateEmail(email)
        val phoneError = AuthValidator.validateOptionalPhone(phone)
        binding.tilFullName.error = nameError?.let { getString(it.messageRes()) }
        binding.tilEmail.error = emailError?.let { getString(it.messageRes()) }
        binding.tilPhone.error = phoneError?.let { getString(it.messageRes()) }
        if (nameError != null || emailError != null || phoneError != null) return

        when (val result = repo.updateProfile(user.id, name, email, phone)) {
            is AuthResult.Success -> {
                binding.etFullName.setText(result.user.fullName)
                binding.etEmail.setText(result.user.email)
                binding.etPhone.setText(result.user.phone.orEmpty())
                binding.tvProfileMessage.visibility = View.VISIBLE
            }
            is AuthResult.Failure -> when (result.error) {
                AuthError.EMAIL_TAKEN -> binding.tilEmail.error = getString(result.error.messageRes())
                AuthError.PHONE_TAKEN -> binding.tilPhone.error = getString(result.error.messageRes())
                else -> {
                    binding.tvProfileError.text = getString(result.error.messageRes())
                    binding.tvProfileError.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun changePassword() {
        val user = repo.currentUser() ?: return
        val current = binding.etCurrent.text?.toString().orEmpty()
        val new = binding.etNew.text?.toString().orEmpty()
        val confirm = binding.etConfirm.text?.toString().orEmpty()
        binding.tvPasswordMessage.visibility = View.GONE

        val currentEmpty = current.isEmpty()
        val newError = AuthValidator.validateNewPassword(new)
        val confirmError = AuthValidator.validateConfirmPassword(new, confirm)
        binding.tilCurrent.error = if (currentEmpty) getString(com.example.spendly.R.string.auth_error_password_empty) else null
        binding.tilNew.error = newError?.let { getString(it.messageRes()) }
        binding.tilConfirm.error = confirmError?.let { getString(it.messageRes()) }
        if (currentEmpty || newError != null || confirmError != null) return

        when (val result = repo.changePassword(user.id, current, new)) {
            is AuthResult.Success -> {
                binding.etCurrent.text = null
                binding.etNew.text = null
                binding.etConfirm.text = null
                binding.tvPasswordMessage.visibility = View.VISIBLE
            }
            is AuthResult.Failure -> binding.tilCurrent.error = getString(result.error.messageRes())
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
