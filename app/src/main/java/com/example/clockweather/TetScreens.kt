package com.example.clockweather

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.tabs.TabLayout

/** Dựng các màn hình theo giao diện Tết 2027 (theo 5 ảnh mẫu): thanh chuyển trang, tiêu đề, khung, hình trang trí. */
object TetScreens {
    fun apply(a: MainActivity) {
        val d = a.resources.displayMetrics.density
        fun px(v: Float) = (v * d).toInt()
        fun <T : View> f(id: Int): T? = try { a.findViewById<T>(id) } catch (e: Throwable) { null }

        // thanh trạng thái đỏ, thanh điều hướng kem
        try {
            a.window.statusBarColor = Tet.STATUS
            a.window.navigationBarColor = Tet.NAV
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                a.window.decorView.systemUiVisibility = a.window.decorView.systemUiVisibility or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }
        } catch (e: Throwable) { }

        // thanh chuyển trang: 5 nút kem, nút đang chọn màu đỏ có dê
        f<TabLayout>(R.id.tabMain)?.let {
            Tet.setupTabs(a, it)
            Tet.deco(it, R.drawable.tet_tuyet_trai, 84f, 0f, 0f, -6f, 6f, ax = 0f, ay = 0.3f)
            Tet.deco(it, R.drawable.tet_tuyet_phai, 84f, 1f, 0f, 6f, 6f, ax = 1f, ay = 0.3f)
        }

