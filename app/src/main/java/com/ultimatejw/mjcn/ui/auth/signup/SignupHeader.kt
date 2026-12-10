package com.ultimatejw.mjcn.ui.auth.signup

import android.content.res.ColorStateList
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.view.children
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.databinding.ViewSignupHeaderBinding

/**
 * 회원가입 단계 헤더 (view_signup_header.xml).
 * step = 1..5 이면 진행바 표시, null 이면(계정 생성·프로필 편집) 뒤로가기만 표시.
 */
fun Fragment.bindSignupHeader(header: ViewSignupHeaderBinding, step: Int?) {
    header.btnBack.setOnClickListener { findNavController().popBackStack() }
    if (step == null) {
        header.layoutProgress.visibility = View.GONE
        return
    }
    header.layoutProgress.visibility = View.VISIBLE
    header.tvStep.text = "$step / 5"
    val done = ContextCompat.getColor(requireContext(), R.color.ds_primary_deep)
    val todo = ContextCompat.getColor(requireContext(), R.color.ds_border)
    header.layoutSegments.children.forEachIndexed { i, v ->
        v.backgroundTintList = ColorStateList.valueOf(if (i < step) done else todo)
    }
}
