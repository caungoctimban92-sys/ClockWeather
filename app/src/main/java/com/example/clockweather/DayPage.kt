package com.example.clockweather

import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Calendar

/** "Lịch Vạn Niên": tờ lịch ngày kiểu kính (khung xanh ngọc đặc + tờ giấy kem + tranh phong cảnh in trên kính). */
class DayPage(private val a: MainActivity) {
    /** true = tờ lịch dùng 10 khung ảnh thiết kế (CalSheet.kt); false = tờ lịch vẽ bằng code cũ. */
    private val USE_IMAGE_SHEET = true
    private val RED = Color.parseColor("#C0182A")
    private val GOLD = Color.parseColor("#ECC46E")
    private val BROWN = Color.parseColor("#6B2E26")
    private val SERIF = Typeface.create(Typeface.SERIF, Typeface.BOLD)
    private val SERIF_I = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
    private var pillCol = Color.parseColor("#0C4630")
    private val DOW = arrayOf("CHỦ NHẬT", "THỨ HAI", "THỨ BA", "THỨ TƯ", "THỨ NĂM", "THỨ SÁU", "THỨ BẢY")
    private val TERMS = arrayOf("Xuân phân", "Thanh minh", "Cốc vũ", "Lập hạ", "Tiểu mãn", "Mang chủng", "Hạ chí", "Tiểu thử",
        "Đại thử", "Lập thu", "Xử thử", "Bạch lộ", "Thu phân", "Hàn lộ", "Sương giáng", "Lập đông", "Tiểu tuyết", "Đại tuyết",
        "Đông chí", "Tiểu hàn", "Đại hàn", "Lập xuân", "Vũ thủy", "Kinh trập")

    private fun dp(v: Int) = (v * a.resources.displayMetrics.density).toInt()
    private fun dpf(v: Float) = v * a.resources.displayMetrics.density

    private fun termIdx(jdn: Int): Int {
        // lấy kinh độ mặt trời lúc hết ngày (0h hôm sau): ngày có giờ giao tiết chính là ngày tiết khí bắt đầu
        val d = ((LunarCalendar.sunDeg(jdn + 1) % 360.0) + 360.0) % 360.0
        return (d / 15).toInt().coerceIn(0, 23)
    }

