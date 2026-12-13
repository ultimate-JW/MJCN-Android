package com.ultimatejw.mjcn.ui.common

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout

/**
 * 로딩 스켈레톤(Figma C02)용 컨테이너. 자식으로 회색 막대(bg_skeleton_bar)들을 두면
 * 그 막대 위로만 밝은 띠가 왼쪽→오른쪽으로 지나간다 (SRC_ATOP 이라 배경에는 안 그려짐).
 * 보일 때만 애니메이션이 돌고, 시스템 애니메이션이 꺼져 있으면 정지된 회색 막대로 보인다.
 */
class ShimmerLayout @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    }
    private val shaderMatrix = Matrix()
    private var progress = 0f

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1300
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { progress = it.animatedValue as Float; invalidate() }
    }

    init { setWillNotDraw(false) }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val band = w * 0.5f
        paint.shader = LinearGradient(
            0f, 0f, band, 0f,
            intArrayOf(Color.TRANSPARENT, Color.argb(150, 255, 255, 255), Color.TRANSPARENT),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
        )
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (width == 0 || height == 0 || !animator.isRunning) {
            super.dispatchDraw(canvas); return
        }
        val save = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        super.dispatchDraw(canvas)
        val band = width * 0.5f
        shaderMatrix.setTranslate(-band + (width + band) * progress, 0f)
        paint.shader?.setLocalMatrix(shaderMatrix)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        canvas.restoreToCount(save)
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible && ValueAnimator.areAnimatorsEnabled()) { if (!animator.isStarted) animator.start() }
        else animator.cancel()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }
}

/**
 * 스켈레톤 ↔ 실제 내용 전환. 내용은 살짝 페이드인, 스켈레톤은 페이드아웃.
 * 같은 상태로 다시 불려도 애니메이션을 반복하지 않는다.
 */
fun toggleSkeleton(skeleton: View, content: View?, loading: Boolean) {
    if (loading) {
        skeleton.animate().cancel()
        skeleton.alpha = 1f
        skeleton.visibility = View.VISIBLE
        content?.visibility = View.INVISIBLE
        return
    }
    if (skeleton.visibility != View.VISIBLE) return
    skeleton.animate().alpha(0f).setDuration(150)
        .withEndAction { skeleton.visibility = View.GONE; skeleton.alpha = 1f }.start()
    content?.let {
        it.alpha = 0f
        it.visibility = View.VISIBLE
        it.animate().alpha(1f).setDuration(220).start()
    }
}
