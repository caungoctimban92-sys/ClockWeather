package com.example.clockweather

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.View
import java.util.Calendar

/**
 * Đồng hồ nghệ thuật: ảnh thiết kế làm nền (không có kim), kim giờ / phút / giây vẽ đè lên theo giờ thật,
 * thông tin thời tiết nằm ở các góc. Kim giây nhảy mỗi giây một nấc (đỡ hao pin); chỉ chạy khi đang hiển thị.
 */
class ArtClockView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {

    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val src: Bitmap? = try { BitmapFactory.decodeResource(resources, R.drawable.clock_art) } catch (e: Throwable) { null }
    private var scaled: Bitmap? = null
    private val digitFont: Typeface = try { androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.art_digits) ?: Typeface.DEFAULT_BOLD } catch (e: Throwable) { Typeface.DEFAULT_BOLD }
    private val handler = Handler(Looper.getMainLooper())
    private var running = false

    private var city = ""; private var temp = ""; private var cond = ""; private var hiLo = ""; private var dateTxt = ""; private var lunarTxt = ""
    private var lastInfo = 0L

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            invalidate()
            handler.postDelayed(this, 1000 - System.currentTimeMillis() % 1000)
        }
    }

    init { setLayerType(LAYER_TYPE_SOFTWARE, null) }

    private fun refreshInfo() {
        val now = System.currentTimeMillis()
        if (now - lastInfo < 20_000 && city.isNotEmpty()) return
        lastInfo = now
        try {
            val cal = java.util.Calendar.getInstance()
            dateTxt = String.format("%s, %02d/%02d/%04d", Vn.days[cal.get(java.util.Calendar.DAY_OF_WEEK) - 1],
                cal.get(java.util.Calendar.DAY_OF_MONTH), cal.get(java.util.Calendar.MONTH) + 1, cal.get(java.util.Calendar.YEAR))
            lunarTxt = ""
            if (Prefs.b(context, "lunar_on", true)) {
                val l = LunarCalendar.convert(cal.get(java.util.Calendar.DAY_OF_MONTH), cal.get(java.util.Calendar.MONTH) + 1, cal.get(java.util.Calendar.YEAR))
                lunarTxt = "Âm lịch ${l.day}/${l.month}${if (l.leap) " nhuận" else ""} năm ${LunarCalendar.canChi(l.year)}"
            }
        } catch (e: Throwable) { }
        try {
            city = WeatherRepo.cityName(context)
            val w = WeatherRepo.cached(context)
            if (w != null) {
                temp = WeatherRepo.fmt(context, w.temp)
                cond = WeatherRepo.desc(w.code, w.isDay, w.wind).first
                hiLo = "Cao ${WeatherRepo.fmt(context, w.max)} · Thấp ${WeatherRepo.fmt(context, w.min)}"
            } else { temp = "--°"; cond = "Đang tải…"; hiLo = "" }
        } catch (e: Throwable) { }
    }

    private fun start() { if (!running) { running = true; handler.post(tick) } }
    private fun stop() { running = false; handler.removeCallbacks(tick) }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (visibility == VISIBLE && windowVisibility == VISIBLE) start() }
    override fun onDetachedFromWindow() { stop(); super.onDetachedFromWindow() }
    override fun onWindowVisibilityChanged(v: Int) { super.onWindowVisibilityChanged(v); if (v == VISIBLE && isShown) start() else stop() }
    override fun onVisibilityChanged(changed: View, v: Int) { super.onVisibilityChanged(changed, v); if (v == VISIBLE && isAttachedToWindow && windowVisibility == VISIBLE) start() else if (v != VISIBLE) stop() }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        setMeasuredDimension(w, (w * 816f / 1303f).toInt())
    }

    /** Lớp tĩnh (ảnh nền, chữ thời tiết/ngày, viền kính) vẽ sẵn một lần; mỗi giây chỉ vẽ lại kim và giờ điện tử. */
    private var staticBmp: Bitmap? = null
    private var staticKey = ""

    private fun buildStatic(w: Float, h: Float): Bitmap {
        val bmp = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val rad = 30f * d
        val path = SlabGlass.squircle(1f, 1f, w - 1f, h - 1f, rad, 2.7)
        val s = src
        if (s != null) {
            val sc = Bitmap.createScaledBitmap(s, w.toInt(), h.toInt(), true)
            c.save(); c.clipPath(path); c.drawBitmap(sc, 0f, 0f, null); c.restore()
            if (sc !== s) sc.recycle()
        }
        // chữ thời tiết ở các góc
        val pad = 16f * d
        fun txt(s: String, x: Float, y: Float, size: Float, col: Int, bold: Boolean, right: Boolean) {
            p.reset(); p.isAntiAlias = true; p.color = col; p.textSize = size * d
            p.typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
            p.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
            c.drawText(s, x, y, p)
        }
        txt("📍 $city", pad, 24f * d, 12f, 0xFF3B342B.toInt(), true, false)
        if (lunarTxt.isNotEmpty()) txt(lunarTxt, pad, h - 9f * d, 8.5f, 0xFF4A4237.toInt(), true, false)
        if (dateTxt.isNotEmpty()) txt(dateTxt, pad, h - (if (lunarTxt.isNotEmpty()) 20f else 9f) * d, 9.5f, 0xFF3B342B.toInt(), true, false)
        txt(temp, w - pad, 36f * d, 26f, 0xFF2B2417.toInt(), false, true)
        txt(cond, w - pad, 53f * d, 12f, 0xFF3B342B.toInt(), true, true)
        if (hiLo.isNotEmpty()) txt(hiLo, w - pad, h - 14f * d, 10.5f, 0xFF4A4237.toInt(), true, true)
        // viền kính Slab: đường tối bao ngoài + viền sáng mảnh + hai cạnh bên đen
        p.reset(); p.isAntiAlias = true; p.style = Paint.Style.STROKE
        p.strokeWidth = 2f * d; p.color = 0x66000000; c.drawPath(path, p)
        p.strokeWidth = 0.9f * d; p.color = -1
        p.shader = LinearGradient(0f, 0f, w, h, intArrayOf(-1, 0xCCFFFFFF.toInt(), 0xCCFFFFFF.toInt(), -1), floatArrayOf(0f, .4f, .65f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(path, p)
        val e = minOf(0.09f, 14f * d / w)
        p.strokeWidth = 1.5f * d
        p.shader = LinearGradient(0f, 0f, w, 0f,
            intArrayOf(0xD9000000.toInt(), 0xBF000000.toInt(), 0, 0, 0xBF000000.toInt(), 0xD9000000.toInt()),
            floatArrayOf(0f, e * .4f, e, 1f - e, 1f - e * .4f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(path, p)
        return bmp
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (w < 10f || h < 10f) return
        refreshInfo()
        val key = "${w.toInt()}x${h.toInt()}|$city|$temp|$cond|$hiLo|$dateTxt|$lunarTxt"
        if (staticBmp == null || key != staticKey) {
            staticBmp?.recycle()
            staticBmp = try { buildStatic(w, h) } catch (e: Throwable) { null }
            staticKey = key
        }
        staticBmp?.let { c.drawBitmap(it, 0f, 0f, null) }
        // kim đồng hồ
        val k = w / 1303f
        val cx = 395f * k; val cy = 405f * k; val r = 203f * k
        val cal = Calendar.getInstance()
        val sec = cal.get(Calendar.SECOND); val min = cal.get(Calendar.MINUTE); val hr = cal.get(Calendar.HOUR) % 12
        fun hand(angDeg: Float, len: Float, wd: Float, tail: Float) {
            c.save(); c.translate(cx, cy); c.rotate(angDeg)
            p.reset(); p.isAntiAlias = true; p.color = 0xFF4A4846.toInt()
            p.setShadowLayer(4f * d, 2f * d, 3f * d, 0x73000000)
            c.drawRoundRect(-wd / 2, -len, wd / 2, tail, wd / 2, wd / 2, p)
            c.restore()
        }
        hand((hr + min / 60f) * 30f, r * 0.55f, 3.6f * d, 8f * d)
        hand((min + sec / 60f) * 6f, r * 0.82f, 2.6f * d, 10f * d)
        hand(sec * 6f, r * 0.88f, 1.0f * d, 14f * d)
        p.reset(); p.isAntiAlias = true
        p.color = 0xFF8A7A5A.toInt(); c.drawCircle(cx, cy, 3.6f * d, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1f * d; p.color = 0xFFE9DDC0.toInt(); c.drawCircle(cx, cy, 3.6f * d, p)
        // giờ điện tử trên dải lụa (bật/tắt trong Cài đặt)
        if (Prefs.b(context, "art_dig", true)) {
            val showSec = Prefs.b(context, "art_dig_sec", true)
            val h24 = Prefs.b(context, "h24", true)
            val hh = if (h24) cal.get(Calendar.HOUR_OF_DAY) else cal.get(Calendar.HOUR).let { if (it == 0) 12 else it }
            val hm = String.format("%02d:%02d", hh, min)
            p.reset(); p.isAntiAlias = true; p.textAlign = Paint.Align.CENTER
            p.typeface = digitFont; p.fontFeatureSettings = "tnum"; p.letterSpacing = 0.03f
            p.textSize = 82f * k
            val cxd = if (showSec) 867f * k else 896f * k
            val cyd = 525f * k
            p.color = 0xFFFFF2CC.toInt(); p.setShadowLayer(4f * k, 0f, 2f * k, 0x80501010.toInt())
            c.drawText(hm, cxd, cyd, p)
            if (showSec) {
                p.textSize = 44f * k; p.textAlign = Paint.Align.LEFT
                c.drawText(String.format("%02d", sec), 982f * k, cyd, p)
            }
        }
    }
}
