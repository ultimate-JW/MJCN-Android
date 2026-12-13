package com.ultimatejw.mjcn.ui.main.chat

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.databinding.FragmentChatBinding
import com.ultimatejw.mjcn.ui.main.news.NewsDivider
import com.ultimatejw.mjcn.utils.showToast
import com.ultimatejw.mjcn.ui.common.toggleSkeleton
import dagger.hilt.android.AndroidEntryPoint

/** AI 채팅 탭 (Figma NEW2 / AI 채팅): 추천 질문 + 입력 + 최근 대화 */
@AndroidEntryPoint
class ChatFragment : Fragment() {

    private var _b: FragmentChatBinding? = null
    private val b get() = _b!!
    private val viewModel: ChatViewModel by viewModels()
    private lateinit var adapter: ChatSessionAdapter

    /** 최근 대화는 기본 4개만, "전체 보기" 누르면 모두 */
    private var showAll = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentChatBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = ChatSessionAdapter { session ->
            findNavController().navigate(R.id.action_chat_to_detail, bundleOf("sessionId" to session.id))
        }
        b.rvChatHistory.layoutManager = LinearLayoutManager(requireContext())
        b.rvChatHistory.adapter = adapter
        b.rvChatHistory.addItemDecoration(NewsDivider(requireContext()))

        SUGGESTIONS.forEach { q ->
            val tv = layoutInflater.inflate(R.layout.view_ds_suggestion, b.containerSuggestions, false) as TextView
            tv.text = q
            tv.setOnClickListener { openNewChat(q) }
            b.containerSuggestions.addView(tv)
        }

        b.input.btnSend.isEnabled = false
        b.input.etMessage.doAfterTextChanged { b.input.btnSend.isEnabled = !it.isNullOrBlank() }
        b.input.btnSend.setOnClickListener { sendInput() }
        b.input.etMessage.setOnEditorActionListener { _, id, _ ->
            if (id == EditorInfo.IME_ACTION_SEND) { sendInput(); true } else false
        }

        val toggle = View.OnClickListener {
            showAll = !showAll
            render()
            if (showAll) b.nestedScroll.post { b.nestedScroll.smoothScrollTo(0, b.rvChatHistory.top) }
        }
        b.btnShowAll.setOnClickListener(toggle)
        b.btnHistory.setOnClickListener(toggle)

        b.swipeRefresh.setColorSchemeColors(ContextCompat.getColor(requireContext(), R.color.ds_primary_deep))
        b.swipeRefresh.setOnRefreshListener { viewModel.loadRooms() }

        viewModel.uiState.observe(viewLifecycleOwner) { state ->
            state.error?.let {
                showToast("대화 목록을 불러오지 못했어요. 네트워크 상태를 확인해 주세요.")
                viewModel.consumeError()
            }
            if (!state.isLoading) b.swipeRefresh.isRefreshing = false
            render()
        }
    }

    private fun render() {
        val state = viewModel.uiState.value ?: return
        val sessions = state.sessions
        adapter.submitList(if (showAll) sessions else sessions.take(4))
        val firstLoading = state.isLoading && sessions.isEmpty()
        toggleSkeleton(b.skeletonChat.root, null, firstLoading)
        b.rvChatHistory.isVisible = sessions.isNotEmpty()
        b.tvChatEmpty.isVisible = sessions.isEmpty() && !state.isLoading
        b.btnShowAll.isVisible = sessions.size > 4
        b.btnShowAll.text = if (showAll) "접기" else "전체 보기"
    }

    private fun sendInput() {
        val msg = b.input.etMessage.text.toString().trim()
        if (msg.isEmpty()) return
        b.input.etMessage.text.clear()
        openNewChat(msg)
    }

    private fun openNewChat(initialMessage: String) {
        findNavController().navigate(
            R.id.action_chat_to_detail,
            bundleOf("sessionId" to "", "initialMessage" to initialMessage)
        )
    }

    override fun onResume() {
        super.onResume()
        requireActivity().window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        viewModel.loadRooms()
    }

    override fun onPause() {
        super.onPause()
        @Suppress("DEPRECATION")
        requireActivity().window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }

    companion object {
        val SUGGESTIONS = listOf(
            "남은 전공필수 과목 알려줘",
            "이번 주 마감인 공지 정리해 줘",
            "요즘 많이 열리는 공모전은?",
        )
    }
}
