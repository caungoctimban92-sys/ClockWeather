package com.example.clockweather

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.Drawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.tabs.TabLayout

/**
 * Giao diện "Tết 2027" (giao diện thứ 5 trong mục Giao diện): nền ca rô đỏ, thẻ kem viền chỉ khâu,
 * chữ nâu, nút đang chọn màu đỏ, hình dê Đinh Mùi, hoa mai, hoa đào, đèn lồng, pháo (cắt từ ảnh mẫu).
 * Chỉ đổi giao diện trong app, không đổi widget ngoài màn hình chính.
 */
object Tet {
    val on: Boolean get() = GlassStyle.mode == GlassStyle.TET

    const val SURF_PLAID = 0
    const val SURF_CREAM = 1
    const val SURF_RED = 2
    const val SURF_YELLOW = 3
    const val SURF_BAR = 4

    const val BROWN = 0xFF5A2416.toInt()
    const val BROWN2 = 0xFF7B4A33.toInt()
    const val RED_TXT = 0xFFA8291F.toInt()
    const val HEAD_TXT = 0xFF9C3A22.toInt()
    const val GOLD_TXT = 0xFFA86400.toInt()
    const val GREEN_TXT = 0xFF2E7D32.toInt()
    const val CREAM = 0xFFFFF4E0.toInt()
    const val CREAM_SOFT = 0xFFFFE3B8.toInt()
    const val STATUS = 0xFFA9282B.toInt()
    const val NAV = 0xFFF6E7C9.toInt()

    /** Màu chữ hợp với nền bên dưới (chữ sáng của giao diện kính → chữ nâu trên thẻ kem, chữ kem trên nền ca rô). */
    fun mapColor(c: Int, surf: Int): Int {
        val a = c ushr 24
        if (a < 0x30) return c
        val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
        val lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        if (lum < 0.55) return c   // chữ đã đậm sẵn (đỏ, nâu...) giữ nguyên
        val light = lum > 0.82 && maxOf(r, g, b) - minOf(r, g, b) < 60
        return when (surf) {
            SURF_CREAM, SURF_YELLOW, SURF_BAR -> when {
                light -> if (a >= 0xE0) BROWN else BROWN2
                b > r + 25 && g > r -> HEAD_TXT                 // xanh nhạt (tiêu đề phụ) → nâu đỏ
                r > 200 && g > 150 && b < 170 && r > b + 60 -> if (g > 200 && b > 120) BROWN2 else GOLD_TXT  // vàng → vàng đậm
                g > r + 20 && g > b -> GREEN_TXT
                r > 230 && g < 170 -> RED_TXT
                else -> BROWN2
            }
            SURF_PLAID -> when {
                light -> if (a >= 0xE0) CREAM else (a shl 24) or (CREAM and 0xFFFFFF)
                b > r + 25 && g > r -> CREAM_SOFT
                else -> c
            }
            else -> c
        }
    }

    // ---------------- tô lại màu chữ ----------------
    private val skipCache = HashMap<Int, Boolean>()

    /** Ô xem trước widget thật (RemoteViews) và đồng hồ nghệ thuật giữ nguyên màu của widget. */
    private fun skip(v: View): Boolean {
        val id = v.id
        if (id == View.NO_ID || id < 0x7f000000) return false
        return skipCache.getOrPut(id) {
            val n = try { v.resources.getResourceEntryName(id) } catch (e: Throwable) { "" }
            n.contains("review", true) || n == "artClock" || n == "trendView" || n.startsWith("flip")
        }
    }

    fun surfaceOf(bg: Drawable?): Int? = when (bg) {
        is TetDrawable -> bg.kind
        is LiquidGlassDrawable -> bg.tetKind()
        is ThemedCardDrawable -> if (on) SURF_CREAM else null
        is GlassItemDrawable -> if (on) (if (bg.selected) SURF_RED else SURF_CREAM) else null
        else -> null
    }

    /** Theo dõi một cây view: mỗi lần bố trí lại thì tô lại màu chữ mới thêm vào. */
    fun watch(root: View) {
        if (root.getTag(R.id.tet_watch) != null) return
        root.setTag(R.id.tet_watch, true)
        root.viewTreeObserver.addOnGlobalLayoutListener { if (on) recolor(root) }
        recolor(root)
    }

