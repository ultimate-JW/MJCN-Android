package com.ultimatejw.mjcn.ui.main.news

import android.content.res.ColorStateList
import android.view.inputmethod.EditorInfo
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.databinding.FragmentNewsDetailBinding

/** 공지·정보 상세 공용 동작: 뒤로가기, 키보드 inset, 하단 질문 → AI 채팅, 북마크 아이콘 */
object NewsDetailSupport {

    fun setup(fragment: Fragment, b: FragmentNewsDetailBinding, chatActionId: Int, contextTitle: () -> String) {
        val nav = fragment.findNavController()
        b.btnBack.setOnClickListener { nav.popBackStack() }

        ViewCompat.setOnApplyWindowInsetsListener(b.root) { v, insets ->
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            val navBar = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            v.setPadding(0, 0, 0, maxOf(ime, navBar))
            insets
        }

        val et = b.input.etMessage
        et.hint = "띵똥이에게 추가로 물어보기"
        b.input.btnSend.isEnabled = false
        et.doAfterTextChanged { b.input.btnSend.isEnabled = !it.isNullOrBlank() }
        val send = {
            val q = et.text.toString().trim()
            if (q.isNotEmpty()) {
                et.text.clear()
                nav.navigate(
                    chatActionId,
                    bundleOf("sessionId" to "", "initialMessage" to "‘${contextTitle()}’에 대해 질문할게. $q")
                )
            }
        }
        b.input.btnSend.setOnClickListener { send() }
        et.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_SEND) { send(); true } else false }
    }

    fun renderBookmark(b: FragmentNewsDetailBinding, bookmarked: Boolean) {
        val ctx = b.root.context
        b.btnBookmark.setImageResource(if (bookmarked) R.drawable.ic_ms_bookmark_filled else R.drawable.ic_ms_bookmark)
        b.btnBookmark.imageTintList = ColorStateList.valueOf(
            ContextCompat.getColor(ctx, if (bookmarked) R.color.ds_primary_deep else R.color.ds_text_primary)
        )
    }
}
