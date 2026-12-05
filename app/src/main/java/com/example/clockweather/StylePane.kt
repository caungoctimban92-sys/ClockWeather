package com.example.clockweather

import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

/** Mục "Giao diện": chọn kiểu kính. Mỗi thẻ được vẽ đúng bằng kiểu kính mà nó đại diện nên xem được ngay. */
class StylePane(private val act: MainActivity) {
    private val dp = act.resources.displayMetrics.density
    private fun px(v: Int) = (v * dp).toInt()

    fun refresh() {
        val box = act.findViewById<LinearLayout>(R.id.llStyle) ?: return
        box.removeAllViews()
        box.addView(TextView(act).apply {
            text = "GIAO DIỆN"; setTextColor(0xFFB2EBF2.toInt()); textSize = 12f; setTypeface(null, Typeface.BOLD); letterSpacing = 0.12f
            setPadding(px(6), 0, 0, px(6))
        })
        val outer = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(12), px(12), px(12), px(4))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(16) }
        }
        Themes.applyGlass(outer)
        option(outer, 0, "Liquid Glass 3D", "Mặc định: kính dày, khối nổi, viền sáng rõ")
        option(outer, 1, "Liquid Glass WebGL", "Kính trong, mép khúc xạ mỏng, viền sáng mảnh")
        option(outer, 2, "Liquid Glass Slab", "Tấm kính trong, góc cong mượt, hai cạnh bên đen nổi khối")
        box.addView(outer)

        box.addView(TextView(act).apply {
            text = "KIỂU ĐỒNG HỒ"; setTextColor(0xFFB2EBF2.toInt()); textSize = 12f; setTypeface(null, Typeface.BOLD); letterSpacing = 0.12f
            setPadding(px(6), 0, 0, px(6))
        })
        val clk = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(12), px(12), px(12), px(4))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(16) }
        }
        Themes.applyGlass(clk)
        clockOption(clk, 1, "Đồng hồ nghệ thuật", "Mặt trăng, núi mực, kim chạy thật (mặc định)")
        clockOption(clk, 0, "Thẻ số lật", "Hai thẻ giờ và phút kiểu cũ, có giây bên dưới")
        clk.addView(toggleRow("Giờ điện tử trên dải lụa", "art_dig", true))
        clk.addView(toggleRow("Hiện số giây", "art_dig_sec", true))
        box.addView(clk)
    }

    private fun toggleRow(title: String, key: String, def: Boolean): LinearLayout {
        val row = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(px(14), px(6), px(14), px(10))
        }
        row.addView(TextView(act).apply {
            text = title; setTextColor(Color.WHITE); textSize = 14f
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        row.addView(Switch(act).apply {
            isChecked = Prefs.b(act, key, def)
            setOnCheckedChangeListener { _, v -> Prefs.sp(act).edit().putBoolean(key, v).apply(); act.updateClockStyle() }
        })
        return row
    }

    private fun clockOption(box: LinearLayout, value: Int, title: String, desc: String) {
        val selected = Prefs.i(act, "clock_style", 1) == value
        val card = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(14), px(10), px(14), px(10))
            background = LiquidGlassDrawable(dp, 22f, if (selected) 0x442E93AA else 0, -1)
            elevation = 4f * dp
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(8) }
        }
        val head = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(TextView(act).apply {
            text = title; setTextColor(Color.WHITE); textSize = 15f; setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        head.addView(TextView(act).apply {
            text = if (selected) "✓ Đang dùng" else "Chọn"
            setTextColor(if (selected) 0xFF69F0AE.toInt() else 0xCCFFFFFF.toInt()); textSize = 12f; setTypeface(null, Typeface.BOLD)
        })
        card.addView(head)
        card.addView(TextView(act).apply {
            text = desc; setTextColor(0xCCFFFFFF.toInt()); textSize = 12f; setPadding(0, px(3), 0, 0)
        })
        card.setOnClickListener {
            if (!selected) {
                Prefs.sp(act).edit().putInt("clock_style", value).apply()
                act.updateClockStyle()
                refresh()
            }
        }
        box.addView(card)
    }

    private fun option(box: LinearLayout, style: Int, title: String, desc: String) {
        val selected = GlassStyle.mode == style
        val card = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(14), px(10), px(14), px(10))
            background = LiquidGlassDrawable(dp, 22f, if (selected) 0x442E93AA else 0, style)
            elevation = 4f * dp
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: android.view.View, o: android.graphics.Outline) {
                    o.setRoundRect(0, 0, view.width, view.height, minOf(22f * dp, minOf(view.width, view.height) / 2f)); o.alpha = 0.5f
                }
            }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(8) }
        }
        val head = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(TextView(act).apply {
            text = title; setTextColor(Color.WHITE); textSize = 15f; setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        head.addView(TextView(act).apply {
            text = if (selected) "✓ Đang dùng" else "Chọn"
            setTextColor(if (selected) 0xFF69F0AE.toInt() else 0xCCFFFFFF.toInt()); textSize = 12f; setTypeface(null, Typeface.BOLD)
        })
        card.addView(head)
        card.addView(TextView(act).apply {
            text = desc; setTextColor(0xCCFFFFFF.toInt()); textSize = 12f; setPadding(0, px(3), 0, 0)
        })
        card.setOnClickListener {
            if (!selected) {
                GlassStyle.save(act, style)
                GlassBackdrop.invalidateAll()
                act.window.decorView.invalidate()
                refresh()
            }
        }
        box.addView(card)
    }
}
