package com.example.clockweather

import android.content.Context
import android.graphics.*
import android.view.View

/** Dữ liệu chữ in lên tờ lịch ảnh. */
class SheetData(
    val month: String, val year: String, val yearCc: String, val word: String, val day: String,
    val slogan: String, val dow: String, val headYear: String, val monthCc: String, val dayCc: String,
    val lunarDay: String, val lunarMonth: String, val term: String, val next: String, val good: String
)

/**
 * Tờ lịch dùng ảnh khung do người dùng thiết kế (992×1586) + chữ vẽ đè.
 * Toạ độ tính theo pixel của ảnh gốc, view tự co giãn giữ tỉ lệ.
 */
class CalSheetView(c: Context, private val frame: Int, private val t: SheetData) : View(c) {
    companion object {
        const val IW = 992f
        const val IH = 1586f
        private val FRAMES = intArrayOf(
            R.drawable.cal_frame_01, R.drawable.cal_frame_02, R.drawable.cal_frame_03, R.drawable.cal_frame_04, R.drawable.cal_frame_05,
            R.drawable.cal_frame_06, R.drawable.cal_frame_07, R.drawable.cal_frame_08, R.drawable.cal_frame_09, R.drawable.cal_frame_10)
        // khung theo mùa (số thứ tự 1..10): Xuân T2–4, Hạ T5–7, Thu T8–10, Đông T11–1
        private val SPRING = intArrayOf(4, 9, 10)
        private val SUMMER = intArrayOf(3, 5, 8)
        private val AUTUMN = intArrayOf(2, 7)
        private val WINTER = intArrayOf(1, 6)

        fun pick(month: Int, jdn: Int): Int {
            val set = when (month) { 2, 3, 4 -> SPRING; 5, 6, 7 -> SUMMER; 8, 9, 10 -> AUTUMN; else -> WINTER }
            return set[((jdn % set.size) + set.size) % set.size]
        }

        private val cache = LinkedHashMap<Int, Bitmap>()
        fun bitmap(c: Context, frame: Int): Bitmap? {
            cache[frame]?.let { return it }
            return try {
                val b = BitmapFactory.decodeResource(c.resources, FRAMES[frame - 1], BitmapFactory.Options().apply { inScaled = false })
                if (cache.size >= 2) cache.remove(cache.keys.first())
                cache[frame] = b; b
            } catch (e: Throwable) { null }
        }

        private val RED = Color.rgb(222, 18, 24)
        private val DARK = Color.rgb(70, 28, 22)
        private val CREAM = Color.rgb(255, 236, 190)
        private val TOPG = Color.rgb(255, 232, 170)
        private val GLOW = Color.argb(225, 255, 250, 236)
        private var fontsReady = false
        private lateinit var SERIF_B: Typeface   // Playfair Display 800 (số lining)
        private lateinit var SERIF_I: Typeface   // Playfair Display Italic 500
        private lateinit var NUM: Typeface       // Montserrat 800
        private lateinit var SANS_B: Typeface    // Montserrat 700
        private lateinit var COND_B: Typeface    // Roboto Condensed 700
        private val SANS = Typeface.create("sans-serif", Typeface.NORMAL)
        fun fonts(c: Context) {
            if (fontsReady) return
            fun f(id: Int, fb: Typeface) = try { androidx.core.content.res.ResourcesCompat.getFont(c, id) ?: fb } catch (e: Throwable) { fb }
            SERIF_B = f(R.font.cal_serif_bold, Typeface.create(Typeface.SERIF, Typeface.BOLD))
            SERIF_I = f(R.font.cal_serif_italic, Typeface.create(Typeface.SERIF, Typeface.ITALIC))
            NUM = f(R.font.cal_num, Typeface.create("sans-serif-black", Typeface.NORMAL))
            SANS_B = f(R.font.cal_sans_bold, Typeface.create("sans-serif", Typeface.BOLD))
            COND_B = f(R.font.cal_cond_bold, Typeface.create("sans-serif-condensed", Typeface.BOLD))
            fontsReady = true
        }
    }

