package com.example.clockweather

import android.graphics.*
import android.graphics.drawable.Drawable

/**
 * Khung kính nhỏ cho từng dòng trong danh sách chọn (font, màu chữ):
 * thân kính mờ, viền cong 3D — sáng ở trên-trái, chìm ở dưới-phải, có vệt loá mảnh phía trên.
 */
open class GlassItemDrawable(private val d: Float, val selected: Boolean, private val radiusDp: Float = 14f, private val card: Boolean = false, private val rimOnly: Boolean = false) : Drawable() {
    private val tetP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tetS = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val tetR = RectF()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()

    private fun lin(x0: Float, y0: Float, x1: Float, y1: Float, cols: IntArray, pos: FloatArray) =
        LinearGradient(x0, y0, x1, y1, cols, pos, Shader.TileMode.CLAMP)

    override fun draw(c: Canvas) {
        if (Tet.on) {
            // giao diện Tết: thẻ kem viền chỉ (đang chọn: đỏ); lớp viền phủ thì bỏ
            if (!rimOnly) { val b = bounds; TetPainter.draw(c, b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(), d, radiusDp, if (selected) Tet.SURF_RED else Tet.SURF_CREAM, tetP, tetS, tetR) }
            return
        }
        val b = bounds
        if (b.width() < 4 || b.height() < 4) return
        r.set(b.left + 1f, b.top + 1f, b.right - 1f, b.bottom - 1f)
        val rad = minOf(radiusDp * d, r.height() / 2f)
        val path = Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }

        // thân kính: sáng nhẹ phía trên, trong dần xuống dưới (bỏ qua khi chỉ vẽ viền đè lên kính theo chủ đề)
        p.style = Paint.Style.FILL
        if (!rimOnly) {
        p.shader = lin(0f, r.top, 0f, r.bottom,
            if (selected) intArrayOf(0x55FFFFFF, 0x30FFFFFF, 0x24FFFFFF) else if (card) intArrayOf(0x38FFFFFF, 0x24FFFFFF, 0x1CFFFFFF) else intArrayOf(0x2EFFFFFF, 0x12FFFFFF, 0x0AFFFFFF),
            floatArrayOf(0f, .5f, 1f))
        c.drawPath(path, p)
        }

        c.save(); c.clipPath(path)
        // độ dày kính: dải sáng chạy vòng mép trong (sáng trên-trái)
        p.style = Paint.Style.STROKE; p.strokeWidth = 6f * d
        p.shader = lin(r.left, r.top, r.right, r.bottom, intArrayOf(0x40FFFFFF, 0x0CFFFFFF, 0x00FFFFFF, 0x1AFFFFFF), floatArrayOf(0f, .4f, .65f, 1f))
        c.drawRoundRect(r, rad, rad, p)
        // mặt cong khuất sáng ở đáy
        p.strokeWidth = 4f * d
        p.shader = lin(0f, r.top, 0f, r.bottom, intArrayOf(0x00000000, 0x00000000, 0x30000000), floatArrayOf(0f, .55f, 1f))
        c.drawRoundRect(r, rad, rad, p)
        // vệt loá ngang phía trên
        p.style = Paint.Style.FILL
        p.shader = lin(0f, r.top, 0f, r.top + r.height() * 0.45f, intArrayOf(0x22FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 1f))
        c.drawRect(r.left, r.top, r.right, r.top + r.height() * 0.45f, p)
        c.restore()

        // viền sáng mảnh: trên-trái sáng, giữa mờ, dưới-phải sáng lại nhẹ
        p.style = Paint.Style.STROKE; p.strokeWidth = (if (selected) 1.4f else 1.1f) * d
        p.shader = lin(r.left, r.top, r.right, r.bottom,
            if (selected) intArrayOf(0xFFFFFFFF.toInt(), 0x99FFFFFF.toInt(), 0x80FFFFFF.toInt(), 0xE6FFFFFF.toInt())
            else intArrayOf(0xCCFFFFFF.toInt(), 0x40FFFFFF, 0x30FFFFFF, 0x99FFFFFF.toInt()),
            floatArrayOf(0f, .4f, .65f, 1f))
        c.drawRoundRect(r, rad, rad, p)
        // điểm loá ở góc trên-trái
        p.shader = null; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = 1.8f * d
        p.color = if (selected) 0xF2FFFFFF.toInt() else 0xB3FFFFFF.toInt()
        c.drawArc(RectF(r.left + d, r.top + d, r.left + d + rad * 2, r.top + d + rad * 2), 195f, 60f, false, p)
        p.strokeCap = Paint.Cap.BUTT
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("x") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * Khung tùy chọn kiểu kính cong 2,5D, dùng thẳng trong XML (res/drawable/card_opt.xml):
 * <drawable class="com.example.clockweather.Card25DDrawable" />
 */
class Card25DDrawable : GlassItemDrawable(android.content.res.Resources.getSystem().displayMetrics.density, false, 16f, true)

/**
 * Kính theo kiểu giao diện đang chọn (Liquid Glass 3D / WebGL / Slab trong Cài đặt → Giao diện).
 * Dùng cho các mục mới: mục Cập nhật, hộp thoại Sự kiện mới, hộp thoại báo bản mới, khung tùy chọn.
 */
object ThemedGlass {
    /** Nền kính cho một view (thẻ, ô nhập, nút). tint = màu phủ thêm (0 = không), dùng để chữ dễ đọc hoặc làm nút chính. */
    fun apply(v: android.view.View, radiusDp: Float, tint: Int = 0, elevationDp: Float = 6f) {
        val d = v.resources.displayMetrics.density
        v.background = LiquidGlassDrawable(d, radiusDp, tint)
        v.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: android.view.View, o: Outline) {
                o.setRoundRect(0, 0, view.width, view.height, minOf(radiusDp * d, minOf(view.width, view.height) / 2f)); o.alpha = if (GlassStyle.clear) 0f else 0.5f
            }
        }
        v.elevation = if (Tet.on) 0f else elevationDp * d
    }

    /** Hộp thoại nổi: cửa sổ trong suốt, thân hộp thoại là kính theo kiểu đang chọn (phủ tối nhẹ để chữ rõ). */
    fun dialog(dlg: android.app.Dialog, card: android.view.View) {
        // kiểu Clear không có lớp kính mờ phía sau → phủ gần kín để không nhìn xuyên thấy nội dung bên dưới
        apply(card, 28f, if (GlassStyle.clear) 0xF0182448.toInt() else 0x8C0E1530.toInt(), 12f)
        dlg.window?.decorView?.viewTreeObserver?.addOnScrollChangedListener { GlassBackdrop.invalidateAll() }
        dlg.setOnShowListener { card.invalidate(); GlassBackdrop.invalidateAll(); if (Tet.on) dlg.window?.decorView?.let { Tet.watch(it) } }
    }
}

/**
 * Khung tùy chọn (card_opt) theo kiểu kính đang chọn + viền sáng cong 2,5D mảnh phủ lên trên.
 * Inflate từ XML nên tự lấy view chủ qua callback.
 */
class ThemedCardDrawable : Drawable() {
    private val d = android.content.res.Resources.getSystem().displayMetrics.density
    private val base = LiquidGlassDrawable(d, 16f, 0x14000A1E)
    private val rim = GlassItemDrawable(d, false, 16f, card = true, rimOnly = true)
    override fun draw(c: Canvas) {
        base.callback = callback; base.bounds = bounds; base.draw(c)
        rim.bounds = bounds; rim.draw(c)
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("x") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
