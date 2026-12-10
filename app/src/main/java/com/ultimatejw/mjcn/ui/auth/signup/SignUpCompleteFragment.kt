package com.ultimatejw.mjcn.ui.auth.signup

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.databinding.FragmentSignupCompleteBinding
import com.ultimatejw.mjcn.ui.main.MainActivity
import dagger.hilt.android.AndroidEntryPoint

/**
 * 회원가입 완료 화면. (추후 메인화면으로 연결).
 */
@AndroidEntryPoint
class SignUpCompleteFragment : Fragment() {

    private val viewModel: SignUpViewModel by activityViewModels()

    private var _binding: FragmentSignupCompleteBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSignupCompleteBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewModel.name.takeIf { it.isNotBlank() }?.let {
            binding.tvCompleteTitle.text = getString(R.string.signup_complete_title_named, it)
        }
        binding.btnStart.setOnClickListener {
            val intent = Intent(requireContext(), MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
            activity?.finish()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
