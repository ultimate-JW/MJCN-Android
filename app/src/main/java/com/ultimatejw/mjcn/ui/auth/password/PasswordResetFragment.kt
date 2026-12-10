package com.ultimatejw.mjcn.ui.auth.password

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.ultimatejw.mjcn.databinding.FragmentPasswordResetBinding
import com.ultimatejw.mjcn.ui.auth.signup.bindSignupHeader
import com.ultimatejw.mjcn.ui.common.LoadingDialog
import com.ultimatejw.mjcn.utils.showToast
import dagger.hilt.android.AndroidEntryPoint

/** 로그인 화면 '비밀번호를 잊으셨나요?' → 이메일 인증 후 새 비밀번호 설정 */
@AndroidEntryPoint
class PasswordResetFragment : Fragment() {

    private var _b: FragmentPasswordResetBinding? = null
    private val b get() = _b!!
    private val viewModel: PasswordResetViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentPasswordResetBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        bindSignupHeader(b.header, null)
        arguments?.getString("email")?.takeIf { it.isNotBlank() }?.let { b.etEmail.setText(it) }

        b.btnNext.setOnClickListener {
            when (viewModel.state.value?.stage) {
                ResetStage.EMAIL -> viewModel.requestCode(b.etEmail.text.toString())
                ResetStage.CODE -> viewModel.verifyCode(b.etCode.text.toString())
                ResetStage.NEW_PASSWORD -> viewModel.confirm(b.etPassword.text.toString(), b.etPasswordConfirm.text.toString())
                else -> Unit
            }
        }
        b.tvResend.setOnClickListener { viewModel.requestCode(b.etEmail.text.toString(), resend = true) }

        viewModel.state.observe(viewLifecycleOwner, ::render)
    }

    private fun render(s: PasswordResetState) {
        if (s.loading) LoadingDialog.show(childFragmentManager) else LoadingDialog.hide(childFragmentManager)
        b.btnNext.isEnabled = !s.loading

        b.tvError.visibility = if (s.error == null) View.GONE else View.VISIBLE
        b.tvError.text = s.error
        s.message?.let { showToast(it); viewModel.consumeMessage() }

        b.etEmail.isEnabled = s.stage == ResetStage.EMAIL
        b.etEmail.alpha = if (s.stage == ResetStage.EMAIL) 1f else 0.6f
        b.layoutCode.visibility = if (s.stage == ResetStage.CODE) View.VISIBLE else View.GONE
        b.layoutPassword.visibility = if (s.stage == ResetStage.NEW_PASSWORD) View.VISIBLE else View.GONE

        when (s.stage) {
            ResetStage.EMAIL -> {
                b.tvDesc.text = "가입한 이메일로 인증 코드를 보내 드려요."
                b.btnNext.text = "인증 코드 받기"
            }
            ResetStage.CODE -> {
                b.tvDesc.text = "메일로 받은 인증 코드를 입력해 주세요.\n메일이 안 보이면 스팸함도 확인해 주세요."
                b.btnNext.text = "확인"
            }
            ResetStage.NEW_PASSWORD -> {
                b.tvDesc.text = "새로 사용할 비밀번호를 입력해 주세요."
                b.btnNext.text = "비밀번호 변경"
            }
            ResetStage.DONE -> {
                showToast("비밀번호를 바꿨어요. 새 비밀번호로 로그인해 주세요.")
                // 로그인 화면 이메일 칸 채우기
                findNavController().previousBackStackEntry?.savedStateHandle?.set(RESULT_EMAIL, b.etEmail.text.toString().trim())
                findNavController().popBackStack()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }

    companion object {
        const val RESULT_EMAIL = "password_reset_email"
    }
}