    fun recolor(root: View) { try { walk(root, surfaceOf(root.background) ?: SURF_PLAID) } catch (e: Throwable) { } }

    private fun walk(v: View, s0: Int) {
        if (v.visibility == View.GONE) return
        if (skip(v)) return
        if (v.getTag(R.id.tet_keep) != null) return
        val s = surfaceOf(v.background) ?: s0
        if (v is TextView) recolorText(v, s)
        else if (v is ImageView && s != SURF_PLAID && s != SURF_RED) {
            val t = v.imageTintList
            if (t != null) { val m = mapColor(t.defaultColor, s); if (m != t.defaultColor) v.imageTintList = ColorStateList.valueOf(m) }
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), s)
    }

    private fun recolorText(tv: TextView, s: Int) {
        if (s == SURF_RED) return
        val cur = tv.currentTextColor
        val m = mapColor(cur, s)
        if (m != cur) tv.setTextColor(m)
        if (s != SURF_PLAID && tv.shadowRadius > 0f) tv.setShadowLayer(0f, 0f, 0f, 0)
        val txt = tv.text
        if (txt is Spanned) {
            val spans = txt.getSpans(0, txt.length, ForegroundColorSpan::class.java)
            if (spans.any { mapColor(it.foregroundColor, s) != it.foregroundColor }) {
                val sb = SpannableStringBuilder(txt)
                for (sp in sb.getSpans(0, sb.length, ForegroundColorSpan::class.java)) {
                    val mc = mapColor(sp.foregroundColor, s)
                    if (mc != sp.foregroundColor) {
                        val st = sb.getSpanStart(sp); val en = sb.getSpanEnd(sp); val fl = sb.getSpanFlags(sp)
                        sb.removeSpan(sp); sb.setSpan(ForegroundColorSpan(mc), st, en, fl)
                    }
                }
                tv.text = sb
            }
        }
    }

    // ---------------- hình trang trí ----------------
    /**
     * Gắn một hình trang trí cạnh view [target], vẽ trên lớp phủ của view cha (cuộn theo nội dung).
     * (fx, fy) = điểm neo trên target (0..1), (ax, ay) = điểm của hình đặt vào chỗ neo (0..1, mặc định tâm hình), (dx, dy) = lệch thêm (dp). [w] = rộng hình (dp).
     */
    fun deco(target: View, res: Int, w: Float, fx: Float, fy: Float, dx: Float = 0f, dy: Float = 0f, key: String = "", rot: Float = 0f, ax: Float = 0.5f, ay: Float = 0.5f) {
        val parent = target.parent as? ViewGroup ?: return
        parent.setWillNotDraw(false)   // để lớp phủ (hình trang trí) luôn được vẽ, kể cả khi view cha không có nền
        val dr = try { target.context.getDrawable(res) } catch (e: Throwable) { null } ?: return
        val d = target.resources.displayMetrics.density
        val k = "deco:$key:$res:$fx:$fy"
        @Suppress("UNCHECKED_CAST")
        val map = (parent.getTag(R.id.tet_deco) as? HashMap<String, Drawable>) ?: HashMap<String, Drawable>().also { parent.setTag(R.id.tet_deco, it) }
        map.remove(k)?.let { parent.overlay.remove(it) }
        val holder = DecoDrawable(target, dr, rot)
        fun place() {
            val ww = w * d
            val hh = ww * dr.intrinsicHeight / dr.intrinsicWidth.coerceAtLeast(1)
            val cx = target.left + target.translationX + target.width * fx + dx * d
            val cy = target.top + target.translationY + target.height * fy + dy * d
            val l = cx - ww * ax; val t = cy - hh * ay
            holder.setBounds(l.toInt(), t.toInt(), (l + ww).toInt(), (t + hh).toInt())
            parent.invalidate()
        }
        target.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place() }
        place()
        parent.overlay.add(holder)
        map[k] = holder
    }

    /** Xóa hết hình trang trí đã gắn trên view cha (khi thẻ được dựng lại). */
    fun clearDeco(parent: ViewGroup) {
        @Suppress("UNCHECKED_CAST")
        val map = parent.getTag(R.id.tet_deco) as? HashMap<String, Drawable> ?: return
        for (dr in map.values) parent.overlay.remove(dr)
        map.clear()
    }

    private class DecoDrawable(val target: View, val inner: Drawable, val rot: Float) : Drawable() {
        override fun draw(c: Canvas) {
            if (target.visibility != View.VISIBLE || target.width == 0 || !target.isAttachedToWindow) return
            val b = bounds
            inner.setBounds(b)
            if (rot != 0f) { c.save(); c.rotate(rot, b.exactCenterX(), b.exactCenterY()); inner.draw(c); c.restore() } else inner.draw(c)
        }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(cf: ColorFilter?) {}
        @Deprecated("") override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    // ---------------- tiêu đề mục ----------------
    /** Tiêu đề kiểu nhãn kem chữ đỏ nằm đè lên mép trên của thẻ (GIAO DIỆN, QUYỀN ỨNG DỤNG). */
    fun labelHeader(tv: TextView) {
        val d = tv.resources.displayMetrics.density
        tv.background = TetDrawable(d, 16f, SURF_CREAM)
        tv.setTextColor(RED_TXT); tv.textSize = 20f; tv.letterSpacing = 0.02f
        tv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
        tv.gravity = Gravity.CENTER
        tv.setShadowLayer(0f, 0f, 0f, 0)
        tv.setPadding((28 * d).toInt(), (7 * d).toInt(), (28 * d).toInt(), (7 * d).toInt())
        tv.elevation = 3f * d
        (tv.layoutParams as? LinearLayout.LayoutParams)?.let {
            it.width = LinearLayout.LayoutParams.WRAP_CONTENT
            it.gravity = Gravity.CENTER_HORIZONTAL
            it.bottomMargin = (-16 * d).toInt(); it.marginStart = 0
            tv.layoutParams = it
        }
        tv.setTag(R.id.tet_keep, true)
    }

    /** Tiêu đề lớn chữ kem trên nền ca rô (Đồng hồ 3D Glass, Sơn Thủy Widget...). */
    fun bigHeader(tv: TextView) {
        val d = tv.resources.displayMetrics.density
        tv.setTextColor(CREAM); tv.textSize = 20f; tv.letterSpacing = 0f
        tv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
        tv.setShadowLayer(3f * d, 0f, 1f * d, 0x66500A00)
        (tv.layoutParams as? ViewGroup.MarginLayoutParams)?.let { it.bottomMargin = (8 * d).toInt(); tv.layoutParams = it }
    }

    // ---------------- thanh chuyển trang ----------------
    private val TAB_ICONS = intArrayOf(R.drawable.ic_nav_clock, R.drawable.ic_nav_cal, R.drawable.ic_nav_sun, R.drawable.ic_nav_widget, R.drawable.ic_nav_gear)
    private val TAB_GOATS = intArrayOf(R.drawable.tet_tab_dong_ho, R.drawable.tet_tab_lich, R.drawable.tet_tab_thoi_tiet, R.drawable.tet_tab_widget, R.drawable.tet_tab_cai_dat)
    /** Tỉ lệ (từ trên xuống) của mép trên nút đỏ trong mỗi hình dê, để đặt dê đúng chỗ. */
    private val TAB_SPLIT = floatArrayOf(0.49f, 0.46f, 0.43f, 0.43f, 0.93f)

    fun setupTabs(a: Activity, tl: TabLayout) {
        val d = a.resources.displayMetrics.density
        fun px(v: Float) = (v * d).toInt()
        tl.background = TetDrawable(d, 22f, SURF_BAR).apply { insetTop = 10f * d }
        tl.elevation = 0f
        tl.setSelectedTabIndicator(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        tl.setSelectedTabIndicatorColor(Color.TRANSPARENT)
        tl.tabRippleColor = null
        tl.setPadding(px(6f), px(18f), px(6f), px(6f))
        tl.clipToPadding = false; tl.clipChildren = false
        (tl.parent as? ViewGroup)?.clipChildren = false
        (tl.getChildAt(0) as? ViewGroup)?.let { it.clipChildren = false; it.clipToPadding = false }
        for (i in 0 until tl.tabCount) {
            val tab = tl.getTabAt(i) ?: continue
            val name = tab.text?.toString() ?: ""
            val cell = FrameLayout(a).apply { clipChildren = false; clipToPadding = false }
            val bg = View(a).apply { tag = "bg" }
            cell.addView(bg, FrameLayout.LayoutParams(-1, px(62f)).apply { gravity = Gravity.BOTTOM })
            val icon = ImageView(a).apply {
                tag = "icon"; setImageResource(TAB_ICONS[i]); scaleType = ImageView.ScaleType.FIT_CENTER
            }
            cell.addView(icon, FrameLayout.LayoutParams(px(26f), px(26f)).apply { gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP; topMargin = px(9f) })
            val goat = ImageView(a).apply {
                tag = "goat"; setImageResource(TAB_GOATS[i]); scaleType = ImageView.ScaleType.FIT_XY; visibility = View.GONE
            }
            cell.addView(goat, FrameLayout.LayoutParams(0, 0).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL })
            val label = TextView(a).apply {
                tag = "label"; text = name; textSize = 13f; gravity = Gravity.CENTER; maxLines = 1
                setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            }
            cell.addView(label, FrameLayout.LayoutParams(-1, -2).apply { gravity = Gravity.BOTTOM; bottomMargin = px(7f) })
            cell.setTag(R.id.tet_keep, true)
            cell.addOnLayoutChangeListener { v, l, t, r, b, _, _, _, _ -> placeGoat(v as FrameLayout, i, r - l, d) }
            tab.customView = cell
            tab.view.clipChildren = false; tab.view.clipToPadding = false
            tab.view.setPadding(px(3f), 0, px(3f), 0)
            tab.view.background = null
        }
        tl.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) = paintTabs(tl, d)
            override fun onTabUnselected(tab: TabLayout.Tab) = paintTabs(tl, d)
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })
        paintTabs(tl, d)
    }

    private fun placeGoat(cell: FrameLayout, i: Int, w: Int, d: Float) {
        val goat = cell.findViewWithTag<ImageView>("goat") ?: return
        val dr = goat.drawable ?: return
        val gw = (w - 10 * d).toInt().coerceAtLeast(1)
        val gh = gw * dr.intrinsicHeight / dr.intrinsicWidth.coerceAtLeast(1)
        val lp = goat.layoutParams as FrameLayout.LayoutParams
        // mép trên nút đỏ (ô nền cao 62dp, nằm sát đáy ô) trùng với mép trên nút đỏ trong hình
        val pillTop = cell.height - 62 * d
        val top = (pillTop + 3 * d - gh * TAB_SPLIT[i]).toInt()
        if (lp.width != gw || lp.height != gh || lp.topMargin != top) {
            lp.width = gw; lp.height = gh; lp.topMargin = top
            cell.post { goat.layoutParams = lp }
        }
    }

    private fun paintTabs(tl: TabLayout, d: Float) {
        for (i in 0 until tl.tabCount) {
            val cell = tl.getTabAt(i)?.customView as? FrameLayout ?: continue
            val sel = i == tl.selectedTabPosition
            cell.findViewWithTag<View>("bg")?.background = TetDrawable(d, 16f, if (sel) SURF_RED else SURF_CREAM)
            val icon = cell.findViewWithTag<ImageView>("icon")
            val goat = cell.findViewWithTag<ImageView>("goat")
            val label = cell.findViewWithTag<TextView>("label")
            label?.setTextColor(if (sel) Color.WHITE else BROWN)
            goat?.visibility = if (sel) View.VISIBLE else View.GONE
            if (i == 4) {   // Cài đặt: dê ngó lên trên nút, bánh răng vẫn hiện (màu vàng)
                icon?.visibility = View.VISIBLE
                icon?.imageTintList = ColorStateList.valueOf(if (sel) 0xFFF6C54A.toInt() else BROWN2)
            } else {
                icon?.visibility = if (sel) View.INVISIBLE else View.VISIBLE
                icon?.imageTintList = ColorStateList.valueOf(BROWN2)
            }
        }
    }
}

