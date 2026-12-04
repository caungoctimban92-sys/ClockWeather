package com.example.clockweather

import android.content.Context
import android.graphics.*
import android.view.View

/**
 * Hiệu ứng lật trang chéo: tờ cũ bị bóc từ góc dưới (dir>0: góc dưới-phải, dir<0: góc dưới-trái) lên trên,
 * mép tờ giấy cuộn cong thành trụ, mặt sau hiện ra rồi mờ dần. t chạy 0..1.
 */
class CurlView(c: Context, private val bmp: Bitmap, private val dir: Int, density: Float) : View(c) {
    var t = 0f
    private val R = 34f * density
    private val mw = 24
    private val mh = 40
    private val n = (mw + 1) * (mh + 1)
    private val verts = FloatArray(n * 2)
    private val colF = IntArray(n)
    private val colB = IntArray(n)
    private val pf = Paint(Paint.FILTER_BITMAP_FLAG)
    private val pb = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
            0.55f, 0f, 0f, 0f, 95f,
            0f, 0.55f, 0f, 0f, 90f,
            0f, 0f, 0.55f, 0f, 80f,
            0f, 0f, 0f, 1f, 0f)))
    }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (w < 2f || h < 2f) return
        val ang = Math.toRadians(58.0)
        val nx = (if (dir > 0) 1.0 else -1.0) * Math.cos(ang); val ny = Math.sin(ang)
        val cornersQ = doubleArrayOf(0.0, w * nx, h * ny, w * nx + h * ny)
        val qmax = cornersQ.max(); val qmin = cornersQ.min()
        val pr = Math.PI * R
        val q0 = qmax + R * 0.2 - t * (qmax - qmin + pr * 1.2)
        var k = 0
        for (j in 0..mh) {
            for (i in 0..mw) {
                val x = w * i / mw; val y = h * j / mh
                val q = x * nx + y * ny
                val s = q - q0
                var dx = x.toDouble(); var dy = y.toDouble()
                var front = 255; var back = 0; var sh = 255
                if (s > 0) {
                    val nq: Double
                    if (s < pr) {
                        nq = q0 + R * Math.sin(s / R)
                        val lit = 0.55 + 0.45 * Math.cos(s / R)
                        sh = (255 * lit).toInt().coerceIn(90, 255)
                    } else {
                        nq = q0 - (s - pr)
                        front = 0; back = 255
                    }
                    dx = x + nx * (nq - q); dy = y + ny * (nq - q)
                }
                verts[k * 2] = dx.toFloat(); verts[k * 2 + 1] = dy.toFloat()
                colF[k] = Color.argb(front, sh, sh, sh)
                colB[k] = Color.argb(back, 255, 255, 255)
                k++
            }
        }
        val fade = (1f - 0.9f * Math.pow(t.toDouble(), 1.6).toFloat()).coerceIn(0f, 1f)
        val a = (255 * fade).toInt()
        pf.alpha = a; pb.alpha = a
        // bóng đổ mềm lên tờ mới bên dưới, dọc đường gấp
        val sx = (q0 * nx).toFloat(); val sy = (q0 * ny).toFloat()
        shadow.shader = LinearGradient(sx, sy, (sx - nx * R * 1.8).toFloat(), (sy - ny * R * 1.8).toFloat(),
            intArrayOf(Color.argb((70 * fade).toInt(), 0, 0, 0), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        cv.save()
        cv.drawRect(0f, 0f, w, h, shadow)
        cv.restore()
        cv.drawBitmapMesh(bmp, mw, mh, verts, 0, colF, 0, pf)   // phần còn phẳng + phần cuộn cong
        cv.drawBitmapMesh(bmp, mw, mh, verts, 0, colB, 0, pb)   // mặt sau đã lật đè lên
    }
}