    private fun glass(v: View, rad: Float, tint: Int) {
        val den = a.resources.displayMetrics.density
        v.background = LiquidGlassDrawable(den, rad, tint)
        v.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, o: Outline) {
                o.setRoundRect(0, 0, view.width, view.height, minOf(rad * den, minOf(view.width, view.height) / 2f)); o.alpha = 0.5f
            }
        }
        v.elevation = 6f * den
    }

    private fun emerald(v: View, rad: Float, cols: IntArray = intArrayOf(0xFF23916A.toInt(), 0xFF127553.toInt(), 0xFF0A4A34.toInt())) {
        val den = a.resources.displayMetrics.density
        v.background = EmeraldGlass(den, rad, cols)
        v.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, o: Outline) {
                o.setRoundRect(0, 0, view.width, view.height, rad * den); o.alpha = 0.6f
            }
        }
        v.elevation = 8f * den
    }

    private fun tv(text: String, size: Float, color: Int, tf: Typeface? = null, gravity: Int = Gravity.CENTER): TextView = TextView(a).apply {
        this.text = text; textSize = size; setTextColor(color); this.gravity = gravity
        if (tf != null) typeface = tf
    }

    private fun pill(text: String, size: Float): TextView = tv(text, size, Color.parseColor("#FFECBE"), Typeface.create("sans-serif", Typeface.BOLD)).apply {
        letterSpacing = 0.04f
        setPadding(dp(18), dp(6), dp(18), dp(6))
        background = GradientDrawable().apply {
            cornerRadius = dpf(40f); setColor(pillCol); setStroke(dp(2), GOLD)
        }
    }

    /** Hai khuyên bằng thủy tinh liquid glass: vòng bầu dục xỏ qua hai vòng đệm tròn ở trên và dưới đường nối. */
    private inner class Rings(c: Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
        private fun rr(cv: Canvas, cx: Float, top: Float, bot: Float, half: Float, inset: Float, off: Float = 0f) {
            cv.drawRoundRect(RectF(cx - half + inset + off, top + inset + off * 1.5f, cx + half - inset + off, bot - inset + off * 1.5f), half - inset, half - inset, p)
        }
        override fun onDraw(cv: Canvas) {
            val w = width.toFloat()
            val joint = dpf(50f)
            for (fx in floatArrayOf(0.17f, 0.83f)) {
                val cx = w * fx
                // hai vòng đệm tròn bằng kính
                for (cy in floatArrayOf(joint - dpf(29f), joint + dpf(31f))) {
                    val r = dpf(19f)
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = dpf(4f); p.color = Color.argb(55, 0, 20, 12)
                    cv.drawOval(RectF(cx - r + dpf(3f), cy - r + dpf(4f), cx + r + dpf(3f), cy + r + dpf(4f)), p)
                    p.strokeWidth = dpf(2.8f); p.color = Color.argb(205, 255, 255, 255)
                    cv.drawOval(RectF(cx - r, cy - r, cx + r, cy + r), p)
                    p.strokeWidth = dpf(2.1f); p.color = Color.argb(120, 255, 214, 130)
                    cv.drawOval(RectF(cx - r + dpf(2f), cy - r + dpf(2f), cx + r - dpf(2f), cy + r - dpf(2f)), p)
                    p.strokeWidth = dpf(1.6f); p.color = Color.WHITE
                    cv.drawArc(RectF(cx - r + dpf(1f), cy - r + dpf(1f), cx + r - dpf(1f), cy + r - dpf(1f)), 200f, 90f, false, p)
                }
                val top = joint - dpf(46f); val bot = joint + dpf(48f); val half = dpf(16f)
                // bóng đổ mềm
                val sw = floatArrayOf(15f, 12f, 8f); val sa = intArrayOf(26, 34, 44)
                for (k in 0..2) { p.strokeWidth = dpf(sw[k]); p.color = Color.argb(sa[k], 0, 14, 8); rr(cv, cx, top, bot, half, 0f, dpf(3.5f)) }
                // thân ống thủy tinh ĐẶC (không rỗng): chuyển màu ngang như hình trụ + viền sáng
                p.style = Paint.Style.FILL
                p.shader = LinearGradient(cx - half, 0f, cx + half, 0f, intArrayOf(0xFFFFEC9A.toInt(), 0xFFFFC840.toInt(), 0xFFB38A24.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
                cv.drawRoundRect(RectF(cx - half, top, cx + half, bot), half, half, p)
                p.shader = null; p.style = Paint.Style.STROKE
                p.strokeWidth = dpf(3.6f); p.color = Color.argb(190, 255, 250, 226); rr(cv, cx, top, bot, half, dpf(1.1f))
                p.strokeWidth = dpf(0.9f); p.color = Color.argb(100, 120, 70, 10); rr(cv, cx, top, bot, half, dpf(4f))
                // vệt sáng phản chiếu
                p.strokeWidth = dpf(2.1f); p.color = Color.argb(240, 255, 255, 255)
                cv.drawLine(cx - half + dpf(2f), top + dpf(18f), cx - half + dpf(2f), bot - dpf(24f), p)
                cv.drawArc(RectF(cx - half + dpf(2f), top + dpf(2f), cx + half - dpf(2f), top + dpf(28f)), 180f, 70f, false, p)
                p.strokeWidth = dpf(1.4f); p.color = Color.argb(150, 150, 235, 255)
                cv.drawLine(cx + half - dpf(2.2f), top + dpf(24f), cx + half - dpf(2.2f), bot - dpf(17f), p)
                p.strokeWidth = dpf(1.7f); p.color = Color.argb(170, 160, 240, 255)
                cv.drawArc(RectF(cx - half + dpf(2f), bot - dpf(28f), cx + half - dpf(2f), bot - dpf(2f)), 20f, 60f, false, p)
            }
        }
    }

    fun build(box: LinearLayout, y: Int, m: Int, d: Int) {
        box.removeAllViews()
        val c =Calendar.getInstance().apply { clear(); set(y, m - 1, d, 12, 0) }
        val l = LunarCalendar.convert(d, m, y)
        val info = DayInfo.of(d, m, y, l)
        val jdn = LunarCalendar.julian(d, m, y)
        val cur = termIdx(jdn)
        var nextTxt = ""
        run {
            val t = (c.clone() as Calendar)
            for (k in 1..20) {
                t.add(Calendar.DAY_OF_MONTH, 1)
                val j = LunarCalendar.julian(t.get(Calendar.DAY_OF_MONTH), t.get(Calendar.MONTH) + 1, t.get(Calendar.YEAR))
                val ti = termIdx(j)
                if (ti != cur) { nextTxt = "${TERMS[ti]}\nngày ${t.get(Calendar.DAY_OF_MONTH)}/${t.get(Calendar.MONTH) + 1}"; break }
            }
        }
        val hol = if (Prefs.b(a, "hol_on", true)) Holidays.list(d, m, y, l) else emptyList()

        val th = DayThemes.list[DayThemes.idx(jdn)]
        pillCol = th.pill
        if (USE_IMAGE_SHEET) {
            val yearCc = LunarCalendar.canChi(l.year)
            val data = SheetData(
                month = "THÁNG $m", year = "$y", yearCc = yearCc, word = th.word, day = "$d",
                slogan = if (hol.isNotEmpty()) hol[0] else th.slogan,
                dow = DOW[c.get(Calendar.DAY_OF_WEEK) - 1], headYear = "NĂM ${yearCc.uppercase()}",
                monthCc = info.monthCanChi, dayCc = info.dayCanChi,
                lunarDay = "${l.day}", lunarMonth = "THÁNG ${l.month}" + (if (l.leap) " NHUẬN" else ""),
                term = TERMS[cur], next = nextTxt, good = info.good)
            box.addView(CalSheetView(a, CalSheetView.pick(m, jdn), data).apply { layoutParams = LinearLayout.LayoutParams(-1, 0, 1f).apply { setMargins(dp(6), dp(4), dp(6), dp(6)) } })
            box.addView(tv("‹  vuốt để lật sang ngày khác  ›", 12f, Color.parseColor("#BFD7F0")).apply { setPadding(0, dp(6), 0, dp(4)) })
            return
        }
        // ----- khung chính -----
        val panel = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(4), dp(10), dp(12))
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        }
        emerald(panel, 28f, th.frame)
        panel.addView(tv("Vạn Sự Như Ý", 21f, Color.parseColor("#FFE8AA"), SERIF).apply { setPadding(0, dp(6), 0, dp(6)) })

        val page = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(12), dp(10), dp(22), dp(34))
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            background = PaperDrawable(a.resources.displayMetrics.density)
        }
        page.addView(pill("PHÚ QUÝ · VINH HOA", 12f))

        // THÁNG + năm
        val head = FrameLayout(a).apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) } }
        head.addView(tv("THÁNG $m", 17f, RED, SERIF), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        val yr = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
        yr.addView(tv("$y", 22f, RED, Typeface.create("sans-serif-black", Typeface.NORMAL), Gravity.END))
        yr.addView(tv(LunarCalendar.canChi(l.year), 12f, BROWN, SERIF, Gravity.END))
        head.addView(yr, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.TOP))
        page.addView(head)

        // tranh + số ngày
        val scene = FrameLayout(a).apply { layoutParams = LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(0) }; minimumHeight = dp(130) }
        scene.addView(SceneView(a, DayThemes.idx(jdn)), FrameLayout.LayoutParams(-1, -1))
        scene.addView(tv("DƯƠNG\nLỊCH", 10.5f, BROWN, Typeface.create("sans-serif", Typeface.BOLD), Gravity.CENTER),
            FrameLayout.LayoutParams(-2, -2, Gravity.START or Gravity.TOP).apply { topMargin = dp(8); marginStart = dp(4) })
        scene.addView(tv(th.word, 15f, Color.parseColor("#7A4A32"), SERIF_I, Gravity.CENTER),
            FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.TOP).apply { topMargin = dp(22); marginEnd = dp(8) })
        scene.addView(tv("$d", 104f, RED, Typeface.create("sans-serif-black", Typeface.NORMAL)).apply {
            includeFontPadding = false; setShadowLayer(dpf(6f), dpf(3f), dpf(3f), Color.parseColor("#66400000"))
        }, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER).apply { bottomMargin = dp(8) })
        page.addView(scene)

        page.addView(tv(if (hol.isNotEmpty()) hol[0] else th.slogan, 14f, BROWN, SERIF_I).apply { setPadding(0, dp(0), 0, dp(4)) })
        page.addView(pill(DOW[c.get(Calendar.DAY_OF_WEEK) - 1], 14f).apply { setPadding(dp(36), dp(5), dp(36), dp(5)) })

        // ba cột
        val cols = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) } }
        fun col(label: String, vararg views: View): LinearLayout = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            addView(pill(label, 10f).apply { setPadding(dp(8), dp(3), dp(8), dp(3)); maxLines = 1 })
            for (v in views) addView(v)
        }
        fun divider(): View = View(a).apply {
            setBackgroundColor(Color.parseColor("#E4C070")); layoutParams = LinearLayout.LayoutParams(dp(1), -1).apply { topMargin = dp(6); bottomMargin = dp(6) }
        }
        val brownB = Typeface.create("sans-serif", Typeface.BOLD)
        cols.addView(col("NĂM ${LunarCalendar.canChi(l.year).uppercase()}",
            tv("Tháng ${info.monthCanChi}", 12.5f, BROWN, brownB).apply { setPadding(0, dp(8), 0, 0) },
            tv("Ngày ${info.dayCanChi}", 12.5f, BROWN, brownB).apply { setPadding(0, dp(2), 0, dp(6)) },
            tv("Giữ tâm an\nĐón ngày lành", 12f, BROWN, SERIF_I)))
        cols.addView(divider())
        cols.addView(col("ÂM LỊCH",
            tv("${l.day}", 44f, RED, Typeface.create("sans-serif-black", Typeface.NORMAL)).apply { includeFontPadding = false; setPadding(0, dp(6), 0, dp(2)) },
            tv("THÁNG ${l.month}" + (if (l.leap) " NHUẬN" else ""), 13f, RED, brownB)))
        cols.addView(divider())
        cols.addView(col("TIẾT KHÍ",
            tv(TERMS[cur], 17f, RED, SERIF_I).apply { setPadding(0, dp(9), 0, dp(6)) },
            tv(nextTxt, 12f, BROWN, SERIF_I)))
        page.addView(cols)

        // hợp việc
        page.addView(GoodStrip(a, "Hợp việc: ${info.good}").apply {
            layoutParams = LinearLayout.LayoutParams(-1, dp(34)).apply { topMargin = dp(8); marginEnd = dp(44); gravity = Gravity.START }
        })
        panel.addView(page)
        box.addView(panel)

        box.addView(tv("‹  vuốt để lật sang ngày khác  ›", 12f, Color.parseColor("#BFD7F0")).apply { setPadding(0, dp(6), 0, dp(4)) })
    }
}

