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
        Tet.clearDeco(box)
        box.removeAllViews()
        val head = TextView(act).apply {
            text = "GIAO DIỆN"; setTextColor(0xFFB2EBF2.toInt()); textSize = 12f; setTypeface(null, Typeface.BOLD); letterSpacing = 0.12f
            setPadding(px(6), 0, 0, px(6))
        }
        box.addView(head, LinearLayout.LayoutParams(-2, -2))
        val outer = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(12), px(if (Tet.on) 28 else 12), px(12), px(4))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(16) }
        }
        Themes.applyGlass(outer)
        val cards = ArrayList<android.view.View>()
        cards += option(outer, 0, "Liquid Glass 3D", "Mặc định: kính dày, khối nổi, viền sáng rõ")
        cards += option(outer, 1, "Liquid Glass WebGL", "Kính trong, mép khúc xạ mỏng, viền sáng mảnh")
        cards += option(outer, 2, "Liquid Glass Slab", "Tấm kính trong, góc cong mượt, hai cạnh bên đen nổi khối")
        cards += option(outer, 3, "Liquid Glass Clear", "Trong suốt 100%, viền kính mảnh cong 3D")
        cards += option(outer, GlassStyle.TET, "Tết 2027", "Nền ca rô đỏ, thẻ kem viền chỉ, hoa mai, hoa đào, dê Đinh Mùi")
        box.addView(outer)
        if (Tet.on) {
            Tet.labelHeader(head)
            // trang trí theo ảnh mẫu: dê quàng khăn + hoa mai bên trái, đèn lồng + hoa đào bên phải tiêu đề
            Tet.deco(head, R.drawable.tet_de_khan, 62f, 0f, 0.5f, -30f, -4f)
            Tet.deco(head, R.drawable.tet_mai_nho, 40f, 0f, 0.62f, -70f, 2f)
            Tet.deco(head, R.drawable.tet_den_long, 46f, 1f, 0.55f, 22f, 2f)
            Tet.deco(head, R.drawable.tet_dao_nho, 40f, 1f, 0.6f, 60f, 4f)
            val side = intArrayOf(R.drawable.tet_phao, R.drawable.tet_den_long_nho, R.drawable.tet_banh_chung, R.drawable.tet_li_xi, R.drawable.tet_dong_xu)
            val sz = floatArrayOf(34f, 34f, 42f, 36f, 24f)
            cards.forEachIndexed { i, c -> Tet.deco(c, side[i], sz[i], 1f, 0.55f, 6f, 0f, rot = if (i == 3) 12f else 0f) }
            Tet.deco(cards[0], R.drawable.tet_dao_nho, 34f, 0f, 1f, -8f, 0f)
            Tet.deco(outer, R.drawable.tet_tuyet_trai, 96f, 0f, 0f, -4f, 0f, ax = 0f, ay = 0.4f)
            Tet.deco(outer, R.drawable.tet_tuyet_phai, 96f, 1f, 0f, 4f, 0f, ax = 1f, ay = 0.4f)
            Tet.deco(head, R.drawable.tet_bong_tuyet, 22f, 0f, 0.2f, -150f, 0f)
            Tet.deco(outer, R.drawable.tet_bong_tuyet, 22f, 0.02f, 1f, 0f, 22f)
            Tet.deco(outer, R.drawable.tet_bong_tuyet, 20f, 0.97f, 1f, 0f, 22f)
        }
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

    private fun option(box: LinearLayout, style: Int, title: String, desc: String): android.view.View {
        val selected = GlassStyle.mode == style
        val card = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(14), px(10), px(14), px(10))
            background = LiquidGlassDrawable(dp, 22f, if (selected) 0x442E93AA else 0, style)
            elevation = 4f * dp
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: android.view.View, o: android.graphics.Outline) {
                    o.setRoundRect(0, 0, view.width, view.height, minOf(22f * dp, minOf(view.width, view.height) / 2f)); o.alpha = if (style == 3) 0f else 0.5f
                }
            }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = px(8) }
        }
        val head = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(TextView(act).apply {
            text = title; setTextColor(Color.WHITE); textSize = 15f; setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        val pill = TextView(act).apply {
            text = if (selected) "✓ Đang dùng" else "Chọn"
            setTextColor(if (selected) 0xFF69F0AE.toInt() else 0xCCFFFFFF.toInt()); textSize = 12f; setTypeface(null, Typeface.BOLD)
        }
        head.addView(pill)
        if (Tet.on) {
            // giao diện Tết: nút "Chọn" kem, "✓ Đang dùng" đỏ chữ trắng (theo ảnh mẫu)
            pill.background = TetDrawable(dp, 18f, if (selected) Tet.SURF_RED else Tet.SURF_CREAM)
            pill.setTextColor(if (selected) Color.WHITE else Tet.BROWN); pill.textSize = 15f
            pill.setPadding(px(16), px(8), px(16), px(10))
            pill.gravity = Gravity.CENTER
            card.background = TetDrawable(dp, 18f, Tet.SURF_CREAM)
            card.setPadding(px(18), px(14), px(12), px(14))
        }
        card.addView(head)
        val descTv = TextView(act).apply {
            text = desc; setTextColor(0xCCFFFFFF.toInt()); textSize = 12f; setPadding(0, px(3), 0, 0)
        }
        if (Tet.on) {
            // chữ mô tả nằm dưới tên, bên trái nút (như ảnh mẫu)
            head.removeView(pill)
            val col = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
            val t = head.getChildAt(0)
            head.removeView(t)
            col.addView(t, LinearLayout.LayoutParams(-1, -2)); col.addView(descTv, LinearLayout.LayoutParams(-1, -2))
            (t as? TextView)?.textSize = 18f; descTv.textSize = 13.5f
            head.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
            head.addView(pill, LinearLayout.LayoutParams(-2, -2).apply { marginStart = px(8) })
        } else card.addView(descTv)
        card.setOnClickListener {
            if (!selected) {
                val wasTet = GlassStyle.mode == GlassStyle.TET
                GlassStyle.save(act, style)
                // đổi sang / bỏ giao diện Tết: dựng lại màn hình (nền, màu chữ, thanh chuyển trang khác hẳn)
                if (wasTet || style == GlassStyle.TET) { Prefs.sp(act).edit().putInt("open_tab", 4).apply(); act.recreate(); return@setOnClickListener }
                // cập nhật bóng đổ (kiểu Clear không đổ bóng)
                fun walk(v: android.view.View) { v.invalidateOutline(); if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i)) }
                walk(act.window.decorView)
                GlassBackdrop.invalidateAll(true)
                act.window.decorView.invalidate()
                refresh()
            }
        }
        box.addView(card)
        return card
    }
}
