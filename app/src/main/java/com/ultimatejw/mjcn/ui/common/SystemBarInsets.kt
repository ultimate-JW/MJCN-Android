package com.ultimatejw.mjcn.ui.common

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Android 15(targetSdk 35)부터 edge-to-edge 가 강제되어 상태바·내비바·키보드 영역을 직접 비워야 한다.
 * 액티비티 루트 한 곳에서 처리: 위 = 상태바, 아래 = 키보드 또는 (하단 탭이 없을 때) 내비바.
 * 하단 탭(BottomNavigationView)은 자체적으로 내비바 패딩을 넣는다. 키보드가 올라오면 하단 탭은 숨긴다.
 * insets 는 소비하지 않고 내려보내므로, 프래그먼트는 키보드 표시 여부만 감지하면 된다 (패딩 X).
 */
fun applySystemBarInsets(root: View, bottomNav: View? = null, showBottomNav: () -> Boolean = { false }) {
    ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
        val status = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
        val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
        val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
        val imeVisible = ime > nav
        val tabVisible = bottomNav != null && showBottomNav() && !imeVisible
        bottomNav?.visibility = if (tabVisible) View.VISIBLE else View.GONE
        val bottom = when {
            imeVisible -> ime
            tabVisible -> 0
            else -> nav
        }
        v.setPadding(0, status, 0, bottom)
        insets
    }
}
