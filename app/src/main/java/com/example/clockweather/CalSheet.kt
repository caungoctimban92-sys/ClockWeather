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

        private val RED = Color.rgb(220, 20, 26)
        private val DARK = Color.rgb(58, 30, 22)
        private val CREAM = Color.rgb(255, 240, 205)
        private val WH = Color.rgb(255, 252, 244)
        private var fontsReady = false
        private lateinit var SERIF: Typeface    // Playfair Display 700 (số lining)
        private lateinit var ITAL: Typeface     // Playfair Display Italic 600
        private lateinit var NUM: Typeface      // Roboto 900
        private lateinit var BOLD: Typeface     // Roboto 700
        private lateinit var COND: Typeface     // Roboto Condensed 700
        private lateinit var REG: Typeface      // Roboto 400
        fun fonts(c: Context) {
            if (fontsReady) return
            fun f(id: Int, fb: Typeface) = try { androidx.core.content.res.ResourcesCompat.getFont(c, id) ?: fb } catch (e: Throwable) { fb }
            SERIF = f(R.font.cal_serif_bold, Typeface.create(Typeface.SERIF, Typeface.BOLD))
            ITAL = f(R.font.cal_serif_italic, Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC))
            NUM = f(R.font.cal_num, Typeface.create("sans-serif-black", Typeface.NORMAL))
            BOLD = f(R.font.cal_sans_bold, Typeface.create("sans-serif", Typeface.BOLD))
            COND = f(R.font.cal_cond_bold, Typeface.create("sans-serif-condensed", Typeface.BOLD))
            REG = f(R.font.cal_sans, Typeface.create("sans-serif", Typeface.NORMAL))
            fontsReady = true
        }
    }

    /** Khung 1 (xanh tuyết) có phần ô dưới thấp hơn các khung khác ~31px. */
    private val dy = if (frame == 1) 31f else 0f
    private val bmp = bitmap(c, frame).also { fonts(c) }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val bp = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val dst = RectF(0f, 0f, IW, IH)
    /** Bo góc tờ lịch (đơn vị pixel ảnh) + viền kính kiểu WebGL. */
    private val RAD = 48f
    /** Hệ số cỡ chữ cho mọi chữ/số trên tờ lịch (trừ số ngày lớn ở giữa). */
    private val TS = 0.9f
    private val clip = Path().apply { addRoundRect(RectF(0f, 0f, IW, IH), RAD, RAD, Path.Direction.CW) }
    private val rp = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        // bóng đổ mềm theo đúng hình bo góc của tờ lịch → nổi khối 3D
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) {
                val sc = minOf(v.width / IW, v.height / IH)
                val l = ((v.width - IW * sc) / 2f).toInt(); val t = ((v.height - IH * sc) / 2f).toInt()
                o.setRoundRect(l, t, l + (IW * sc).toInt(), t + (IH * sc).toInt(), RAD * sc); o.alpha = 0.55f
            }
        }
        elevation = 10f * c.resources.displayMetrics.density
    }

    private fun lin(x0: Float, y0: Float, x1: Float, y1: Float, cols: IntArray, pos: FloatArray) =
        LinearGradient(x0, y0, x1, y1, cols, pos, Shader.TileMode.CLAMP)

    /** Viền kính mỏng, cong 3D: quầng sáng trong ở mép (sáng trên-trái, tối dưới-phải), vạch sáng mảnh, điểm loá ở góc. */
    private fun glassRim(cv: Canvas) {
        val r = RectF(0f, 0f, IW, IH)
        rp.style = Paint.Style.STROKE; rp.strokeJoin = Paint.Join.ROUND
        cv.save(); cv.clipPath(clip)
        // 1) độ dày kính: dải sáng mờ chạy vòng mép trong
        rp.strokeWidth = 30f
        rp.shader = lin(0f, 0f, IW, IH, intArrayOf(0x5CFFFFFF, 0x14FFFFFF, 0x06FFFFFF, 0x2EFFFFFF), floatArrayOf(0f, .35f, .65f, 1f))
        cv.drawRoundRect(r, RAD, RAD, rp)
        // 2) mặt cong khuất sáng ở dưới-phải
        rp.strokeWidth = 14f
        rp.shader = lin(0f, 0f, IW, IH, intArrayOf(0x00000000, 0x00000000, 0x10000000, 0x3A000000), floatArrayOf(0f, .5f, .75f, 1f))
        cv.drawRoundRect(r, RAD, RAD, rp)
        // 3) khúc xạ mảnh ngay sát mép (tán sắc nhẹ)
        rp.strokeWidth = 7f
        rp.shader = lin(0f, 0f, IW, IH, intArrayOf(0x40BFE8FF, 0x10FFFFFF, 0x10FFFFFF, 0x38FFE0C0), floatArrayOf(0f, .4f, .6f, 1f))
        cv.drawRoundRect(RectF(4f, 4f, IW - 4f, IH - 4f), RAD - 4f, RAD - 4f, rp)
        cv.restore()
        // 4) vạch sáng mảnh ở mép ngoài
        rp.strokeWidth = 2.4f
        rp.shader = lin(0f, 0f, IW, IH, intArrayOf(0xF2FFFFFF.toInt(), 0x8CFFFFFF.toInt(), 0x66FFFFFF, 0xD9FFFFFF.toInt()), floatArrayOf(0f, .4f, .65f, 1f))
        cv.drawRoundRect(RectF(1.4f, 1.4f, IW - 1.4f, IH - 1.4f), RAD - 1.4f, RAD - 1.4f, rp)
        // 5) điểm loá ở góc trên-trái và dưới-phải
        rp.shader = null; rp.strokeCap = Paint.Cap.ROUND
        rp.strokeWidth = 4f; rp.color = 0xE6FFFFFF.toInt()
        cv.drawArc(RectF(3f, 3f, 3f + RAD * 2, 3f + RAD * 2), 192f, 66f, false, rp)
        rp.strokeWidth = 3f; rp.color = 0x99FFFFFF.toInt()
        cv.drawArc(RectF(IW - 3f - RAD * 2, IH - 3f - RAD * 2, IW - 3f, IH - 3f), 12f, 66f, false, rp)
        rp.strokeCap = Paint.Cap.BUTT
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec); val h = MeasureSpec.getSize(hSpec)
        if (MeasureSpec.getMode(hSpec) == MeasureSpec.UNSPECIFIED) setMeasuredDimension(w, (w * IH / IW).toInt())
        else setMeasuredDimension(w, h)
    }

    /**
     * Vẽ chữ căn giữa dọc tại (x,y), tự thu nhỏ nếu rộng quá maxW, hỗ trợ nhiều dòng.
     * glow = độ đậm quầng sáng kem (0 = không); stroke = viền trắng; shadow = bóng đổ đỏ sẫm; grad = 3 màu chuyển dọc.
     */
    private fun text(cv: Canvas, s: String, x: Float, y: Float, tf: Typeface, size: Float, col: Int,
                     align: Paint.Align = Paint.Align.CENTER, maxW: Float = 900f, glow: Int = 0, stroke: Float = 0f,
                     shadow: Float = 0f, lh: Float = 1.1f, grad: IntArray? = null) {
        if (s.isEmpty()) return
        val lines = s.split("\n")
        p.typeface = tf; p.textAlign = align; p.shader = null; p.clearShadowLayer(); p.strokeJoin = Paint.Join.ROUND
        var sz = size * TS; p.textSize = sz
        while (sz > 10f && lines.maxOf { p.measureText(it) } > maxW) { sz -= 1f; p.textSize = sz }
        val fm = p.fontMetrics
        val mid = -(fm.ascent + fm.descent) / 2f
        for ((i, line) in lines.withIndex()) {
            val by = y + (i - (lines.size - 1) / 2f) * sz * lh + mid
            if (glow > 0) {
                p.style = Paint.Style.FILL_AND_STROKE; p.strokeWidth = maxOf(10f, sz / 3.5f)
                p.color = Color.argb(glow / 2, 255, 252, 244); p.setShadowLayer(maxOf(6f, sz / 4f), 0f, 0f, Color.argb(glow, 255, 252, 244))
                cv.drawText(line, x, by, p); p.clearShadowLayer()
            }
            if (shadow > 0f) {
                p.style = Paint.Style.FILL_AND_STROKE; p.strokeWidth = stroke * 2f
                p.color = Color.argb(140, 60, 0, 0); p.setShadowLayer(shadow * 0.7f, 0f, 0f, Color.argb(140, 60, 0, 0))
                cv.drawText(line, x + shadow * 0.6f, by + shadow, p); p.clearShadowLayer()
            }
            if (stroke > 0f) {
                p.style = Paint.Style.STROKE; p.strokeWidth = stroke * 2f; p.color = WH
                cv.drawText(line, x, by, p)
            }
            p.style = Paint.Style.FILL; p.color = col
            if (grad != null) {
                p.color = Color.WHITE
                p.shader = LinearGradient(0f, by + fm.ascent * 0.75f, 0f, by, grad, floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            }
            cv.drawText(line, x, by, p); p.shader = null
        }
        p.strokeJoin = Paint.Join.MITER
    }

    /** Số ngày lớn: bóng mềm, khối vàng nổi xuống phải, viền vàng, lõi đỏ bóng chuyển sắc (giống mẫu). */
    private fun bigDay(cv: Canvas, s: String, x: Float, y: Float, size: Float) {
        p.typeface = NUM; p.textAlign = Paint.Align.CENTER; p.textSize = size; p.shader = null
        while (p.measureText(s) > 430f) { p.textSize -= 4f }
        val r = Rect(); p.getTextBounds(s, 0, s.length, r)
        val by = y - r.exactCenterY()
        p.strokeJoin = Paint.Join.ROUND
        p.style = Paint.Style.FILL_AND_STROKE; p.strokeWidth = 16f
        p.color = Color.argb(120, 50, 0, 0); p.setShadowLayer(12f, 0f, 0f, Color.argb(120, 50, 0, 0))
        cv.drawText(s, x + 14f, by + 20f, p); p.clearShadowLayer()
        p.strokeWidth = 10f
        for (k in 11 downTo 1) {
            val u = k / 11f
            p.color = Color.rgb((232 - 80 * u).toInt(), (170 - 80 * u).toInt(), (60 - 30 * u).toInt())
            cv.drawText(s, x + k * 0.75f, by + k, p)
        }
        p.color = Color.rgb(255, 214, 96); cv.drawText(s, x, by, p)
        p.style = Paint.Style.FILL; p.color = Color.WHITE
        p.shader = LinearGradient(0f, by + r.top, 0f, by + r.bottom, intArrayOf(Color.rgb(255, 52, 30), Color.rgb(232, 22, 22), Color.rgb(196, 10, 14)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        cv.drawText(s, x, by, p)
        p.shader = null; p.strokeJoin = Paint.Join.MITER
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val s = minOf(w / IW, h / IH)
        cv.save()
        cv.translate((w - IW * s) / 2f, (h - IH * s) / 2f)
        cv.scale(s, s)
        cv.save(); cv.clipPath(clip)
        bmp?.let { cv.drawBitmap(it, null, dst, bp) }

        val C = Paint.Align.CENTER; val RA = Paint.Align.RIGHT
        text(cv, "Vạn Sự Như Ý", 496f, 77f, SERIF, 64f, CREAM, shadow = 3f,
            grad = intArrayOf(Color.rgb(255, 246, 196), Color.rgb(247, 204, 88), Color.rgb(214, 150, 44)))
        text(cv, "PHÚ QUÝ · VINH HOA", 496f, 174f, BOLD, 36f, CREAM)
        text(cv, t.month, 470f, 265f, SERIF, 58f, RED, C, 520f, stroke = 3f, shadow = 4f)
        text(cv, t.year, 912f, 265f, NUM, 78f, RED, RA, 300f, stroke = 3f, shadow = 4f)
        text(cv, t.yearCc, 912f, 327f, BOLD, 40f, DARK, RA, 300f, glow = 170)
        text(cv, t.word, 912f, 470f, ITAL, 42f, DARK, RA, 220f, glow = 150, lh = 1.05f)
        bigDay(cv, t.day, 496f, 594f, 372f)
        text(cv, t.slogan, 496f, 890f + dy, ITAL, 46f, DARK, C, 760f, glow = 120)

        text(cv, t.dow, 496f, 969f + dy, BOLD, 48f, CREAM, C, 760f)
        text(cv, t.headYear, 211f, 1052f + dy, BOLD, 30f, CREAM, C, 245f)
        text(cv, "ÂM LỊCH", 496f, 1052f + dy, BOLD, 30f, CREAM, C, 245f)
        text(cv, "TIẾT KHÍ", 781f, 1052f + dy, BOLD, 30f, CREAM, C, 245f)

        // ba cột: căn theo tâm ô đỏ phía trên, dòng đầu và dòng cuối thẳng hàng giữa các cột
        text(cv, "Tháng ${t.monthCc}", 211f, 1124f + dy, COND, 42f, DARK, C, 255f)
        text(cv, "Ngày ${t.dayCc}", 211f, 1172f + dy, COND, 42f, DARK, C, 255f)
        text(cv, "Giữ tâm an\nĐón ngày lành", 211f, 1256f + dy, ITAL, 36f, DARK, C, 255f, lh = 1.1f)

        text(cv, t.lunarDay, 496f, 1158f + dy, NUM, 140f, RED, C, 255f)
        text(cv, t.lunarMonth, 496f, 1264f + dy, BOLD, 40f, RED, C, 255f)

        text(cv, t.term, 781f, 1130f + dy, ITAL, 50f, RED, C, 255f)
        text(cv, t.next, 781f, 1236f + dy, ITAL, 36f, DARK, C, 255f, lh = 1.1f)

        // hợp việc: dài quá thì xuống 2 dòng, ngắt ở dấu phẩy cho cân
        val good = "Hợp việc: ${t.good}"
        p.typeface = REG; p.textSize = 36f * TS
        if (p.measureText(good) > 720f && good.contains(", ")) {
            val parts = good.split(", ")
            p.textSize = 32f * TS
            var best = good; var bw = Float.MAX_VALUE
            for (i in 1 until parts.size) {
                val l1 = parts.subList(0, i).joinToString(", ") + ","
                val l2 = parts.subList(i, parts.size).joinToString(", ")
                val w = maxOf(p.measureText(l1), p.measureText(l2))
                if (w < bw) { bw = w; best = "$l1\n$l2" }
            }
            text(cv, best, 496f, 1365f + dy, REG, 32f, Color.rgb(34, 30, 26), C, 720f, lh = 1.12f)
        } else text(cv, good, 496f, 1365f + dy, REG, 36f, Color.rgb(34, 30, 26), C, 720f)
        cv.restore()
        glassRim(cv)
        cv.restore()
    }
}
