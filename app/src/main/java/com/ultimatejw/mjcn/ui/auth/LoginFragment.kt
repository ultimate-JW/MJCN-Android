package com.ultimatejw.mjcn.ui.auth

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.databinding.FragmentLoginBinding
import com.ultimatejw.mjcn.ui.common.LoadingDialog
import com.ultimatejw.mjcn.ui.main.MainActivity
import com.ultimatejw.mjcn.utils.showToast
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class LoginFragment : Fragment() {

    private var _binding: FragmentLoginBinding? = null
    private val binding get() = _binding!!

    private val viewModel: LoginViewModel by viewModels()
    private var isPasswordVisible = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLoginBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.viewModel = viewModel
        binding.lifecycleOwner = viewLifecycleOwner
        setupListeners()
        observeViewModel()
    }

    private fun observeViewModel() {
        viewModel.uiState.observe(viewLifecycleOwner) { state ->
            if (state.isLoading) {
                LoadingDialog.show(childFragmentManager)
            } else {
                LoadingDialog.hide(childFragmentManager)
            }
            binding.btnLogin.isEnabled = state.isFormValid && !state.isLoading
            if (state.isFormValid) {
                binding.btnLogin.setBackgroundResource(R.drawable.bg_btn_primary)
                binding.btnLogin.setTextColor(requireContext().getColor(R.color.ds_on_primary))
            } else {
                binding.btnLogin.setBackgroundResource(R.drawable.bg_btn_disabled)
                binding.btnLogin.setTextColor(requireContext().getColor(R.color.text_disabled))
            }
            state.emailError?.let { binding.etEmail.error = it }
            state.passwordError?.let { binding.etPassword.error = it }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.event.collect { event ->
                    when (event) {
                        is LoginEvent.NavigateToMain -> navigateToMain()
                        is LoginEvent.NavigateToStep -> navigateToStep(event.step)
                        is LoginEvent.ShowError -> showToast(event.message)
                    }
                }
            }
        }
    }

    private fun setupListeners() {
        binding.etEmail.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { viewModel.onEmailChanged(s.toString()) }
        })

        binding.etPassword.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { viewModel.onPasswordChanged(s.toString()) }
        })

        binding.btnTogglePassword.setOnClickListener {
            isPasswordVisible = !isPasswordVisible
            binding.etPassword.inputType = if (isPasswordVisible) {
                android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            } else {
                android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            binding.etPassword.setSelection(binding.etPassword.text?.length ?: 0)
            binding.btnTogglePassword.setImageResource(
                if (isPasswordVisible) R.drawable.ic_visibility else R.drawable.ic_visibility_off
            )
        }

        binding.btnLogin.setOnClickListener { viewModel.login() }

        // 카카오 SDK 미연동 — 시연 중 눌러도 아무 반응 없도록 클릭 비활성 (모양은 그대로 유지)
        binding.btnKakaoLogin.isClickable = false
        binding.btnKakaoLogin.isFocusable = false

        binding.tvSignUp.setOnClickListener {
            findNavController().navigate(R.id.action_login_to_signup)
        }

        // 비밀번호 재설정 후 돌아오면 이메일 채우고 비밀번호 칸으로
        findNavController().currentBackStackEntry?.savedStateHandle
            ?.getLiveData<String>(com.ultimatejw.mjcn.ui.auth.password.PasswordResetFragment.RESULT_EMAIL)
            ?.observe(viewLifecycleOwner) { email ->
                if (!email.isNullOrBlank()) {
                    binding.etEmail.setText(email)
                    binding.etPassword.requestFocus()
                }
            }

        binding.tvForgotPassword.setOnClickListener {
            findNavController().navigate(
                R.id.action_login_to_passwordReset,
                androidx.core.os.bundleOf("email" to binding.etEmail.text?.toString().orEmpty())
            )
        }
    }

    private fun navigateToMain() {
        val intent = Intent(requireContext(), MainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
    }

    /** 온보딩 미완료 사용자를 멈춘 단계로 보낸다. step=2는 step1과 묶여 저장되므로 step1로 간주. */
    private fun navigateToStep(step: Int) {
        val actionId = when (step) {
            1, 2 -> R.id.action_login_to_step1
            3 -> R.id.action_login_to_step3
            4 -> R.id.action_login_to_step4
            5 -> R.id.action_login_to_step5
            else -> R.id.action_login_to_step1
        }
        findNavController().navigate(actionId)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