        // ---------- Đồng hồ ----------
        try {
            val art = f<View>(R.id.artClock)
            val host = art?.parent as? LinearLayout
            if (art != null && host != null && art.parent !is FrameLayout) {
                val idx = host.indexOfChild(art)
                val lp = art.layoutParams as LinearLayout.LayoutParams
                host.removeView(art)
                val frame = FrameLayout(a).apply {
                    background = TetDrawable(d, 20f, Tet.SURF_CREAM)
                    setPadding(px(12f), px(24f), px(12f), px(14f))
                }
                frame.addView(art, FrameLayout.LayoutParams(-1, -2))
                val label = TextView(a).apply { text = "Xem trước (widget thật)" }
                host.addView(label, idx, LinearLayout.LayoutParams(-2, -2).apply { topMargin = px(6f) })
                Tet.labelHeader(label); label.textSize = 17f; label.setTextColor(Tet.BROWN)
                host.addView(frame, idx + 1, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = lp.bottomMargin; topMargin = 0 })
                // khung luôn theo đúng trạng thái hiện/ẩn của đồng hồ
                art.viewTreeObserver.addOnGlobalLayoutListener {
                    val v = if (art.visibility == View.GONE) View.GONE else View.VISIBLE
                    if (frame.visibility != v) { frame.visibility = v; label.visibility = v }
                }
                Tet.deco(label, R.drawable.tet_dao_nho, 34f, 0f, 0.5f, -6f, 0f)
                Tet.deco(label, R.drawable.tet_den_long_nho, 26f, 1f, 0.5f, 6f, 4f)
            }
        } catch (e: Throwable) { }
        f<View>(R.id.cardTools)?.let { qr ->
            Tet.deco(qr, R.drawable.tet_de_ngo, 74f, 0.86f, 0f, 0f, 10f, ay = 1f)
            Tet.deco(qr, R.drawable.tet_dao_nho, 40f, 0f, 0.02f, 2f, 0f)
            Tet.deco(qr, R.drawable.tet_den_long, 32f, 0f, 0.07f, -5f, 0f, ay = 0f)
            Tet.deco(qr, R.drawable.tet_phao_dai, 36f, 0.97f, 0.16f, 0f, 0f, ay = 0f)
            Tet.deco(qr, R.drawable.tet_dong_xu, 24f, 0.02f, 0.42f)
            Tet.deco(qr, R.drawable.tet_dong_xu, 24f, 0.985f, 0.55f)
        }

        // ---------- Lịch ----------
        f<View>(R.id.segCal)?.background = TetDrawable(d, 22f, Tet.SURF_YELLOW)
        f<View>(R.id.barCal)?.let { bar ->
            bar.background = null; bar.elevation = 0f
            f<TextView>(R.id.tvMonth)?.apply {
                setTextColor(Tet.CREAM); setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
                setShadowLayer(3f * d, 0f, 1f * d, 0x66500A00)
                try { androidx.core.widget.TextViewCompat.setAutoSizeTextTypeWithDefaults(this, androidx.core.widget.TextViewCompat.AUTO_SIZE_TEXT_TYPE_NONE) } catch (e: Throwable) { }
                textSize = 25f
            }
            for (id in intArrayOf(R.id.btnPrev, R.id.btnNext)) f<TextView>(id)?.apply { setTextColor(Tet.CREAM); textSize = 18f }
            // mũi tên sát hai bên tên tháng, đèn lồng + hoa mai ở hai đầu (theo ảnh mẫu)
            (bar as? LinearLayout)?.gravity = android.view.Gravity.CENTER
            f<TextView>(R.id.tvMonth)?.let { t -> (t.layoutParams as? LinearLayout.LayoutParams)?.let { it.width = LinearLayout.LayoutParams.WRAP_CONTENT; it.weight = 0f; t.layoutParams = it } }
            bar.minimumHeight = px(54f)
            Tet.deco(bar, R.drawable.tet_den_long_nho, 32f, 0.05f, 0.5f, 0f, 2f)
            Tet.deco(bar, R.drawable.tet_mai_nho, 30f, 0.14f, 0.55f)
            Tet.deco(bar, R.drawable.tet_mai_to, 28f, 0.86f, 0.55f)
            Tet.deco(bar, R.drawable.tet_den_long_nho, 32f, 0.95f, 0.5f, 0f, 2f)
        }
        f<View>(R.id.cardDay)?.let {
            it.setPadding(it.paddingLeft, it.paddingTop, px(72f), it.paddingBottom)   // chừa chỗ cho hình dê bên phải
            Tet.deco(it, R.drawable.tet_de_cuon_thu, 64f, 1f, 0.5f, -40f, 0f)
        }
        f<View>(R.id.boxMonth)?.let { Tet.deco(it, R.drawable.tet_dao_nho, 36f, 0.99f, 1f, 0f, 6f) }

        // ---------- Thời tiết ----------
        f<View>(R.id.hdrWeather)?.let { h ->
            Tet.deco(h, R.drawable.tet_canh_mai, 132f, 0f, 0f, -10f, -2f, ax = 0f, ay = 0f)
            Tet.deco(h, R.drawable.tet_dao_nho, 30f, 0.9f, 0.62f)
        }
        f<TextView>(R.id.tvWTemp)?.apply {
            // số nhiệt độ to, đậm, màu kem như ảnh mẫu
            setTypeface(Typeface.create("sans-serif", Typeface.BOLD)); setTextColor(Tet.CREAM); textSize = 86f
            setShadowLayer(6f * d, 0f, 3f * d, 0x77500A00)
        }
        f<TextView>(R.id.tvWNow)?.apply { textSize = 24f; setShadowLayer(3f * d, 0f, 1f * d, 0x66500A00) }
        f<TextView>(R.id.tvWCity)?.apply { textSize = 17f; setTypeface(Typeface.create("sans-serif", Typeface.BOLD)) }
        f<TextView>(R.id.tvWUpd)?.apply {
            background = GradientDrawable().apply { cornerRadius = 30f * d; setColor(0x55600A08); setStroke(px(1f), 0x55FFD9A0) }
            setPadding(px(12f), px(5f), px(12f), px(5f))
        }
        f<View>(R.id.btnRefresh2)?.let { Tet.deco(it, R.drawable.tet_den_long_nho, 22f, 0.97f, 0.15f, 4f, 0f) }
        f<View>(R.id.cardTrend)?.let { Tet.deco(it, R.drawable.tet_de_li_xi, 46f, 0.47f, 0f, 0f, 14f) }
        f<View>(R.id.llForecast)?.let { fc ->
            val p = fc.parent as? ViewGroup
            val title = p?.getChildAt(p.indexOfChild(fc) - 1) as? TextView
            if (title != null) Tet.deco(title, R.drawable.tet_mai_la, 36f, 1f, 0.5f, 22f, 0f)
        }

        // ---------- Widget ----------
        // ô xem trước widget nền trong suốt: lót nền màn hình chính kiểu cũ để chữ trắng của widget vẫn đọc được trên thẻ kem
        for (id in intArrayOf(R.id.comboPrev, R.id.wxcalPrev, R.id.mapvnPrev, R.id.monthPrevFull, R.id.monthPrevGrid, R.id.monthPrevDay, R.id.cdPrev, R.id.batPrev, R.id.sysPrev, R.id.robotPrev, R.id.rongPrev, R.id.photoPrev)) f<View>(id)?.let { v ->
            if (v.background == null) {
                v.background = a.getDrawable(Themes.bgs[2])
                v.outlineProvider = object : android.view.ViewOutlineProvider() {
                    override fun getOutline(view: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, view.width, view.height, 16f * d) }
                }
                v.clipToOutline = true
            }
        }
        val heads = intArrayOf(R.id.hdrClock, R.id.hdrQr, R.id.hdrArt, R.id.hdrCombo, R.id.hdrTet, R.id.hdrWxCal, R.id.hdrMapVn, R.id.hdrRong, R.id.hdrRobot, R.id.hdrPhoto, R.id.hdrMonthW, R.id.hdrBattery)
        for (id in heads) f<TextView>(id)?.let { Tet.bigHeader(it) }
        f<View>(R.id.hdrClock)?.let { Tet.deco(it, R.drawable.tet_de_ngo_nho, 40f, 1f, 0.45f, 26f, 0f) }
        f<View>(R.id.hdrArt)?.let { Tet.deco(it, R.drawable.tet_dao_nho, 32f, 1f, 0.5f, 22f, 0f) }
        f<View>(R.id.hdrCombo)?.let { Tet.deco(it, R.drawable.tet_mai_la, 32f, 1f, 0.5f, 22f, 0f) }
        f<View>(R.id.btnWidgetOpts)?.let { Tet.deco(it, R.drawable.tet_den_long_nho, 22f, 1f, 0.45f, 8f, 0f) }
        f<View>(R.id.btnArtOpts)?.let { Tet.deco(it, R.drawable.tet_mai_la, 28f, 1f, 0.5f, 12f, 0f) }

        // ---------- Cài đặt ----------
        f<View>(R.id.secPerms)?.let { perms ->
            val p = perms.parent as? ViewGroup
            val title = p?.getChildAt(p.indexOfChild(perms) - 1) as? TextView
            if (title != null) {
                Tet.labelHeader(title)
                perms.setPadding(perms.paddingLeft, perms.paddingTop + px(14f), perms.paddingRight, perms.paddingBottom)
                Tet.deco(title, R.drawable.tet_mai_la, 38f, 0f, 0.5f, -20f, 0f)
                Tet.deco(title, R.drawable.tet_mai_la, 38f, 1f, 0.5f, 20f, 0f, rot = 0f)
            }
        }

        Tet.watch(a.window.decorView)
    }
}
