package com.example.clockweather

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

/** Bộ icon thời tiết phẳng 2D (vẽ bằng hình khối, không dùng ảnh) cho widget Lịch Tổng Hợp. */
object FlatWx {
    private const val SUN = 0xFFFFC428.toInt()
    private const val RAY = 0xFFFFBE28.toInt()
    private const val CL = 0xFFF5F7FA.toInt()
    private const val CL2 = 0xFFBEC8D4.toInt()
    private const val DARK = 0xFF788292.toInt()
    private const val MOON = 0xFFFFE28C.toInt()
    private const val DROP = 0xFF4FC3F7.toInt()
    private const val BOLT = 0xFFFFD60A.toInt()
    private const val SNOW = 0xFFC8ECFF.toInt()

    /** Loại icon theo mã thời tiết Open-Meteo (giống WeatherRepo.desc). */
    fun kind(code: Int, wind: Double): String {
        if (wind >= 35.0 && code in 0..3) return "wind"
        return when (code) {
            0 -> "clear"
            1, 2 -> "partly"
            3 -> "cloud"
            45, 48 -> "fog"
            65, 82 -> "heavy"
            in 51..57, 61, 63, 66, 67, 80, 81 -> "rain"
            in 71..77, 85, 86 -> "snow"
            95, 96, 99 -> "thunder"
            else -> "partly"
        }
    }

    /** Vẽ icon vào ô vuông (x, y, cỡ z). */
    fun draw(c: Canvas, kind: String, day: Boolean, x: Float, y: Float, z: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun E(a: Float, b: Float, cc: Float, e: Float, col: Int) { p.style = Paint.Style.FILL; p.color = col; c.drawOval(RectF(x + a * z, y + b * z, x + cc * z, y + e * z), p) }
        fun R(a: Float, b: Float, cc: Float, e: Float, r: Float, col: Int) { p.style = Paint.Style.FILL; p.color = col; c.drawRoundRect(RectF(x + a * z, y + b * z, x + cc * z, y + e * z), r * z, r * z, p) }
        fun L(a: Float, b: Float, cc: Float, e: Float, w: Float, col: Int) {
            p.style = Paint.Style.STROKE; p.strokeWidth = w * z; p.strokeCap = Paint.Cap.ROUND; p.color = col
            c.drawLine(x + a * z, y + b * z, x + cc * z, y + e * z, p)
        }
        fun sun(cx: Float, cy: Float, r: Float) {
            for (k in 0 until 8) {
                val a = Math.toRadians(k * 45.0)
                L(cx + r * 1.25f * cos(a).toFloat(), cy + r * 1.25f * sin(a).toFloat(), cx + r * 1.6f * cos(a).toFloat(), cy + r * 1.6f * sin(a).toFloat(), 0.05f, RAY)
            }
            E(cx - r, cy - r, cx + r, cy + r, SUN)
        }
        fun moon(cx: Float, cy: Float, r: Float) {
            val full = Path().apply { addOval(RectF(x + (cx - r) * z, y + (cy - r) * z, x + (cx + r) * z, y + (cy + r) * z), Path.Direction.CW) }
            val bite = Path().apply { addOval(RectF(x + (cx - r * 0.35f) * z, y + (cy - r * 1.15f) * z, x + (cx + r * 1.45f) * z, y + (cy + r * 0.65f) * z), Path.Direction.CW) }
            full.op(bite, Path.Op.DIFFERENCE)
            p.style = Paint.Style.FILL; p.color = MOON; c.drawPath(full, p)
        }
        fun cloud(ox: Float, oy: Float, k: Float, col: Int) {
            E(ox + 0.16f * k, oy + 0.30f * k, ox + 0.52f * k, oy + 0.66f * k, col)
            E(ox + 0.38f * k, oy + 0.16f * k, ox + 0.82f * k, oy + 0.60f * k, col)
            E(ox + 0.0f * k, oy + 0.42f * k, ox + 0.30f * k, oy + 0.72f * k, col)
            R(ox + 0.10f * k, oy + 0.46f * k, ox + 0.88f * k, oy + 0.72f * k, 0.13f * k, col)
        }
        when (kind) {
            "clear" -> if (day) sun(0.5f, 0.5f, 0.24f) else moon(0.5f, 0.5f, 0.30f)
            "partly" -> { if (day) sun(0.40f, 0.36f, 0.20f) else moon(0.40f, 0.34f, 0.22f); cloud(0.12f, 0.30f, 0.88f, CL) }
            "cloud" -> { cloud(0.22f, 0.12f, 0.78f, CL2); cloud(0.04f, 0.28f, 0.88f, CL) }
            "fog" -> {
                cloud(0.10f, 0.04f, 0.80f, CL)
                listOf(0.70f, 0.80f, 0.90f).forEachIndexed { i, yy ->
                    R(0.12f + 0.06f * (i % 2), yy - 0.03f, 0.88f - 0.06f * ((i + 1) % 2), yy + 0.03f, 0.03f, CL2)
                }
            }
            "rain", "heavy" -> {
                cloud(0.06f, 0.02f, 0.88f, CL)
                val xs = if (kind == "rain") listOf(0.30f, 0.50f, 0.70f) else listOf(0.24f, 0.40f, 0.56f, 0.72f)
                for (xx in xs) L(xx + 0.05f, 0.68f, xx - 0.03f, 0.92f, 0.06f, DROP)
            }
            "snow" -> {
                cloud(0.06f, 0.02f, 0.88f, CL)
                for ((xx, yy) in listOf(0.30f to 0.76f, 0.50f to 0.86f, 0.70f to 0.76f)) E(xx - 0.05f, yy - 0.05f, xx + 0.05f, yy + 0.05f, SNOW)
            }
            "thunder" -> {
                cloud(0.06f, 0.02f, 0.88f, DARK)
                val b = Path().apply {
                    moveTo(x + 0.55f * z, y + 0.55f * z); lineTo(x + 0.38f * z, y + 0.80f * z); lineTo(x + 0.50f * z, y + 0.80f * z)
                    lineTo(x + 0.43f * z, y + 0.98f * z); lineTo(x + 0.66f * z, y + 0.70f * z); lineTo(x + 0.53f * z, y + 0.70f * z)
                    lineTo(x + 0.60f * z, y + 0.55f * z); close()
                }
                p.style = Paint.Style.FILL; p.color = BOLT; c.drawPath(b, p)
            }
            "wind" -> for ((yy, ln) in listOf(0.38f to 0.70f, 0.52f to 0.85f, 0.66f to 0.60f)) L(0.12f, yy, 0.12f + ln * 0.85f, yy, 0.06f, CL)
        }
    }
}