/** Kính xanh ngọc ĐẶC: thân xanh đậm + viền vát, vệt sáng, bóng đáy giống liquid glass (không trong suốt). */
class EmeraldGlass(private val density: Float, private val radiusDp: Float, private val cols: IntArray = intArrayOf(0xFF23916A.toInt(), 0xFF127553.toInt(), 0xFF0A4A34.toInt())) : android.graphics.drawable.Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val path = Path()
    private val webGlass by lazy { LiquidGlassDrawable(density, radiusDp, (cols.getOrElse(1) { cols[0] } and 0xFFFFFF) or 0x6A000000, -1) }
    private fun lin(x0: Float, y0: Float, x1: Float, y1: Float, cols: IntArray, pos: FloatArray? = null) =
        LinearGradient(x0, y0, x1, y1, cols, pos, Shader.TileMode.CLAMP)
    override fun draw(c: Canvas) {
        val b = bounds
        if (b.width() < 4 || b.height() < 4) return
        if (GlassStyle.webgl) { webGlass.callback = callback; webGlass.setBounds(b.left, b.top, b.right, b.bottom); webGlass.draw(c); return }
        val d = density; val w = b.width().toFloat(); val h = b.height().toFloat()
        val r = minOf(radiusDp * d, minOf(w, h) / 2f)
        rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        path.reset(); path.addRoundRect(rect, r, r, Path.Direction.CW)
        p.style = Paint.Style.FILL
        p.shader = lin(rect.left, rect.top, rect.right, rect.bottom, cols, floatArrayOf(0f, .45f, 1f))
        c.drawRoundRect(rect, r, r, p)
        c.save(); c.clipPath(path)
        // vệt phản chiếu chéo
        p.shader = lin(rect.left, rect.top, rect.left + w * 0.9f, rect.top + h * 0.9f, intArrayOf(0x00FFFFFF, 0x00FFFFFF, 0x34FFFFFF, 0x00FFFFFF), floatArrayOf(0f, .2f, .32f, .42f))
        c.drawRect(rect, p)
        // dải sáng phía trên
        val th = minOf(h * 0.30f, 90f * d)
        p.shader = lin(0f, rect.top, 0f, rect.top + th, intArrayOf(0x4CFFFFFF, 0x10FFFFFF, 0x00FFFFFF), floatArrayOf(0f, .6f, 1f))
        c.drawRect(rect.left, rect.top, rect.right, rect.top + th, p)
        // tối ở đáy (độ dày)
        p.shader = lin(0f, rect.bottom - h * 0.4f, 0f, rect.bottom, intArrayOf(0x00000000, 0x38000000))
        c.drawRect(rect.left, rect.bottom - h * 0.4f, rect.right, rect.bottom, p)
        c.restore()
        // gờ kính dày (liquid glass): sáng trên-trái, tối dưới-phải, viền khúc xạ xanh ở đáy
        p.style = Paint.Style.STROKE
        c.save(); c.clipPath(path)
        p.strokeWidth = 16f * d
        p.shader = lin(rect.left, rect.top, rect.right, rect.bottom, intArrayOf(0xCCFFFFFF.toInt(), 0x55CFFFF0, 0x00FFFFFF, 0x00000000, 0x7A001A10), floatArrayOf(0f, .18f, .4f, .62f, 1f))
        c.drawRoundRect(rect, r, r, p)
        p.strokeWidth = 7f * d
        p.shader = lin(rect.left, rect.bottom, rect.right, rect.top, intArrayOf(0x00000000, 0x00000000, 0x6600140C, 0x00000000), floatArrayOf(0f, .5f, .8f, 1f))
        val gi = 9f * d
        c.drawRoundRect(rect.left + gi, rect.top + gi, rect.right - gi, rect.bottom - gi, maxOf(r - gi, 2f), maxOf(r - gi, 2f), p)
        // bóng tối bên trong (tờ lịch như chìm vào kính)
        p.strokeWidth = 10f * d
        p.shader = lin(0f, rect.top, 0f, rect.top + 40f * d, intArrayOf(0x55001A10, 0x00001A10))
        c.drawRoundRect(rect.left + 14f * d, rect.top + 14f * d, rect.right - 14f * d, rect.bottom - 14f * d, maxOf(r - 14f * d, 2f), maxOf(r - 14f * d, 2f), p)
        c.restore()
        // vệt phản chiếu cong trên mép trên
        p.shader = lin(rect.left + w * 0.08f, 0f, rect.left + w * 0.75f, 0f, intArrayOf(0x00FFFFFF, 0xE6FFFFFF.toInt(), 0x00FFFFFF), floatArrayOf(0f, .35f, 1f))
        p.strokeWidth = 3.2f * d; p.strokeCap = Paint.Cap.ROUND
        c.drawLine(rect.left + r * 0.9f, rect.top + 3.2f * d, rect.right - r * 1.6f, rect.top + 3.2f * d, p)
        p.strokeCap = Paint.Cap.BUTT
        // viền vát
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f * d
        p.shader = lin(rect.left, rect.top, rect.right, rect.bottom, intArrayOf(0x90FFFFFF.toInt(), 0x20FFFFFF, 0x00FFFFFF, 0x50BFF3FF), floatArrayOf(0f, .35f, .65f, 1f))
        c.save(); c.clipPath(path); c.drawRoundRect(rect, r, r, p); c.restore()
        p.strokeWidth = 1.4f * d
        p.shader = lin(rect.left, rect.top, rect.right, rect.bottom, intArrayOf(0xF2FFFFFF.toInt(), 0x66FFFFFF, 0x4DFFFFFF, 0xA0BFF3FF.toInt()), floatArrayOf(0f, .4f, .65f, 1f))
        c.drawRoundRect(rect.left + .8f * d, rect.top + .8f * d, rect.right - .8f * d, rect.bottom - .8f * d, r, r, p)
        val k = 4f * d
        p.strokeWidth = 1.2f * d
        p.shader = lin(rect.left, rect.top, rect.right, rect.bottom, intArrayOf(0x66ECC46E, 0x22ECC46E, 0x22ECC46E, 0x66ECC46E), floatArrayOf(0f, .3f, .7f, 1f))
        c.drawRoundRect(rect.left + k, rect.top + k, rect.right - k, rect.bottom - k, maxOf(r - k, 2f), maxOf(r - k, 2f), p)
        // đường chạm nổi hai lớp (tối ngoài, sáng trong)
        p.shader = null; p.strokeWidth = 2f * d
        val e1 = 8f * d; val e2 = 10.5f * d
        p.color = 0x99000000.toInt(); c.drawRoundRect(rect.left + e1, rect.top + e1, rect.right - e1, rect.bottom - e1, maxOf(r - e1, 2f), maxOf(r - e1, 2f), p)
        p.color = 0x60FFFFFF; c.drawRoundRect(rect.left + e2, rect.top + e2, rect.right - e2, rect.bottom - e2, maxOf(r - e2, 2f), maxOf(r - e2, 2f), p)
        // nét vàng cong ở bốn góc
        p.color = 0xFFECC46E.toInt(); p.strokeWidth = 2.5f * d
        val k2 = 13f * d; val rr = 15f * d
        c.drawArc(RectF(rect.left + k2, rect.top + k2, rect.left + k2 + 2 * rr, rect.top + k2 + 2 * rr), 180f, 90f, false, p)
        c.drawArc(RectF(rect.right - k2 - 2 * rr, rect.top + k2, rect.right - k2, rect.top + k2 + 2 * rr), 270f, 90f, false, p)
        c.drawArc(RectF(rect.left + k2, rect.bottom - k2 - 2 * rr, rect.left + k2 + 2 * rr, rect.bottom - k2), 90f, 90f, false, p)
        c.drawArc(RectF(rect.right - k2 - 2 * rr, rect.bottom - k2 - 2 * rr, rect.right - k2, rect.bottom - k2), 0f, 90f, false, p)
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}