/**
 * Nền thẻ kiểu Tết: viền vàng kem nổi, thân kem (hoặc đỏ / vàng khi đang chọn), đường chỉ khâu đứt nét bên trong,
 * bóng đổ nhẹ phía dưới. Vẽ tay bằng Canvas nên chạy được trên mọi máy.
 */
class TetDrawable(private val density: Float, private val radiusDp: Float, val kind: Int) : Drawable() {
    var insetTop = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val st = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val r = RectF()

    override fun draw(c: Canvas) {
        val b = bounds
        if (b.width() < 4 || b.height() < 4) return
        TetPainter.draw(c, b.left.toFloat(), b.top + insetTop, b.right.toFloat(), b.bottom.toFloat(), density, radiusDp, kind, p, st, r)
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

object TetPainter {
    fun draw(c: Canvas, l: Float, t: Float, rr: Float, bb: Float, d: Float, radiusDp: Float, kind: Int, p: Paint, st: Paint, r: RectF) {
        val w = rr - l; val h = bb - t
        val small = h < 72f * d
        val sh = (if (small) 2f else 3f) * d                // bóng đổ
        val rad = minOf((if (small) minOf(radiusDp, 18f) else minOf(radiusDp, 20f)) * d, (h - sh) / 2f, w / 2f)
        val top = t; val bot = bb - sh
        // bóng
        p.shader = null; p.style = Paint.Style.FILL
        p.color = if (kind == Tet.SURF_RED) 0x55601008 else 0x40701A08
        r.set(l + 1f * d, top + sh, rr - 1f * d, bb); c.drawRoundRect(r, rad, rad, p)
        // viền ngoài (vàng kem / vàng đậm). Đặt lại độ đục: màu bóng ở trên làm gradient bị mờ theo.
        p.color = Color.BLACK
        r.set(l, top, rr, bot)
        p.shader = when (kind) {
            Tet.SURF_RED -> LinearGradient(0f, top, 0f, bot, 0xFFF9D98A.toInt(), 0xFFE0A548.toInt(), Shader.TileMode.CLAMP)
            Tet.SURF_YELLOW -> LinearGradient(0f, top, 0f, bot, 0xFFF4C25A.toInt(), 0xFFD99A30.toInt(), Shader.TileMode.CLAMP)
            else -> LinearGradient(0f, top, 0f, bot, 0xFFF7E2B6.toInt(), 0xFFDDB173.toInt(), Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(r, rad, rad, p)
        // thân
        val rim = (if (small) 2.2f else 3f) * d
        r.set(l + rim, top + rim, rr - rim, bot - rim)
        val ir = (rad - rim).coerceAtLeast(1f)
        p.shader = when (kind) {
            Tet.SURF_RED -> LinearGradient(0f, r.top, 0f, r.bottom, 0xFFE4573F.toInt(), 0xFFC22F27.toInt(), Shader.TileMode.CLAMP)
            Tet.SURF_YELLOW -> LinearGradient(0f, r.top, 0f, r.bottom, 0xFFFFEBB0.toInt(), 0xFFF9D47A.toInt(), Shader.TileMode.CLAMP)
            Tet.SURF_BAR -> LinearGradient(0f, r.top, 0f, r.bottom, 0xFFFDF4E3.toInt(), 0xFFF3E3C4.toInt(), Shader.TileMode.CLAMP)
            else -> LinearGradient(0f, r.top, 0f, r.bottom, 0xFFFFF9EE.toInt(), 0xFFF8EBD3.toInt(), Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(r, ir, ir, p)
        p.shader = null
        // ánh sáng mép trên
        st.shader = null; st.strokeWidth = 1.2f * d; st.pathEffect = null
        st.color = if (kind == Tet.SURF_RED) 0x66FFD7B0 else 0xAAFFFFFF.toInt()
        r.set(l + rim + 1.2f * d, top + rim + 1.2f * d, rr - rim - 1.2f * d, bot - rim - 1.2f * d)
        c.save(); c.clipRect(l, top, rr, top + rim + ir); c.drawRoundRect(r, ir, ir, st); c.restore()
        // đường chỉ khâu
        val ins = (if (small) 4.5f else 7f) * d
        r.set(l + ins, top + ins, rr - ins, bot - ins)
        if (r.width() > 8f * d && r.height() > 8f * d) {
            val sr = (rad - ins).coerceAtLeast(2f * d)
            st.strokeWidth = (if (small) 1.1f else 1.4f) * d
            st.strokeCap = Paint.Cap.ROUND
            st.color = when (kind) {
                Tet.SURF_RED -> 0xCCF6CD8E.toInt()
                Tet.SURF_YELLOW -> 0xCCC98A2E.toInt()
                else -> 0xCCD7A46C.toInt()
            }
            st.pathEffect = DashPathEffect(floatArrayOf((if (small) 4f else 6f) * d, (if (small) 3f else 4f) * d), 0f)
            c.drawRoundRect(r, sr, sr, st)
            st.pathEffect = null
        }
    }
}
