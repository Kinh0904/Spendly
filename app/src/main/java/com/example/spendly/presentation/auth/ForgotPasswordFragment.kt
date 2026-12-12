package com.example.spendly.presentation.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import com.example.spendly.MainActivity
import com.example.spendly.R
import com.example.spendly.data.auth.AuthError
import com.example.spendly.data.remote.RemoteAuthClient
import com.example.spendly.databinding.FragmentForgotPasswordBinding
import com.example.spendly.domain.auth.AuthValidator
import com.example.spendly.presentation.auth.login.LoginFragment

class ForgotPasswordFragment : Fragment() {

    private var _binding: FragmentForgotPasswordBinding? = null
    private val binding get() = _binding!!

    private lateinit var remoteAuthClient: RemoteAuthClient
    private var isSubmitting = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentForgotPasswordBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        remoteAuthClient = RemoteAuthClient(requireContext())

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
        if (isSubmitting) return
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

        isSubmitting = true
        binding.btnSubmit.isEnabled = false

        remoteAuthClient.resetPassword(email, proof, password) { outcome ->
            if (_binding == null) return@resetPassword
            isSubmitting = false
            binding.btnSubmit.isEnabled = true

            when (outcome) {
                is RemoteAuthClient.RemoteAuthOutcome.Success ->
                    (activity as? MainActivity)?.navigateToFragment(LoginFragment.afterReset(outcome.user.email))
                is RemoteAuthClient.RemoteAuthOutcome.Failure -> {
                    binding.tvFormError.text =
                        if (outcome.error == AuthError.STORAGE_FAILED && !outcome.detailMessage.isNullOrBlank()) {
                            "Không kết nối được server (${outcome.detailMessage})"
                        } else {
                            getString(outcome.error.messageRes())
                        }
                    binding.tvFormError.visibility = View.VISIBLE
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        if (::remoteAuthClient.isInitialized) remoteAuthClient.shutdown()
        _binding = null
    }
}