package com.ultimatejw.mjcn.ui.main.chat

import com.ultimatejw.mjcn.utils.showToast
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.chip.Chip
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.databinding.FragmentChatBinding
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class ChatFragment : Fragment() {

    private var _binding: FragmentChatBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ChatViewModel by viewModels()
    private lateinit var adapter: ChatSessionAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentChatBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.viewModel = viewModel
        binding.lifecycleOwner = viewLifecycleOwner
        setupRecyclerView()
        setupListeners()
        setupSwipeRefresh()
        observeUiState()
    }

    private fun setupSwipeRefresh() {
        binding.swipeRefresh.setColorSchemeColors(
            ContextCompat.getColor(requireContext(), R.color.primary)
        )
        binding.swipeRefresh.setOnRefreshListener { viewModel.loadRooms() }
    }

    private fun setupRecyclerView() {
        adapter = ChatSessionAdapter { session ->
            findNavController().navigate(R.id.action_chat_to_detail, bundleOf("sessionId" to session.id))
        }
        binding.rvChatHistory.layoutManager = LinearLayoutManager(requireContext())
        binding.rvChatHistory.adapter = adapter
    }

    private fun setupListeners() {
        binding.btnSend.setOnClickListener {
            val message = binding.etMessage.text.toString().trim()
            binding.etMessage.text.clear()
            navigateToNewChat(message)
        }
        binding.tvSuggestion1.setOnClickListener {
            navigateToNewChat(binding.tvSuggestion1.text.toString().trim())
        }
        binding.tvSuggestion2.setOnClickListener {
            navigateToNewChat(binding.tvSuggestion2.text.toString().trim())
        }
        binding.chipGroupCategory.setOnCheckedStateChangeListener { group, checkedIds ->
            val category = checkedIds.firstOrNull()
                ?.let { group.findViewById<Chip>(it)?.text?.toString() }
                ?: "전체"
            viewModel.selectCategory(category)
        }
    }

    private fun navigateToNewChat(initialMessage: String = "") {
        findNavController().navigate(
            R.id.action_chat_to_detail,
            bundleOf("sessionId" to "", "initialMessage" to initialMessage)
        )
    }

    private fun observeUiState() {
        viewModel.uiState.observe(viewLifecycleOwner) { state ->
            state.error?.let {
                showToast("대화 목록을 불러오지 못했어요. 네트워크 상태를 확인해 주세요.")
                viewModel.consumeError()
            }
            val hasAnySession = state.totalCount > 0
            binding.scrollChips.isVisible = hasAnySession
            binding.tvChatEmpty.isVisible = state.sessions.isEmpty() && !state.isLoading
            adapter.submitList(state.sessions)
            if (!state.isLoading) binding.swipeRefresh.isRefreshing = false
        }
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
        _binding = null
    }
}
