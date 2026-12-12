package com.example.spendly.presentation.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import com.example.spendly.MainActivity
import com.example.spendly.R
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.auth.AuthResult
import com.example.spendly.databinding.FragmentForgotPasswordBinding
import com.example.spendly.domain.auth.AuthValidator
import com.example.spendly.presentation.auth.login.LoginFragment

/** Đặt lại mật khẩu khi quên: xác minh bằng email + số điện thoại (hoặc họ tên) đã đăng ký. */
class ForgotPasswordFragment : Fragment() {

    private var _binding: FragmentForgotPasswordBinding? = null
    private val binding get() = _binding!!

    private lateinit var repo: AuthRepository

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentForgotPasswordBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        repo = AuthRepository.getInstance(requireContext())

        binding.btnBack.setOnClickListener { parentFragmentManager.popBackStack() }
        binding.btnSubmit.setOnClickListener { submit() }
        binding.etConfirm.setOnEditorActionListener { _, _, _ -> submit(); true }

        listOf(
            binding.etEmail to binding.tilEmail,
            binding.etProof to binding.tilProof,
            binding.etNewPassword to binding.tilNewPassword,
            binding.etConfirm to binding.tilConfirm,
        ).forEach { (edit, layout) ->
            edit.doAfterTextChanged {
                layout.error = null
                binding.tvFormError.visibility = View.GONE
            }
        }
    }

    private fun submit() {
        val email = binding.etEmail.text?.toString().orEmpty()
        val proof = binding.etProof.text?.toString().orEmpty()
        val password = binding.etNewPassword.text?.toString().orEmpty()
        val confirm = binding.etConfirm.text?.toString().orEmpty()

        val emailError = AuthValidator.validateEmail(email)
        val proofMissing = proof.isBlank()
        val passwordError = AuthValidator.validateNewPassword(password)
        val confirmError = AuthValidator.validateConfirmPassword(password, confirm)

        binding.tilEmail.error = emailError?.let { getString(it.messageRes()) }
        binding.tilProof.error = if (proofMissing) getString(R.string.auth_error_generic) else null
        binding.tilNewPassword.error = passwordError?.let { getString(it.messageRes()) }
        binding.tilConfirm.error = confirmError?.let { getString(it.messageRes()) }
        if (emailError != null || proofMissing || passwordError != null || confirmError != null) return

        when (val result = repo.resetPassword(email, proof, password)) {
            is AuthResult.Success ->
                (activity as? MainActivity)?.navigateToFragment(LoginFragment.afterReset(result.user.email))
            is AuthResult.Failure -> {
                binding.tvFormError.text = getString(result.error.messageRes())
                binding.tvFormError.visibility = View.VISIBLE
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
