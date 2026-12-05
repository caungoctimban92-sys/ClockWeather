package com.example.clockweather

import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

/** Mục "Giao diện": chọn kiểu kính. Mỗi thẻ được vẽ đúng bằng kiểu kính mà nó đại diện nên xem được ngay. */
class StylePane(private val act: MainActivity) {
    private val dp = act.resources.displayMetrics.density
    private fun px(v: Int) = (v * dp).toInt()

    fun refresh() {
        val box = act.findViewById<LinearLayout>(R.id.llStyle) ?: return
        box.removeAllViews()
        box.addView(TextView(act).apply {
            text = "GIAO DIỆN · KIỂU KÍNH"; setTextColor(0xFFB2EBF2.toInt()); textSize = 12f; setTypeface(null, Typeface.BOLD); letterSpacing = 0.12f
            setPadding(px(6), 0, 0, px(8))
        })
        option(box, 0, "Liquid Glass 3D", "Giao diện hiện tại: kính dày, khối nổi, viền sáng rõ.")
        option(box, 1, "Liquid Glass WebGL", "Kính trong, mép khúc xạ mỏng, tán sắc nhẹ, viền sáng mảnh. Android 13 trở lên có khúc xạ thật; máy cũ dùng bản vẽ gần giống.")
    }

    private fun option(box: LinearLayout, style: Int, title: String, desc: String) {
        val selected = (if (GlassStyle.webgl) 1 else 0) == style
        val card = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(18), px(18), px(18), px(18))
            background = LiquidGlassDrawable(dp, 30f, if (selected) 0x442E93AA else 0, style)
            elevation = 8f * dp
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: android.view.View, o: android.graphics.Outline) {
                    o.setRoundRect(0, 0, view.width, view.height, minOf(30f * dp, minOf(view.width, view.height) / 2f)); o.alpha = 0.5f
                }
            }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(12) }
        }
        val head = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(TextView(act).apply {
            text = title; setTextColor(Color.WHITE); textSize = 18f; setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        head.addView(TextView(act).apply {
            text = if (selected) "✓ Đang dùng" else "Chọn"
            setTextColor(if (selected) 0xFF69F0AE.toInt() else 0xCCFFFFFF.toInt()); textSize = 13f; setTypeface(null, Typeface.BOLD)
        })
        card.addView(head)
        card.addView(TextView(act).apply {
            text = desc; setTextColor(0xCCFFFFFF.toInt()); textSize = 13f; setPadding(0, px(8), 0, 0)
        })
        card.setOnClickListener {
            if (!selected) {
                GlassStyle.save(act, style == 1)
                GlassBackdrop.invalidateAll()
                act.window.decorView.invalidate()
                refresh()
            }
        }
        box.addView(card)
    }
}
