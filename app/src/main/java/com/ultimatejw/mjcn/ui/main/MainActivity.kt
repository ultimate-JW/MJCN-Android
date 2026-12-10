package com.ultimatejw.mjcn.ui.main

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.ultimatejw.mjcn.R
import com.ultimatejw.mjcn.databinding.ActivityMainBinding
import com.ultimatejw.mjcn.ui.auth.AuthActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_main) as NavHostFragment
        val navController = navHostFragment.navController

        binding.bottomNav.setupWithNavController(navController)

        lifecycleScope.launch {
            viewModel.sessionExpiredFlow.collect {
                // 토큰만이 아니라 로그인 플래그·로컬 사용자까지 정리해야 다음 실행 때 메인→401→로그인 튕김이 없음
                viewModel.logout(remote = false)
                val intent = Intent(this@MainActivity, AuthActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                startActivity(intent)
            }
        }

        // 하단 탭은 탭 루트 화면에서만 표시
        val tabRoots = setOf(
            R.id.homeFragment, R.id.newsFragment, R.id.chatFragment, R.id.myStudyFragment,
        )
        var onTabRoot = true
        com.ultimatejw.mjcn.ui.common.applySystemBarInsets(binding.root, binding.bottomNav) { onTabRoot }
        binding.bottomNav.viewTreeObserver.addOnGlobalLayoutListener {
            binding.navDivider.visibility = binding.bottomNav.visibility
        }
        navController.addOnDestinationChangedListener { _, destination, _ ->
            onTabRoot = destination.id in tabRoots
            binding.bottomNav.visibility = if (onTabRoot) View.VISIBLE else View.GONE
            binding.navDivider.visibility = binding.bottomNav.visibility
            androidx.core.view.ViewCompat.requestApplyInsets(binding.root)
        }
    }
}