    /** Khung 1 (xanh tuyết) có phần ô dưới thấp hơn các khung khác ~31px. */
    private val dy = if (frame == 1) 31f else 0f
    private val bmp = bitmap(c, frame).also { fonts(c) }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val bp = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val dst = RectF(0f, 0f, IW, IH)

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec); val h = MeasureSpec.getSize(hSpec)
        if (MeasureSpec.getMode(hSpec) == MeasureSpec.UNSPECIFIED) setMeasuredDimension(w, (w * IH / IW).toInt())
        else setMeasuredDimension(w, h)
    }

    /** Vẽ chữ căn giữa theo chiều dọc tại (x,y); tự thu nhỏ nếu rộng quá maxW; hỗ trợ nhiều dòng (\n). */
    private fun text(cv: Canvas, s: String, x: Float, y: Float, tf: Typeface, size: Float, col: Int,
                     align: Paint.Align = Paint.Align.CENTER, maxW: Float = 900f, glow: Boolean = false, stroke: Float = 0f, lh: Float = 1.15f) {
        if (s.isEmpty()) return
        val lines = s.split("\n")
        p.typeface = tf; p.textAlign = align; p.shader = null; p.clearShadowLayer()
        var sz = size; p.textSize = sz
        while (sz > 10f && lines.maxOf { p.measureText(it) } > maxW) { sz -= 1f; p.textSize = sz }
        val fm = p.fontMetrics
        val mid = -(fm.ascent + fm.descent) / 2f
        val h = sz * lh
        for ((i, line) in lines.withIndex()) {
            val by = y + (i - (lines.size - 1) / 2f) * h + mid
            if (glow) {
                p.style = Paint.Style.FILL_AND_STROKE; p.strokeWidth = maxOf(6f, sz / 6f); p.color = GLOW
                p.setShadowLayer(maxOf(8f, sz / 3.5f), 0f, 0f, GLOW)
                p.alpha = 150; cv.drawText(line, x, by, p)
                p.clearShadowLayer()
            }
            if (stroke > 0f) {
                p.style = Paint.Style.STROKE; p.strokeWidth = stroke * 2f; p.color = Color.rgb(255, 250, 236)
                cv.drawText(line, x, by, p)
            }
            p.style = Paint.Style.FILL; p.color = col
            cv.drawText(line, x, by, p)
        }
    }

    /** Số ngày lớn: đỏ tươi phẳng, viền vàng mảnh, khối nổi nhẹ + bóng mềm (giống mẫu). */
    private fun bigDay(cv: Canvas, s: String, x: Float, y: Float, size: Float) {
        p.typeface = NUM; p.textAlign = Paint.Align.CENTER; p.textSize = size; p.shader = null
        while (p.measureText(s) > 620f) { p.textSize -= 4f }
        val r = Rect(); p.getTextBounds(s, 0, s.length, r)
        val by = y - r.exactCenterY()
        p.strokeJoin = Paint.Join.ROUND
        p.style = Paint.Style.FILL_AND_STROKE; p.strokeWidth = 16f
        p.color = Color.argb(110, 60, 0, 0); p.setShadowLayer(14f, 0f, 0f, Color.argb(110, 60, 0, 0))
        cv.drawText(s, x + 10f, by + 16f, p); p.clearShadowLayer()
        p.strokeWidth = 14f; p.color = Color.rgb(150, 10, 10)
        for (k in 7 downTo 1) cv.drawText(s, x + k * 0.8f, by + k, p)
        p.color = Color.rgb(246, 196, 70); cv.drawText(s, x, by, p)
        p.strokeWidth = 6f; p.color = Color.rgb(255, 236, 170); cv.drawText(s, x, by, p)
        p.style = Paint.Style.FILL; p.color = Color.rgb(226, 18, 22); cv.drawText(s, x, by, p)
        p.strokeJoin = Paint.Join.MITER
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val s = minOf(w / IW, h / IH)
        cv.save()
        cv.translate((w - IW * s) / 2f, (h - IH * s) / 2f)
        cv.scale(s, s)
        bmp?.let { cv.drawBitmap(it, null, dst, bp) }

        val C = Paint.Align.CENTER; val RA = Paint.Align.RIGHT
        text(cv, "Vạn Sự Như Ý", 496f, 79f, SERIF_B, 56f, TOPG)
        text(cv, "PHÚ QUÝ · VINH HOA", 496f, 174f, SANS_B, 36f, CREAM)
        text(cv, t.month, 490f, 268f, SERIF_B, 66f, RED, C, 520f, glow = true, stroke = 2f)
        text(cv, t.year, 912f, 262f, NUM, 76f, RED, RA, 300f, glow = true, stroke = 2f)
        text(cv, t.yearCc, 912f, 330f, COND_B, 42f, DARK, RA, 300f, glow = true, stroke = 1f)
        text(cv, t.word, 866f, 488f, SERIF_I, 46f, DARK, C, 200f, glow = true, stroke = 1f)
        bigDay(cv, t.day, 500f, 595f, 410f)
        text(cv, t.slogan, 496f, 880f + dy * 0.97f, SERIF_I, 48f, DARK, C, 760f, glow = true)

        text(cv, t.dow, 496f, 969f + dy, SANS_B, 46f, CREAM, C, 760f)
        text(cv, t.headYear, 211f, 1052f + dy, COND_B, 32f, CREAM, C, 245f)
        text(cv, "ÂM LỊCH", 496f, 1052f + dy, COND_B, 32f, CREAM, C, 245f)
        text(cv, "TIẾT KHÍ", 781f, 1052f + dy, COND_B, 32f, CREAM, C, 245f)

        text(cv, "Tháng ${t.monthCc}", 211f, 1124f + dy, COND_B, 42f, DARK, C, 260f)
        text(cv, "Ngày ${t.dayCc}", 211f, 1176f + dy, COND_B, 42f, DARK, C, 260f)
        text(cv, "Giữ tâm an\nĐón ngày lành", 211f, 1262f + dy, SERIF_I, 38f, DARK, C, 270f)

        text(cv, t.lunarDay, 496f, 1165f + dy, NUM, 140f, RED)
        text(cv, t.lunarMonth, 496f, 1268f + dy, COND_B, 44f, RED, C, 260f)

        text(cv, t.term, 781f, 1135f + dy, SERIF_I, 54f, RED, C, 260f)
        text(cv, t.next, 781f, 1228f + dy, SERIF_I, 38f, DARK, C, 260f)

        text(cv, "Hợp việc: ${t.good}", 496f, 1365f + dy * 0.95f, SANS, 36f, Color.rgb(34, 34, 30), C, 720f)
        cv.restore()
    }
}
