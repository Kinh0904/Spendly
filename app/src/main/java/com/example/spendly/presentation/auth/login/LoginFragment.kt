package com.example.spendly.presentation.auth.login

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.os.bundleOf
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import com.example.spendly.MainActivity
import com.example.spendly.R
import com.example.spendly.data.auth.AuthError
import com.example.spendly.data.auth.AuthRepository
import com.example.spendly.data.remote.RemoteAuthClient
import com.example.spendly.data.remote.RemoteSessionStore
import com.example.spendly.data.transaction.BudgetStore
import com.example.spendly.data.transaction.CategoryRepository
import com.example.spendly.data.transaction.TransactionRepository
import com.example.spendly.databinding.FragmentLoginBinding
import com.example.spendly.domain.auth.AuthValidator
import com.example.spendly.presentation.auth.ForgotPasswordFragment
import com.example.spendly.presentation.auth.messageRes
import com.example.spendly.presentation.auth.register.RegisterFragment
import com.example.spendly.presentation.home.HomeFragment

class LoginFragment : Fragment() {

    private var _binding: FragmentLoginBinding? = null
    private val binding get() = _binding!!

    private lateinit var authRepository: AuthRepository
    private lateinit var remoteAuthClient: RemoteAuthClient
    private var isSubmitting = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentLoginBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        authRepository = AuthRepository.getInstance(requireContext())
        remoteAuthClient = RemoteAuthClient(requireContext())

        showArguments(savedInstanceState)

        binding.etIdentifier.doAfterTextChanged {
            binding.tilIdentifier.error = null
            hideFormError()
        }
        binding.etPassword.doAfterTextChanged {
            binding.tilPassword.error = null
            hideFormError()
        }
        binding.etPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptLogin()
                true
            } else {
                false
            }
        }
        binding.btnLogin.setOnClickListener { attemptLogin() }
        binding.tvForgot.setOnClickListener {
            (activity as? MainActivity)?.navigateToFragment(ForgotPasswordFragment())
        }
        val returnToAssistant = arguments?.getBoolean(ARG_RETURN_TO_ASSISTANT) == true
        binding.tvGoRegister.setOnClickListener {
            (activity as? MainActivity)?.navigateToFragment(
                RegisterFragment.newInstance(returnToAssistant)
            )
        }
    }

    private fun showArguments(savedInstanceState: Bundle?) {
        val args = arguments ?: return
        if (savedInstanceState == null) {
            args.getString(ARG_IDENTIFIER)?.let { binding.etIdentifier.setText(it) }
            if (args.getBoolean(ARG_JUST_REGISTERED) || args.getBoolean(ARG_JUST_RESET)) {
                if (args.getBoolean(ARG_JUST_RESET)) binding.tvNotice.setText(R.string.forgot_success)
                binding.tvNotice.visibility = View.VISIBLE
                binding.etPassword.requestFocus()
            }
        }
    }

    private fun attemptLogin() {
        if (isSubmitting) return
        val identifier = binding.etIdentifier.text?.toString().orEmpty()
        val password = binding.etPassword.text?.toString().orEmpty()

        binding.tvNotice.visibility = View.GONE
        hideFormError()

        val identifierError = AuthValidator.validateIdentifier(identifier)
        val passwordEmpty = password.isEmpty()
        binding.tilIdentifier.error = identifierError?.let { getString(it.messageRes()) }
        binding.tilPassword.error =
            if (passwordEmpty) getString(R.string.auth_error_password_empty) else null
        if (identifierError != null) {
            binding.etIdentifier.requestFocus()
            return
        }
        if (passwordEmpty) {
            binding.etPassword.requestFocus()
            return
        }

        isSubmitting = true
        binding.btnLogin.isEnabled = false
        val remember = binding.cbRemember.isChecked
        val appCtx = requireContext().applicationContext

        remoteAuthClient.login(identifier, password) { outcome ->
            if (_binding == null) return@login
            isSubmitting = false
            binding.btnLogin.isEnabled = true

            when (outcome) {
                is RemoteAuthClient.RemoteAuthOutcome.Success -> {
                    authRepository.saveRemoteSession(outcome.user, remember)
                    RemoteSessionStore.saveToken(appCtx, outcome.accessToken)
                    val txRepo = TransactionRepository.getInstance(appCtx)
                    txRepo.migrateGuestData(outcome.user.id)
                    txRepo.syncOnLogin(outcome.user.id) {
                        BudgetStore.getInstance(appCtx).syncOnLogin(outcome.user.id) {
                            CategoryRepository.getInstance(appCtx).syncOnLogin(outcome.user.id) {
                                if (!isAdded) return@syncOnLogin
                                hideKeyboard()
                                val returnToAssistant = arguments?.getBoolean(ARG_RETURN_TO_ASSISTANT) == true
                                val target = if (returnToAssistant) {
                                    com.example.spendly.presentation.assistant.AssistantFragment()
                                } else {
                                    HomeFragment()
                                }
                                (activity as? MainActivity)?.navigateToFragment(target)
                            }
                        }
                    }
                }
                is RemoteAuthClient.RemoteAuthOutcome.Failure -> {
                    val msg = if (outcome.error == AuthError.STORAGE_FAILED && !outcome.detailMessage.isNullOrBlank()) {
                        "Không kết nối được server (${outcome.detailMessage})"
                    } else {
                        getString(outcome.error.messageRes())
                    }
                    showFormError(msg)
                }
            }
        }
    }

    private fun showFormError(message: String) {
        binding.tvFormError.text = message
        binding.tvFormError.visibility = View.VISIBLE
    }

    private fun hideFormError() {
        _binding?.tvFormError?.visibility = View.GONE
    }

    private fun hideKeyboard() {
        val window = activity?.window ?: return
        WindowCompat.getInsetsController(window, binding.root).hide(WindowInsetsCompat.Type.ime())
    }

    override fun onDestroyView() {
        super.onDestroyView()
        if (::remoteAuthClient.isInitialized) remoteAuthClient.shutdown()
        _binding = null
    }

    companion object {
        private const val ARG_IDENTIFIER = "arg_identifier"
        private const val ARG_JUST_REGISTERED = "arg_just_registered"
        private const val ARG_JUST_RESET = "arg_just_reset"
        private const val ARG_RETURN_TO_ASSISTANT = "arg_return_to_assistant"

        fun forAssistant(): LoginFragment = LoginFragment().apply {
            arguments = bundleOf(ARG_RETURN_TO_ASSISTANT to true)
        }

        fun afterReset(email: String): LoginFragment = LoginFragment().apply {
            arguments = bundleOf(ARG_IDENTIFIER to email, ARG_JUST_RESET to true)
        }

        fun afterRegistration(email: String, returnToAssistant: Boolean = false): LoginFragment = LoginFragment().apply {
            arguments = bundleOf(
                ARG_IDENTIFIER to email,
                ARG_JUST_REGISTERED to true,
                ARG_RETURN_TO_ASSISTANT to returnToAssistant,
            )
        }
    }
}