/** Tờ lịch: bóng đổ, ba lớp trang xếp chồng (độ dày) và góc giấy cuộn có đổ bóng. */
class PaperDrawable(private val den: Float) : android.graphics.drawable.Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val body = RectF()
    override fun draw(c: Canvas) {
        val b = bounds
        val right = b.right - 10f * den; val bottom = b.bottom - 12f * den
        body.set(b.left.toFloat(), b.top.toFloat(), right, bottom)
        val r = 26f * den
        p.style = Paint.Style.FILL
        // bóng
        p.color = Color.argb(70, 0, 20, 12)
        c.drawRoundRect(RectF(body.left + 2 * den, body.top + 8 * den, b.right.toFloat(), b.bottom.toFloat() + 2 * den), r, r, p)
        // các trang xếp chồng phía sau
        val sx = floatArrayOf(10f, 6.5f, 3f); val sy = floatArrayOf(12f, 8f, 4f)
        val sc = intArrayOf(0xFFD6C4A0.toInt(), 0xFFE4D4B2.toInt(), 0xFFF0E4C8.toInt())
        for (i in 0..2) {
            p.color = sc[i]
            c.drawRoundRect(RectF(body.left + 3f * den, body.top + 3f * den, body.right + sx[i] * den, body.bottom + sy[i] * den), r, r, p)
        }
        // tờ chính
        p.color = Color.parseColor("#F8EFDC"); c.drawRoundRect(body, r, r, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f * den; p.color = Color.parseColor("#E4C070")
        c.drawRoundRect(body, r, r, p)
        // lớp kính phủ: bóng gương, gờ vát sáng, khúc xạ cạnh
        val pp = Path().apply { addRoundRect(body, r, r, Path.Direction.CW) }
        c.save(); c.clipPath(pp)
        if (GlassStyle.webgl) {
            p.style = Paint.Style.FILL
            p.shader = LinearGradient(0f, body.top, 0f, body.top + body.height() * 0.22f, intArrayOf(0x38FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP)
            c.drawRect(body, p)
            p.shader = null
            c.restore()
            p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f * den
            p.shader = LinearGradient(body.left, body.top, body.right, body.bottom, intArrayOf(0xF0FFFFFF.toInt(), 0x66FFFFFF, 0x55FFFFFF, 0xB0FFFFFF.toInt()), floatArrayOf(0f, .4f, .65f, 1f), Shader.TileMode.CLAMP)
            c.drawRoundRect(RectF(body.left + .6f * den, body.top + .6f * den, body.right - .6f * den, body.bottom - .6f * den), r, r, p)
            p.shader = null
            drawCurl(c)
            return
        }
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, body.top, 0f, body.top + body.height() * 0.38f, intArrayOf(0x88FFFFFF.toInt(), 0x22FFFFFF, 0x00FFFFFF), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(body, p)
        p.shader = LinearGradient(body.left, body.top, body.left + body.width() * 0.9f, body.top + body.height() * 0.9f, intArrayOf(0x00FFFFFF, 0x00FFFFFF, 0x40FFFFFF, 0x00FFFFFF), floatArrayOf(0f, .22f, .34f, .46f), Shader.TileMode.CLAMP)
        c.drawRect(body, p)
        p.shader = LinearGradient(0f, body.bottom - body.height() * 0.3f, 0f, body.bottom, intArrayOf(0x00000000, 0x2E5A3A10), null, Shader.TileMode.CLAMP)
        c.drawRect(body, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 11f * den
        p.shader = LinearGradient(body.left, body.top, body.right, body.bottom, intArrayOf(0xFFFFFFFF.toInt(), 0x66FFFFFF, 0x00FFFFFF, 0x00000000, 0x55583A10), floatArrayOf(0f, .2f, .42f, .66f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(body, r, r, p)
        p.strokeWidth = 5f * den
        p.shader = LinearGradient(body.left, body.bottom, body.right, body.top, intArrayOf(0x00000000, 0x00000000, 0x55FFFFFF, 0x00FFFFFF), floatArrayOf(0f, .55f, .85f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(body.left + 6f * den, body.top + 6f * den, body.right - 6f * den, body.bottom - 6f * den), maxOf(r - 6f * den, 2f), maxOf(r - 6f * den, 2f), p)
        p.shader = null
        c.restore()
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * den
        p.shader = LinearGradient(body.left, body.top, body.right, body.bottom, intArrayOf(0xFFFFFFFF.toInt(), 0x99FFF3CC.toInt(), 0x66FFFFFF, 0xCCBFF3FF.toInt()), floatArrayOf(0f, .4f, .7f, 1f), Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(body.left + .8f * den, body.top + .8f * den, body.right - .8f * den, body.bottom - .8f * den), r, r, p)
        p.shader = null
        // vệt phản chiếu mép trên
        p.strokeWidth = 2.6f * den; p.strokeCap = Paint.Cap.ROUND
        p.shader = LinearGradient(body.left + 20f * den, 0f, body.right - 40f * den, 0f, intArrayOf(0x00FFFFFF, 0xFFFFFFFF.toInt(), 0x00FFFFFF), floatArrayOf(0f, .3f, 1f), Shader.TileMode.CLAMP)
        c.drawLine(body.left + r * 0.8f, body.top + 3.4f * den, body.right - r * 1.8f, body.top + 3.4f * den, p)
        p.shader = null; p.strokeCap = Paint.Cap.BUTT
        drawCurl(c)
    }

    private fun drawCurl(c: Canvas) {
        // góc giấy cuộn
        val cs = 46f * den
        val x1 = body.right - cs; val y1 = body.bottom - cs
        p.style = Paint.Style.FILL
        p.color = Color.argb(90, 0, 20, 12)
        val sh = Path().apply { moveTo(x1 - 2 * den, body.bottom); lineTo(body.right, y1 - 2 * den); lineTo(body.right, body.bottom); close() }
        c.drawPath(sh, p)
        p.color = Color.parseColor("#F4E9D0")
        val under = Path().apply { moveTo(x1, body.bottom); lineTo(body.right, y1); lineTo(body.right, body.bottom); close() }
        c.drawPath(under, p)
        p.shader = LinearGradient(x1, body.bottom, body.right, y1, intArrayOf(0xFFD9C79F.toInt(), 0xFFFFFAEB.toInt()), null, Shader.TileMode.CLAMP)
        val flap = Path().apply { moveTo(x1, body.bottom); lineTo(body.right, y1); lineTo(x1 + cs * 0.45f, y1 + cs * 0.45f); close() }
        c.drawPath(flap, p); p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f * den; p.color = Color.parseColor("#E4C070")
        c.drawLine(x1, body.bottom, body.right, y1, p)
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}


/** Dải "Hợp việc": tự vẽ nền bo tròn + một dòng chữ có dấu "…", không dùng TextView để tránh bị cuộn/cắt lề trái. */
class GoodStrip(c: android.content.Context, private val text: String) : View(c) {
    private val den = c.resources.displayMetrics.density
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.parseColor("#D8EFE1") }
    private val st = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = den; color = Color.parseColor("#A0CDB9") }
    private val tp = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1D3D33"); textSize = 12.5f * c.resources.displayMetrics.scaledDensity }
    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val r = minOf(16f * den, h / 2f)
        val rect = RectF(den * .5f, den * .5f, w - den * .5f, h - den * .5f)
        cv.drawRoundRect(rect, r, r, bg); cv.drawRoundRect(rect, r, r, st)
        val pad = 14f * den
        val t = android.text.TextUtils.ellipsize(text, tp, w - 2 * pad, android.text.TextUtils.TruncateAt.END).toString()
        val fm = tp.fontMetrics
        cv.drawText(t, pad, h / 2f - (fm.ascent + fm.descent) / 2f, tp)
    }
}
