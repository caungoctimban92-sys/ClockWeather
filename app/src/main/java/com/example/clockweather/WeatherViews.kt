package com.example.clockweather

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View

/** Biểu đồ nhiệt độ 24 giờ: đường cong mượt, điểm cao nhất / thấp nhất, cột xác suất mưa, mốc giờ. */
class TrendView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    private var temps: List<Float> = emptyList()
    private var pops: List<Int> = emptyList()
    private var labels: List<String> = emptyList()
    private val d = resources.displayMetrics.density
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f * d; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 12f * d; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99FFFFFF.toInt(); textSize = 10.5f * d; textAlign = Paint.Align.CENTER }
    private val fade = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x6629B6F6 }
    private val axis = Paint(Paint.ANTI_ALIAS_FLAG)

    fun setData(t: List<Float>, p: List<Int>, l: List<String>) { temps = t; pops = p; labels = l; invalidate() }

    override fun onDraw(c: Canvas) {
        val n = temps.size
        if (n < 2) return
        val tet = Tet.on
        dot.color = if (tet) 0xFFFFF3D6.toInt() else Color.WHITE
        txt.color = if (tet) Tet.BROWN2 else Color.WHITE
        small.color = if (tet) Tet.BROWN2 else 0x99FFFFFF.toInt()
        val w = width.toFloat(); val h = height.toFloat()
        val padX = 20f * d; val top = 24f * d; val bottom = 36f * d
        val plotH = h - top - bottom - 6f * d
        val mn = temps.min(); val mx = temps.max()
        val span = if (mx - mn < 1f) 1f else mx - mn
        fun x(i: Int) = padX + (w - 2 * padX) * i / (n - 1)
        fun y(i: Int) = top + plotH * (1f - (temps[i] - mn) / span)

        // cột xác suất mưa ở đáy
        val bw = (w - 2 * padX) / n * 0.5f
        for (i in 0 until n) {
            val p = pops.getOrNull(i) ?: -1
            if (p > 0) c.drawRoundRect(x(i) - bw / 2, h - bottom - p / 100f * 18f * d, x(i) + bw / 2, h - bottom, 2f * d, 2f * d, bar)
        }
        // đường cong mượt (Catmull-Rom -> Bezier)
        val path = Path(); path.moveTo(x(0), y(0))
        for (i in 0 until n - 1) {
            val p0 = if (i == 0) 0 else i - 1; val p3 = if (i + 2 >= n) n - 1 else i + 2
            val c1x = x(i) + (x(i + 1) - x(p0)) / 6f; val c1y = y(i) + (y(i + 1) - y(p0)) / 6f
            val c2x = x(i + 1) - (x(p3) - x(i)) / 6f; val c2y = y(i + 1) - (y(p3) - y(i)) / 6f
            path.cubicTo(c1x, c1y, c2x, c2y, x(i + 1), y(i + 1))
        }
        val area = Path(path); area.lineTo(x(n - 1), h - bottom); area.lineTo(x(0), h - bottom); area.close()
        fill.shader = LinearGradient(0f, top, 0f, h - bottom, if (tet) 0x66F2B783 else 0x4D81D4FA, 0x00000000, Shader.TileMode.CLAMP)
        val lyr = c.saveLayer(0f, 0f, w, h, null)
        c.drawPath(area, fill)
        fade.shader = LinearGradient(x(0), 0f, x(n - 1), 0f, intArrayOf(0x00000000, 0xFF000000.toInt(), 0xFF000000.toInt(), 0x00000000), floatArrayOf(0f, .1f, .9f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, fade)
        c.restoreToCount(lyr)
        if (tet) {
            // đường cong kem viền nâu nhạt + trục kẻ (theo ảnh mẫu)
            axis.color = 0x66B07A50; axis.strokeWidth = 1.2f * d
            c.drawLine(padX - 6f * d, top - 6f * d, padX - 6f * d, h - bottom, axis); c.drawLine(padX - 6f * d, h - bottom, w - padX + 6f * d, h - bottom, axis)
            line.shader = null; line.color = 0xFFE3C29A.toInt(); line.strokeWidth = 6f * d; c.drawPath(path, line)
            line.color = 0xFFFDF3E1.toInt(); line.strokeWidth = 3f * d; c.drawPath(path, line)
            line.strokeWidth = 2.5f * d
        } else {
            line.shader = LinearGradient(0f, 0f, w, 0f, intArrayOf(0xFFB3E5FC.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFE082.toInt()), null, Shader.TileMode.CLAMP)
            c.drawPath(path, line)
        }

        // điểm cao nhất / thấp nhất
        val iMax = temps.indexOf(mx); val iMin = temps.indexOf(mn)
        val dr = if (tet) 5.5f * d else 3.5f * d
        if (tet) { axis.color = 0xFFDDB98C.toInt(); c.drawCircle(x(iMax), y(iMax), dr + 1.5f * d, axis); if (iMin != iMax) c.drawCircle(x(iMin), y(iMin), dr + 1.5f * d, axis) }
        c.drawCircle(x(iMax), y(iMax), dr, dot); c.drawText("${Math.round(mx)}°", x(iMax), y(iMax) - 8f * d - (dr - 3.5f * d), txt)
        if (iMin != iMax) { c.drawCircle(x(iMin), y(iMin), dr, dot); c.drawText("${Math.round(mn)}°", x(iMin), y(iMin) + 18f * d + (dr - 3.5f * d), txt) }
        // mốc giờ
        for (k in 0..3) {
            val i = (n - 1) * k / 3
            val lb = labels.getOrNull(i) ?: continue
            small.textAlign = if (k == 0) Paint.Align.LEFT else if (k == 3) Paint.Align.RIGHT else Paint.Align.CENTER
            val tx = if (k == 0) padX - 4f * d else if (k == 3) w - padX + 4f * d else x(i)
            c.drawText(lb, tx, h - 4f * d, small)
        }
    }
}

/** Thanh nhiệt độ của một ngày trong tuần (thấp → cao), có chấm nhiệt độ hiện tại nếu là hôm nay. */
class RangeBarView(ctx: Context, private val a: Float, private val b: Float, private val now: Float?) : View(ctx) {
    private val d = resources.displayMetrics.density
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
    private val seg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = 6f * d; val cy = height / 2f; val r = h / 2
        if (Tet.on) { track.color = 0x33A0522D; dot.color = 0xFFF2B640.toInt() }
        c.drawRoundRect(0f, cy - r, w, cy + r, r, r, track)
        val x0 = w * a.coerceIn(0f, 1f); val x1 = maxOf(x0 + h, w * b.coerceIn(0f, 1f))
        seg.shader = LinearGradient(x0, 0f, x1, 0f, 0xFF4FC3F7.toInt(), 0xFFFFB74D.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(x0, cy - r, x1, cy + r, r, r, seg)
        if (now != null) {
            if (Tet.on) { track.color = Color.WHITE; c.drawCircle(w * now.coerceIn(0f, 1f), cy, r + 3.5f * d, track); track.color = 0x33A0522D }
            c.drawCircle(w * now.coerceIn(0f, 1f), cy, r + 1.5f * d, dot)
        }
    }
}
