package com.example.clockweather

import android.content.Context
import android.graphics.Canvas
import android.view.View
import kotlin.math.min

/**
 * Bản sao thu nhỏ của ô xem trước widget (vẽ lại chính View gốc), dùng cho thanh xem trước ghim trên cùng
 * khi cuộn trong phần Tùy chỉnh. Chỉ vẽ lại khi ô gốc đổi hoặc mỗi giây lúc đang hiện (để giờ nhảy phút).
 */
class PreviewMirror(ctx: Context) : View(ctx) {
    var src: View? = null; set(v) { field = v; invalidate() }

    private val tick = object : Runnable {
        override fun run() { if (isShown) { invalidate(); postDelayed(this, 1000) } }
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        removeCallbacks(tick); if (visibility == VISIBLE) post(tick)
    }

    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val s = src ?: return
        if (s.width <= 0 || s.height <= 0) return
        val k = min(width / s.width.toFloat(), height / s.height.toFloat())
        c.save()
        c.translate((width - s.width * k) / 2f, (height - s.height * k) / 2f)
        c.scale(k, k)
        try { s.draw(c) } catch (e: Throwable) { }
        c.restore()
    }
}
