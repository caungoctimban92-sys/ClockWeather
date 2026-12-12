package com.example.clockweather

import android.content.Context
import android.widget.FrameLayout

/** Khung luôn vuông (cao = rộng) — dùng cho lưới ảnh thu nhỏ. */
class SquareFrame(c: Context) : FrameLayout(c) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = super.onMeasure(widthMeasureSpec, widthMeasureSpec)
}
