package com.ultimatejw.mjcn.ui.main.settings

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.databinding.FragmentSettingsBinding
import com.ultimatejw.mjcn.ui.auth.AuthActivity
import com.ultimatejw.mjcn.ui.main.MainViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/** 설정 (Figma B06) */
@AndroidEntryPoint
class SettingsFragment : Fragment() {

    private var _b: FragmentSettingsBinding? = null
    private val b get() = _b!!
    private val viewModel: SettingsViewModel by viewModels()
    private val mainViewModel: MainViewModel by activityViewModels()

    /** ViewModel 값을 스위치에 반영하는 중에는 리스너가 다시 저장하지 않도록 */
    private var syncing = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentSettingsBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val nav = findNavController()
        b.topBar.tvTitle.text = "설정"
        b.topBar.btnBack.setOnClickListener { nav.popBackStack() }

        b.layoutProfileCard.setOnClickListener { nav.navigate(R.id.action_settings_to_profileEditBasic) }
        b.itemBasicInfo.setOnClickListener { nav.navigate(R.id.action_settings_to_profileEditBasic) }
        b.itemMajor.setOnClickListener { nav.navigate(R.id.action_settings_to_profileEditMajor) }
        b.itemInterest.setOnClickListener { nav.navigate(R.id.action_settings_to_profileEditInterest) }
        b.itemCourseHistory.setOnClickListener { nav.navigate(R.id.action_settings_to_profileEditCourse) }
        b.itemCurrentCourse.setOnClickListener { nav.navigate(R.id.action_settings_to_profileEditCurrentCourse) }
        b.itemBookmarks.setOnClickListener { nav.navigate(R.id.action_settings_to_noticeBookmark) }
        b.tvLogout.setOnClickListener { confirmLogout() }

        setupSwitch(b.switchAll.root, "전체 알림", viewModel::toggleAll)
        setupSwitch(b.switchContest.root, "북마크 마감 알림", viewModel::toggleContest)
        setupSwitch(b.switchNotice.root, "맞춤 소식 알림", viewModel::toggleNotice)
        setupSwitch(b.switchChat.root, "AI 채팅 알림", viewModel::toggleChat)

        viewModel.uiState.observe(viewLifecycleOwner) { s ->
            syncing = true
            b.switchAll.root.isChecked = s.notifAll
            b.switchContest.root.isChecked = s.notifContest
            b.switchNotice.root.isChecked = s.notifNotice
            b.switchChat.root.isChecked = s.notifChat
            listOf(b.switchContest.root, b.switchNotice.root, b.switchChat.root).forEach { it.isEnabled = s.notifAll }
            syncing = false
        }
        viewModel.user.observe(viewLifecycleOwner) { user ->
            if (user == null) return@observe
            b.tvUserName.text = user.name
            b.tvUserInfo.text = user.email.ifBlank {
                "${user.major ?: user.department ?: ""} ${user.grade}학년".trim()
            }
        }
    }

    private fun setupSwitch(sw: MaterialSwitch, label: String, onChange: (Boolean) -> Unit) {
        sw.text = label
        sw.setOnCheckedChangeListener { _, checked -> if (!syncing) onChange(checked) }
    }

    private fun confirmLogout() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("로그아웃할까요?")
            .setNegativeButton("취소", null)
            .setPositiveButton("로그아웃") { _, _ ->
                lifecycleScope.launch {
                    mainViewModel.logout()
                    startActivity(Intent(requireContext(), AuthActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    })
                    requireActivity().finish()
                }
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }
}
