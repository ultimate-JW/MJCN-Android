package com.ultimatejw.mjcn.ui.main.chat
import dagger.hilt.android.AndroidEntryPoint

import android.animation.ValueAnimator
import android.app.Dialog
import android.graphics.Color
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.ultimatejw.mjcn.R
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.shape.AbsoluteCornerSize
import com.google.android.material.snackbar.Snackbar
import com.ultimatejw.mjcn.databinding.DialogDeleteConfirmBinding
import com.ultimatejw.mjcn.databinding.FragmentChatDetailBinding
import com.ultimatejw.mjcn.databinding.PopupCategoryChangeBinding
import com.ultimatejw.mjcn.databinding.PopupChatMenuBinding

@AndroidEntryPoint
class ChatDetailFragment : Fragment() {

    private var _binding: FragmentChatDetailBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ChatDetailViewModel by viewModels()
    private lateinit var messageAdapter: ChatMessageAdapter

    private var isKeyboardVisible = false
    private var keyboardAnimator: ValueAnimator? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentChatDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val sessionId = arguments?.getString("sessionId") ?: ""

        val initialMessage = arguments?.getString("initialMessage").orEmpty()

        setupMessageList()
        setupListeners()
        setupKeyboardAnimation()
        observeState()

        viewModel.loadRoom(sessionId)
        if (initialMessage.isNotBlank()) {
            // 상세 화면에 갔다 돌아오면 뷰가 다시 만들어지므로, 같은 질문이 또 전송되지 않게 지운다
            arguments?.remove("initialMessage")
            viewModel.sendMessage(initialMessage)
        }
    }

    private fun setupMessageList() {
        messageAdapter = ChatMessageAdapter().also {
            it.onRetry = { question ->
                if (viewModel.uiState.value?.isWaiting != true) viewModel.sendMessage(question)
            }
            it.onNewsClick = { noticeId ->
                findNavController().navigate(
                    R.id.action_chatDetail_to_noticeDetail,
                    androidx.core.os.bundleOf("noticeId" to noticeId)
                )
            }
            it.onInfoClick = { infoId ->
                findNavController().navigate(
                    R.id.action_chatDetail_to_infoDetail,
                    androidx.core.os.bundleOf("infoId" to infoId)
                )
            }
            it.onCourseSubmit = { message -> viewModel.sendMessage(message) }
            it.onSuggestionClick = { suggestion ->
                binding.etMessage.setText(suggestion)
                binding.etMessage.setSelection(suggestion.length)
                binding.etMessage.requestFocus()
            }
        }
        binding.rvMessages.layoutManager = LinearLayoutManager(requireContext())
        binding.rvMessages.adapter = messageAdapter
    }

    private fun observeState() {
        viewModel.uiState.observe(viewLifecycleOwner) { state ->
            state.error?.let {
                showToast("요청을 처리하지 못했어요. 잠시 후 다시 시도해 주세요.")
                viewModel.consumeError()
            }
            state.unsentText?.let { text ->
                if (binding.etMessage.text.isNullOrEmpty()) {
                    binding.etMessage.setText(text)
                    binding.etMessage.setSelection(text.length)
                }
                viewModel.consumeUnsentText()
            }
            binding.tvTitle.text = state.title
            messageAdapter.submitList(state.messages) {
                when {
                    state.messages.size == 1 -> binding.rvMessages.scrollToPosition(0)
                    state.messages.isNotEmpty() -> binding.rvMessages.scrollToPosition(state.messages.size - 1)
                }
            }

            // 내 요청 진행 중이거나 서버 대기열에 질문이 남아 있으면 로딩 말풍선 + 입력 잠금
            val waiting = state.isWaiting
            messageAdapter.retryTargetId = state.retryTargetId
            messageAdapter.showLoading = waiting
            if (waiting && state.messages.size == 1) {
                binding.rvMessages.scrollToPosition(0)
            } else if (waiting) {
                binding.rvMessages.scrollToPosition(messageAdapter.itemCount - 1)
            }

            binding.etMessage.isEnabled = !waiting
            updateSendButton(state)
        }
    }

    /** 전송 버튼: 새 질문이 있거나, 입력이 비었고 마지막 질문이 실패했을 때(재시도)만 활성 */
    private fun updateSendButton(state: ChatDetailUiState? = viewModel.uiState.value) {
        val hasText = !binding.etMessage.text.isNullOrBlank()
        val enabled = state != null && !state.isWaiting && (hasText || state.retryTargetId != null)
        binding.btnSend.isEnabled = enabled
        binding.btnSend.alpha = if (enabled) 1f else 0.4f
    }

    private fun setupKeyboardAnimation() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            val navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            val imeVisible = imeBottom > navBottom

            if (imeVisible != isKeyboardVisible) {
                isKeyboardVisible = imeVisible
                animateForKeyboard(imeVisible)
            }
            insets
        }
    }

    /** 새 디자인은 플랫한 입력창이라 키보드 표시 여부와 관계없이 모양 유지 (패딩은 insets 로 처리) */
    @Suppress("UNUSED_PARAMETER")
    private fun animateForKeyboard(keyboardVisible: Boolean) = Unit

    private fun lerp(start: Float, end: Float, fraction: Float) = start + (end - start) * fraction

    private fun setupListeners() {
        binding.btnBack.setOnClickListener {
            findNavController().popBackStack()
        }
        binding.btnMenu.setOnClickListener { anchor ->
            showChatMenuPopup(anchor)
        }
        binding.etMessage.doAfterTextChanged { updateSendButton() }
        binding.btnSend.setOnClickListener {
            val message = binding.etMessage.text.toString().trim()
            if (message.isBlank()) {
                // 새 입력이 없으면 마지막 실패 질문을 같은 ID로 재시도 (spec 5.2.3)
                viewModel.retry()
                return@setOnClickListener
            }
            binding.etMessage.text.clear()
            viewModel.sendMessage(message)
        }
    }

    private fun showChatMenuPopup(anchor: View) {
        val popupBinding = PopupChatMenuBinding.inflate(layoutInflater)

        val popup = PopupWindow(
            popupBinding.root,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            elevation = 16f
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            isOutsideTouchable = true
            animationStyle = android.R.style.Animation_Dialog
        }

        popupBinding.btnChangeCategory.setOnClickListener {
            popup.dismiss()
            showCategoryChangePopup(anchor)
        }
        popupBinding.btnDelete.setOnClickListener {
            popup.dismiss()
            showDeleteConfirmDialog()
        }

        popupBinding.root.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val popupWidth = popupBinding.root.measuredWidth

        val headerLocation = IntArray(2)
        binding.layoutHeader.getLocationOnScreen(headerLocation)
        val headerBottom = headerLocation[1] + binding.layoutHeader.height

        val density = resources.displayMetrics.density
        val margin24dp = (24 * density).toInt()
        val screenWidth = resources.displayMetrics.widthPixels
        val popupX = screenWidth - popupWidth - margin24dp

        popup.showAtLocation(binding.root, Gravity.NO_GRAVITY, popupX, headerBottom)
    }

    private fun showCategoryChangePopup(anchor: View) {
        val popupBinding = PopupCategoryChangeBinding.inflate(layoutInflater)

        val popup = PopupWindow(
            popupBinding.root,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            elevation = 16f
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            isOutsideTouchable = true
        }

        val currentCategory = viewModel.uiState.value?.category.orEmpty()
        val chipMap = mapOf(
            "academic"    to popupBinding.chipAcademic,
            "course"      to popupBinding.chipCourse,
            "scholarship" to popupBinding.chipScholarship,
            "contest"     to popupBinding.chipContest,
            "career"      to popupBinding.chipCareer
        )
        chipMap[currentCategory]?.isChecked = true

        chipMap.values.forEach { chip ->
            chip.setOnClickListener {
                popup.dismiss()
                showToast("카테고리가 변경되었습니다.")
            }
        }

        popupBinding.root.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val popupWidth = popupBinding.root.measuredWidth

        val headerLocation = IntArray(2)
        binding.layoutHeader.getLocationOnScreen(headerLocation)
        val headerBottom = headerLocation[1] + binding.layoutHeader.height

        val density = resources.displayMetrics.density
        val margin24dp = (24 * density).toInt()
        val screenWidth = resources.displayMetrics.widthPixels
        val popupX = screenWidth - popupWidth - margin24dp

        popup.showAtLocation(binding.root, Gravity.NO_GRAVITY, popupX, headerBottom)
    }

    private fun showDeleteConfirmDialog() {
        val dialogBinding = DialogDeleteConfirmBinding.inflate(layoutInflater)

        val density = resources.displayMetrics.density
        val dialogWidth = resources.displayMetrics.widthPixels - (48 * density).toInt()

        val dialog = Dialog(requireContext()).apply {
            setContentView(dialogBinding.root)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setLayout(dialogWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        dialogBinding.btnDeleteConfirm.setOnClickListener {
            dialog.dismiss()
            viewModel.deleteRoom {
                showToast("채팅 내용을 삭제했습니다.")
                findNavController().popBackStack()
            }
        }
        dialogBinding.btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun showToast(message: String) {
        val snackbar = Snackbar.make(binding.root, message, Snackbar.LENGTH_SHORT)
        val snackbarView = snackbar.view

        snackbarView.background = GradientDrawable().apply {
            setColor(Color.parseColor("#CC000000"))
            cornerRadius = 100f
        }
        snackbarView.setPadding(48, 0, 48, 0)

        val tv = snackbarView.findViewById<TextView>(com.google.android.material.R.id.snackbar_text)
        tv.setTextColor(Color.WHITE)
        tv.textAlignment = View.TEXT_ALIGNMENT_CENTER

        val params = snackbarView.layoutParams as FrameLayout.LayoutParams
        params.gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
        params.width = FrameLayout.LayoutParams.WRAP_CONTENT
        params.bottomMargin = (80 * resources.displayMetrics.density).toInt()
        snackbarView.layoutParams = params

        snackbar.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        keyboardAnimator?.cancel()
        _binding = null
    }
}
