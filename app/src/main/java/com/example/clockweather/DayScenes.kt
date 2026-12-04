package com.example.clockweather

import android.content.Context
import android.graphics.*
import android.view.View

/** Bảy chủ đề của tờ lịch ngày: màu khung, màu nhãn, câu chúc, chữ góc phải và tranh phong cảnh tương ứng. */
object DayThemes {
    class Theme(val frame: IntArray, val pill: Int, val slogan: String, val word: String)

    val list: List<Theme> = listOf(
        Theme(intArrayOf(0xFF23916A.toInt(), 0xFF127553.toInt(), 0xFF0A4A34.toInt()), 0xFF0C4630.toInt(), "Mỗi ngày an lành", "An\nnhiên"),
        Theme(intArrayOf(0xFF1E8A9A.toInt(), 0xFF0F6475.toInt(), 0xFF083B4B.toInt()), 0xFF0A4452.toInt(), "Nhẹ nhàng như dòng sông", "Thong\nthả"),
        Theme(intArrayOf(0xFFD8423A.toInt(), 0xFFB32024.toInt(), 0xFF7C1116.toInt()), 0xFF8E1A1E.toInt(), "Xuân về trên mọi nẻo đường", "Hân\nhoan"),
        Theme(intArrayOf(0xFF8E4690.toInt(), 0xFF692E72.toInt(), 0xFF411849.toInt()), 0xFF4A1C52.toInt(), "Giữ một chút bình yên", "Bình\nyên"),
        Theme(intArrayOf(0xFFB5441F.toInt(), 0xFF8C2C16.toInt(), 0xFF580F08.toInt()), 0xFF661408.toInt(), "Gặt niềm vui từ mỗi ngày", "Sung\ntúc"),
        Theme(intArrayOf(0xFFC93A5E.toInt(), 0xFF9E2146.toInt(), 0xFF67102C.toInt()), 0xFF74142F.toInt(), "Mỗi bước đi một niềm tin", "Vững\ntin"),
        Theme(intArrayOf(0xFF2F68B0.toInt(), 0xFF1D4888.toInt(), 0xFF102A58.toInt()), 0xFF132F60.toInt(), "Sóng yên, lòng an", "Thảnh\nthơi")
    )

    fun idx(jdn: Int): Int = ((jdn % list.size) + list.size) % list.size
}

/** Tranh phong cảnh vẽ bằng Canvas, đơn vị dp (đã scale theo mật độ màn hình). */
class SceneView(c: Context, private val theme: Int) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private lateinit var cv: Canvas
    private val den = c.resources.displayMetrics.density

    private fun K(r: Int, g: Int, b: Int, a: Float): Int = Color.argb((a * 255f).toInt(), r, g, b)
    private fun fill(col: Int) { p.style = Paint.Style.FILL; p.shader = null; p.color = col }
    private fun stroke(col: Int, wd: Float) { p.style = Paint.Style.STROKE; p.shader = null; p.color = col; p.strokeWidth = wd; p.strokeCap = Paint.Cap.ROUND }
    private fun poly(vararg pts: Float): Path = Path().apply {
        moveTo(pts[0], pts[1]); var i = 2
        while (i < pts.size) { lineTo(pts[i], pts[i + 1]); i += 2 }
        close()
    }
    private fun fillPoly(col: Int, vararg pts: Float) { fill(col); cv.drawPath(poly(*pts), p) }
    private fun fillRect(col: Int, l: Float, t: Float, r: Float, b: Float) { fill(col); cv.drawRect(l, t, r, b, p) }
    private fun fillOval(col: Int, l: Float, t: Float, r: Float, b: Float) { fill(col); cv.drawOval(RectF(l, t, r, b), p) }
    private fun strokeOval(col: Int, wd: Float, l: Float, t: Float, r: Float, b: Float) { stroke(col, wd); cv.drawOval(RectF(l, t, r, b), p) }
    private fun line(col: Int, wd: Float, x0: Float, y0: Float, x1: Float, y1: Float) { stroke(col, wd); cv.drawLine(x0, y0, x1, y1, p) }
    private fun disc(cx: Float, cy: Float, r: Float, col: Int) { fill(col); cv.drawCircle(cx, cy, r, p) }

    private fun ridge(w: Float, h: Float, col: Int, vararg ys: Float) {
        val n = ys.size; val path = Path()
        path.moveTo(0f, h * ys[0])
        for (i in 1 until n) {
            val x0 = w * (i - 1) / (n - 1); val y0 = h * ys[i - 1]; val x1 = w * i / (n - 1); val y1 = h * ys[i]
            path.quadTo(x0, y0, (x0 + x1) / 2f, (y0 + y1) / 2f)
        }
        path.lineTo(w, h * ys[n - 1]); path.lineTo(w, h); path.lineTo(0f, h); path.close()
        fill(col); cv.drawPath(path, p)
    }
    private fun band(w: Float, y0: Float, y1: Float, c0: Int, c1: Int) {
        p.style = Paint.Style.FILL; p.shader = LinearGradient(0f, y0, 0f, y1, c0, c1, Shader.TileMode.CLAMP)
        cv.drawRect(0f, y0, w, y1, p); p.shader = null
    }
    private fun mist(w: Float, h: Float, y: Float, a: Float) {
        val t = h * (y - 0.07f); val b = h * (y + 0.07f)
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, t, 0f, b, intArrayOf(K(255, 250, 238, 0f), K(255, 250, 238, a), K(255, 250, 238, 0f)), null, Shader.TileMode.CLAMP)
        cv.drawRect(0f, t, w, b, p); p.shader = null
    }
    private fun glow(cx: Float, cy: Float, r: Float, rr: Int, gg: Int, bb: Int, a: Float) {
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx, cy, r, K(rr, gg, bb, a), K(rr, gg, bb, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, r, p); p.shader = null
    }
    private fun leafShape(cx: Float, cy: Float, len: Float, ang: Float, col: Int) {
        cv.save(); cv.translate(cx, cy); cv.rotate(ang)
        val pa = Path(); pa.moveTo(0f, 0f); pa.quadTo(len * .5f, -len * .24f, len, 0f); pa.quadTo(len * .5f, len * .24f, 0f, 0f)
        fill(col); cv.drawPath(pa, p); cv.restore()
    }
    private fun blossom(cx: Float, cy: Float, r: Float, col: Int, ctr: Int) {
        for (i in 0..4) {
            val a = Math.toRadians((72 * i - 90).toDouble())
            disc(cx + (Math.cos(a) * r * .72).toFloat(), cy + (Math.sin(a) * r * .72).toFloat(), r * .55f, col)
        }
        disc(cx, cy, r * .3f, ctr)
    }
    private fun qpt(x0: Float, y0: Float, cx: Float, cy: Float, x1: Float, y1: Float, t: Float): FloatArray {
        val u = 1 - t
        return floatArrayOf(u * u * x0 + 2 * u * t * cx + t * t * x1, u * u * y0 + 2 * u * t * cy + t * t * y1)
    }
    /** flowers: mỗi phần tử gồm t, hệ số cỡ, dx, dy. */
    private fun branch(x0: Float, y0: Float, cx: Float, cy: Float, x1: Float, y1: Float, wd: Float, col: Int, flowers: Array<FloatArray>, r: Float, fc: Int, cc: Int) {
        stroke(col, wd); val pa = Path(); pa.moveTo(x0, y0); pa.quadTo(cx, cy, x1, y1); cv.drawPath(pa, p)
        for (f in flowers) {
            val q = qpt(x0, y0, cx, cy, x1, y1, f[0]); val s = r * f[1]
            line(col, wd * .6f, q[0], q[1], q[0] + f[2], q[1] + f[3])
            blossom(q[0] + f[2], q[1] + f[3], s, fc, cc)
        }
    }
    private fun bamboo(x: Float, y0: Float, y1: Float, th: Float, col: Int, leaf: Int) {
        fillRect(col, x - th / 2, y0, x + th / 2, y1)
        var y = y0 + 28f
        while (y < y1) { line(K(40, 90, 55, .55f), 1f, x - th / 2, y, x + th / 2, y); y += 34f }
        var k = 0; y = y0 + 20f
        while (y < y1 - 30f) {
            val dir = if (k++ % 2 == 1) 1 else -1
            leafShape(x, y, 34f, if (dir > 0) -25f else 205f, leaf)
            leafShape(x, y, 30f, if (dir > 0) -60f else 240f, leaf)
            leafShape(x, y, 26f, if (dir > 0) 15f else 165f, leaf)
            y += 68f
        }
    }
    private fun hut(cx: Float, by: Float, s: Float) {
        fillRect(K(238, 222, 190, .92f), cx - 26 * s, by - 24 * s, cx + 26 * s, by)
        fillPoly(K(150, 108, 60, .95f), cx - 38 * s, by - 22 * s, cx, by - 54 * s, cx + 38 * s, by - 22 * s, cx + 30 * s, by - 20 * s, cx - 30 * s, by - 20 * s)
        stroke(K(110, 70, 35, .8f), 1.2f); cv.drawPath(poly(cx - 38 * s, by - 22 * s, cx, by - 54 * s, cx + 38 * s, by - 22 * s), p)
        fillRect(K(140, 50, 40, .95f), cx - 6 * s, by - 18 * s, cx + 6 * s, by)
        fillRect(K(120, 80, 50, .7f), cx + 12 * s, by - 18 * s, cx + 20 * s, by - 10 * s)
    }
    private fun buffalo(cx: Float, by: Float, s: Float) {
        val dk = K(66, 56, 52, .95f)
        fillOval(dk, cx - 24 * s, by - 27 * s, cx + 20 * s, by - 8 * s)
        fillOval(dk, cx + 14 * s, by - 30 * s, cx + 34 * s, by - 16 * s)
        for (dx in floatArrayOf(-17f, -8f, 10f, 17f)) line(dk, 3.2f * s, cx + dx * s, by - 12 * s, cx + dx * s, by)
        stroke(K(215, 205, 185, .95f), 1.8f * s)
        cv.drawArc(RectF(cx + 20 * s, by - 42 * s, cx + 36 * s, by - 26 * s), 160f, 110f, false, p)
        stroke(dk, 1.4f * s); val t = Path(); t.moveTo(cx - 24 * s, by - 22 * s); t.quadTo(cx - 34 * s, by - 20 * s, cx - 32 * s, by - 10 * s); cv.drawPath(t, p)
        fillPoly(K(205, 175, 110, .98f), cx - 4 * s, by - 50 * s, cx - 14 * s, by - 36 * s, cx + 6 * s, by - 36 * s)
        fillRect(K(70, 100, 130, .95f), cx - 9 * s, by - 36 * s, cx + 1 * s, by - 26 * s)
    }
    private fun pavilion(px: Float, py: Float, s: Float, roof: Int) {
        cv.save(); cv.translate(px, py); cv.scale(s, s)
        fillRect(K(240, 225, 190, .82f), -52f, 0f, 52f, 11f)
        for (dx in floatArrayOf(-38f, -13f, 13f, 38f)) fillRect(Color.rgb(170, 60, 50), dx - 3, -38f, dx + 3, 0f)
        fillPoly(roof, -62f, -38f, -34f, -64f, 34f, -64f, 62f, -38f, 48f, -41f, -48f, -41f)
        fillPoly(roof, -28f, -64f, 0f, -88f, 28f, -64f)
        fillRect(Color.rgb(236, 196, 110), -52f, -42f, 52f, -38f)
        fillPoly(K(60, 130, 110, .25f), -48f, 26f, -20f, 58f, 20f, 58f, 48f, 26f)
        cv.restore()
    }
    private fun gate(cx: Float, by: Float, s: Float) {
        for (dx in floatArrayOf(-44f, -22f, 22f, 44f)) fillRect(K(150, 52, 42, .96f), cx + (dx - 3.5f) * s, by - 62 * s, cx + (dx + 3.5f) * s, by)
        fillOval(K(60, 32, 28, .9f), cx - 17 * s, by - 52 * s, cx + 17 * s, by - 26 * s)
        fillRect(K(60, 32, 28, .9f), cx - 17 * s, by - 40 * s, cx + 17 * s, by)
        fillRect(K(236, 196, 110, .95f), cx - 12 * s, by - 60 * s, cx + 12 * s, by - 54 * s)
        val rf = K(70, 98, 88, .97f)
        fillPoly(rf, cx - 62 * s, by - 56 * s, cx - 46 * s, by - 74 * s, cx + 46 * s, by - 74 * s, cx + 62 * s, by - 56 * s, cx + 46 * s, by - 62 * s, cx - 46 * s, by - 62 * s)
        fillRect(K(214, 170, 120, .95f), cx - 30 * s, by - 92 * s, cx + 30 * s, by - 74 * s)
        fillPoly(rf, cx - 42 * s, by - 90 * s, cx - 26 * s, by - 110 * s, cx + 26 * s, by - 110 * s, cx + 42 * s, by - 90 * s, cx + 26 * s, by - 95 * s, cx - 26 * s, by - 95 * s)
        disc(cx, by - 113 * s, 3.2f * s, Color.rgb(236, 196, 110))
    }
    private fun palm(x: Float, by: Float, s: Float, lean: Float) {
        stroke(K(110, 80, 50, .9f), 4 * s)
        val t = Path(); t.moveTo(x, by); t.quadTo(x + lean * .2f * s, by - 50 * s, x + lean * s, by - 90 * s); cv.drawPath(t, p)
        val tx = x + lean * s; val ty = by - 90 * s
        for (a in floatArrayOf(-160f, -125f, -95f, -60f, -25f, 10f, 170f)) leafShape(tx, ty, 46 * s, a, K(70, 130, 90, .92f))
        disc(tx - 3 * s, ty + 4 * s, 3 * s, K(110, 80, 50, .95f)); disc(tx + 3 * s, ty + 5 * s, 3 * s, K(110, 80, 50, .95f))
    }
    private fun sail(cx: Float, by: Float, s: Float, tint: Int) {
        fillPoly(K(70, 60, 60, .9f), cx - 18 * s, by, cx + 18 * s, by, cx + 12 * s, by + 7 * s, cx - 12 * s, by + 7 * s)
        fillPoly(tint, cx, by - 4 * s, cx, by - 44 * s, cx + 17 * s, by - 4 * s)
        fillPoly(K(255, 244, 226, .92f), cx - 2 * s, by - 4 * s, cx - 2 * s, by - 32 * s, cx - 15 * s, by - 4 * s)
        line(K(70, 60, 60, .9f), 1.2f * s, cx, by - 46 * s, cx, by)
    }
    private fun boat(cx: Float, by: Float, s: Float) {
        fillPoly(K(98, 70, 45, .95f), cx - 34 * s, by - 8 * s, cx - 24 * s, by + 4 * s, cx + 24 * s, by + 4 * s, cx + 36 * s, by - 9 * s, cx + 24 * s, by - 3 * s, cx - 24 * s, by - 3 * s)
        fillOval(K(150, 112, 70, .95f), cx - 14 * s, by - 20 * s, cx + 12 * s, by - 1 * s)
        line(K(98, 70, 45, .9f), 1.6f * s, cx + 16 * s, by - 4 * s, cx + 44 * s, by + 8 * s)
    }
    private fun tree(x: Float, by: Float, s: Float, col: Int) {
        line(K(100, 75, 50, .85f), 3 * s, x, by, x, by - 22 * s)
        disc(x, by - 30 * s, 15 * s, col); disc(x - 11 * s, by - 23 * s, 11 * s, col); disc(x + 11 * s, by - 24 * s, 11 * s, col)
    }
    private fun birds(col: Int, vararg b: Float) {
        stroke(col, 1.3f)
        var i = 0
        while (i < b.size) {
            val x = b[i]; val y = b[i + 1]; val s = b[i + 2]
            val pa = Path(); pa.moveTo(x - s, y); pa.quadTo(x - s / 2, y - s * .6f, x, y); pa.quadTo(x + s / 2, y - s * .6f, x + s, y)
            cv.drawPath(pa, p); i += 3
        }
    }
    /** petals: x, y, cỡ, góc (radian). */
    private fun petals(col: Int, vararg b: Float) {
        var i = 0
        while (i < b.size) {
            cv.save(); cv.translate(b[i], b[i + 1]); cv.rotate(Math.toDegrees(b[i + 3].toDouble()).toFloat())
            fillOval(col, -b[i + 2], -b[i + 2] * .55f, b[i + 2], b[i + 2] * .55f); cv.restore(); i += 4
        }
    }
    private fun lotus(cx: Float, cy: Float, s: Float) {
        for (ang in floatArrayOf(-70f, -35f, 0f, 35f, 70f)) {
            cv.save(); cv.translate(cx, cy); cv.rotate(ang)
            fillOval(K(255, 175, 205, .88f), -.2f * s, -s, .2f * s, 0f)
            strokeOval(K(255, 240, 245, 1f), 1f, -.2f * s, -s, .2f * s, 0f)
            cv.restore()
        }
        disc(cx, cy - .15f * s, .09f * s, Color.rgb(255, 206, 90))
    }
    private fun pad(cx: Float, cy: Float, rx: Float, ry: Float) {
        fillOval(K(96, 170, 120, .68f), cx - rx, cy - ry, cx + rx, cy + ry)
        strokeOval(K(200, 240, 210, .8f), 1f, cx - rx, cy - ry, cx + rx, cy + ry)
    }
    private fun water(w: Float, h: Float, top: Float, c0: Int, c1: Int) {
        band(w, h * top, h, c0, c1)
        fill(K(255, 255, 255, .18f))
        for (k in 0..6) { val y = h * top + 14f + k * (h * (1 - top) - 14f) / 7f; cv.drawRect(0f, y, w, y + 3f, p) }
    }
    private fun ripples(w: Float, h: Float, y0: Float) {
        for (k in 0..3) line(K(255, 255, 255, .35f), 1f, w * (.32f + k * .03f), h * (y0 + k * .025f), w * (.78f - k * .03f), h * (y0 + k * .025f))
    }
    private fun edge(w: Float, h: Float) {
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, 0f, 0f, h * .14f, K(246, 236, 214, .95f), K(246, 236, 214, 0f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h * .14f, p)
        p.shader = LinearGradient(0f, h * .86f, 0f, h, K(246, 236, 214, 0f), K(246, 236, 214, .95f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, h * .86f, w, h, p); p.shader = null
    }

    override fun onDraw(canvas: Canvas) {
        cv = canvas
        val w = width / den; val h = height / den
        cv.save(); cv.scale(den, den); cv.clipRect(0f, 0f, w, h)
        when (theme) { 0 -> s0(w, h); 1 -> s1(w, h); 2 -> s2(w, h); 3 -> s3(w, h); 4 -> s4(w, h); 5 -> s5(w, h); else -> s6(w, h) }
        edge(w, h)
        cv.restore()
    }

    private fun a(r: Int, g: Int, b: Int, al: Int) = Color.argb(al, r, g, b)

    private fun s0(w: Float, h: Float) {
        glow(w * .7f, h * .3f, w * .3f, 255, 214, 150, .5f)
        ridge(w, h, a(170, 205, 200, 60), .5f, .3f, .4f, .22f, .38f, .26f, .42f, .5f)
        ridge(w, h, a(150, 190, 170, 85), .6f, .38f, .55f, .3f, .52f, .36f, .5f, .55f)
        ridge(w, h, a(100, 160, 130, 100), .68f, .55f, .68f, .55f, .66f, .62f)
        for (i in 0..5) disc(w * (.02f + i * .055f), h * .6f + (i % 2) * 6, 16f + (i % 3) * 4, a(70, 140, 100, 120))
        for (i in 0..4) disc(w * (.78f + i * .055f), h * .58f + (i % 2) * 6, 16f + (i % 3) * 4, a(70, 140, 100, 120))
        mist(w, h, .42f, .37f); mist(w, h, .58f, .37f)
        water(w, h, .76f, a(190, 225, 215, 120), a(140, 200, 190, 190))
        pavilion(w * .17f, h * .7f, .78f, Color.rgb(40, 120, 95))
        ripples(w, h, .86f)
        pad(w * .86f, h * .9f, 32f, 11f); pad(w * .96f, h * .84f, 22f, 8f); pad(w * .07f, h * .93f, 26f, 9f); pad(w * .62f, h * .95f, 20f, 7f)
        lotus(w * .88f, h * .88f, 34f); lotus(w * .95f, h * .82f, 24f); lotus(w * .08f, h * .91f, 22f)
        birds(K(80, 100, 90, .6f), w * .5f, h * .16f, 8f, w * .58f, h * .22f, 6f)
    }

    private fun s1(w: Float, h: Float) {
        glow(w * .72f, h * .28f, w * .32f, 255, 240, 214, .55f)
        ridge(w, h, a(160, 190, 195, 70), .55f, .18f, .5f, .26f, .56f, .14f, .5f, .34f, .6f)
        ridge(w, h, a(120, 165, 155, 95), .66f, .42f, .62f, .44f, .66f, .38f, .64f, .5f)
        mist(w, h, .42f, .43f)
        ridge(w, h, a(90, 150, 115, 115), .74f, .66f, .72f, .64f, .74f, .68f)
        mist(w, h, .62f, .39f)
        water(w, h, .72f, a(196, 228, 224, 120), a(120, 190, 190, 195))
        boat(w * .5f, h * .8f, .95f)
        ripples(w, h, .9f)
        bamboo(w * .045f, 0f, h * .74f, 6f, K(110, 170, 110, .88f), K(70, 140, 90, .85f))
        bamboo(w * .11f, 0f, h * .7f, 5f, K(130, 185, 120, .82f), K(86, 150, 100, .8f))
        bamboo(w * .17f, 0f, h * .64f, 4f, K(150, 195, 130, .75f), K(100, 160, 110, .75f))
        bamboo(w * .95f, h * .36f, h * .82f, 5f, K(110, 170, 110, .88f), K(70, 140, 90, .85f))
        bamboo(w * .9f, h * .46f, h * .82f, 4f, K(140, 190, 125, .8f), K(90, 155, 105, .8f))
        pad(w * .78f, h * .93f, 30f, 10f); pad(w * .3f, h * .95f, 22f, 7f)
        lotus(w * .78f, h * .91f, 28f)
        birds(K(70, 90, 90, .6f), w * .62f, h * .16f, 9f, w * .7f, h * .22f, 7f, w * .55f, h * .24f, 6f)
    }

    private fun s2(w: Float, h: Float) {
        glow(w * .72f, h * .3f, w * .34f, 255, 205, 190, .5f)
        ridge(w, h, a(180, 200, 200, 65), .5f, .3f, .42f, .2f, .4f, .3f, .46f, .5f)
        ridge(w, h, a(140, 185, 150, 95), .58f, .44f, .56f, .4f, .55f, .46f, .58f)
        mist(w, h, .5f, .39f)
        ridge(w, h, a(170, 205, 100, 140), .7f, .62f, .68f, .6f, .7f, .64f)
        for (k in 0..8) {
            val y = h * .68f + k * (h * .32f) / 9f
            fillRect(if (k % 2 == 1) a(176, 214, 96, 70) else a(120, 176, 80, 60), 0f, y, w, y + (h * .32f) / 9f)
        }
        fill(K(238, 220, 176, .85f))
        val pt = Path(); pt.moveTo(w * .74f, h * .66f); pt.quadTo(w * .52f, h * .8f, w * .78f, h * .9f); pt.quadTo(w * .9f, h * .96f, w * .88f, h)
        pt.lineTo(w, h); pt.quadTo(w * 1.02f, h * .9f, w * .9f, h * .84f); pt.quadTo(w * .66f, h * .76f, w * .8f, h * .66f); pt.close(); cv.drawPath(pt, p)
        hut(w * .24f, h * .72f, 1.05f)
        tree(w * .4f, h * .7f, .8f, K(86, 150, 96, .7f)); tree(w * .05f, h * .72f, .9f, K(86, 150, 96, .7f))
        line(K(110, 72, 50, .9f), 4f, w * .92f, h * .74f, w * .92f, h * .46f)
        for (q in arrayOf(floatArrayOf(.92f, .38f, 24f), floatArrayOf(.84f, .45f, 18f), floatArrayOf(1f, .44f, 18f), floatArrayOf(.88f, .32f, 15f), floatArrayOf(.97f, .34f, 14f)))
            disc(w * q[0], h * q[1], q[2], K(255, 170, 195, .82f))
        for (q in arrayOf(floatArrayOf(.9f, .4f), floatArrayOf(.85f, .46f), floatArrayOf(.98f, .42f), floatArrayOf(.93f, .34f), floatArrayOf(.87f, .33f)))
            blossom(w * q[0], h * q[1], 5.5f, K(255, 214, 226, .95f), Color.rgb(255, 190, 90))
        branch(-6f, h * .02f, w * .2f, 0f, w * .44f, h * .2f, 3.2f, K(110, 72, 50, .95f),
            arrayOf(floatArrayOf(.15f, 1f, 6f, 10f), floatArrayOf(.3f, 1.1f, 4f, 12f), floatArrayOf(.5f, 1f, 2f, 12f), floatArrayOf(.7f, 1f, -4f, 10f), floatArrayOf(.88f, .9f, -6f, 8f), floatArrayOf(.4f, .9f, 8f, -8f)),
            8f, K(255, 206, 70, .95f), Color.rgb(214, 120, 40))
        petals(K(255, 200, 215, .85f), w * .5f, h * .3f, 4f, .5f, w * .6f, h * .42f, 3.5f, 1.2f, w * .35f, h * .5f, 3.5f, 2.2f, w * .7f, h * .56f, 3f, .2f, w * .2f, h * .45f, 3f, 1.6f)
        birds(K(90, 90, 80, .55f), w * .6f, h * .16f, 8f, w * .67f, h * .21f, 6f)
    }

    private fun s3(w: Float, h: Float) {
        glow(w * .68f, h * .34f, w * .34f, 255, 196, 150, .59f)
        disc(w * .68f, h * .34f, w * .1f, K(255, 222, 190, .55f))
        ridge(w, h, a(190, 170, 205, 75), .52f, .3f, .44f, .22f, .4f, .3f, .44f, .5f)
        ridge(w, h, a(170, 150, 185, 90), .62f, .48f, .6f, .44f, .58f, .5f, .6f)
        mist(w, h, .5f, .43f)
        ridge(w, h, a(205, 140, 70, 110), .72f, .64f, .7f, .62f, .72f, .66f)
        val cols = intArrayOf(K(230, 130, 50, .85f), K(210, 90, 45, .85f), K(240, 170, 70, .85f))
        for (i in 0..1) tree(w * (.03f + i * .07f), h * (.74f + (i % 2) * .02f), 1.05f + (i % 3) * .12f, cols[i % 3])
        for (i in 0..1) tree(w * (.5f + i * .07f), h * (.72f + (i % 2) * .02f), .9f, cols[(i + 2) % 3])
        for (i in 0..3) tree(w * (.8f + i * .07f), h * (.72f + (i % 2) * .02f), .95f + (i % 3) * .1f, cols[(i + 1) % 3])
        water(w, h, .78f, a(214, 200, 222, 120), a(170, 160, 205, 200))
        pavilion(w * .22f, h * .8f, .8f, Color.rgb(150, 60, 50))
        ripples(w, h, .92f)
        pad(w * .84f, h * .9f, 30f, 10f); pad(w * .12f, h * .94f, 24f, 8f); lotus(w * .85f, h * .88f, 26f)
        stroke(K(100, 66, 46, .95f), 3f)
        val br = Path(); br.moveTo(-6f, h * .04f); br.quadTo(w * .2f, h * .02f, w * .42f, h * .2f); cv.drawPath(br, p)
        val lv = arrayOf(floatArrayOf(.08f, .06f), floatArrayOf(.16f, .08f), floatArrayOf(.24f, .1f), floatArrayOf(.32f, .14f), floatArrayOf(.4f, .19f), floatArrayOf(.12f, .14f), floatArrayOf(.22f, .17f), floatArrayOf(.3f, .22f), floatArrayOf(.04f, .12f))
        val lc = intArrayOf(K(226, 96, 40, .95f), K(238, 150, 48, .95f), K(200, 64, 40, .95f))
        for ((i, q) in lv.withIndex()) for (k in 0..4) leafShape(w * q[0], h * q[1], 13f, (k * 72 - 90 + i * 14).toFloat(), lc[i % 3])
        petals(K(224, 110, 48, .85f), w * .52f, h * .28f, 5f, .6f, w * .62f, h * .5f, 4.5f, 1.5f, w * .3f, h * .55f, 4.5f, 2.4f, w * .74f, h * .62f, 4f, .9f)
        birds(K(90, 80, 100, .55f), w * .58f, h * .14f, 8f)
    }

    private fun s4(w: Float, h: Float) {
        glow(w * .72f, h * .4f, w * .42f, 255, 190, 90, .65f)
        disc(w * .72f, h * .4f, w * .075f, K(255, 214, 130, .75f))
        ridge(w, h, a(200, 180, 150, 70), .5f, .38f, .46f, .3f, .44f, .36f, .48f, .52f)
        ridge(w, h, a(150, 170, 110, 95), .6f, .5f, .58f, .46f, .58f, .52f, .6f)
        mist(w, h, .54f, .45f)
        ridge(w, h, a(230, 190, 90, 150), .68f, .62f, .66f, .6f, .68f, .64f)
        for (k in 0..9) {
            val y = h * .66f + k * (h * .34f) / 10f
            fillRect(if (k % 2 == 1) a(236, 196, 84, 80) else a(190, 160, 60, 70), 0f, y, w, y + (h * .34f) / 10f)
        }
        stroke(K(96, 70, 48, .95f), 9f)
        val tr = Path(); tr.moveTo(w * .12f, h * .78f); tr.quadTo(w * .13f, h * .6f, w * .1f, h * .46f); cv.drawPath(tr, p)
        for (q in arrayOf(floatArrayOf(.1f, .38f, 34f), floatArrayOf(.02f, .46f, 26f), floatArrayOf(.2f, .44f, 28f), floatArrayOf(.12f, .5f, 30f), floatArrayOf(.26f, .52f, 18f)))
            disc(w * q[0], h * q[1], q[2], K(70, 130, 80, .88f))
        for (x in floatArrayOf(.15f, .19f, .06f)) line(K(96, 70, 48, .6f), 1.4f, w * x, h * .5f, w * x, h * .62f)
        hut(w * .36f, h * .74f, .8f)
        buffalo(w * .72f, h * .82f, 1.1f)
        for (i in 0..3) {
            val x0 = -4f + i * 10f; val ang = i * 6f
            val ex = w * (.24f + i * .03f); val ey = h * (.14f + i * .02f); val cx = x0 + w * .1f; val cy = h * .02f + i * 3f
            stroke(K(150, 170, 70, .9f), 1.6f)
            val st = Path(); st.moveTo(x0, h * .18f); st.quadTo(cx, cy, ex, ey); cv.drawPath(st, p)
            for (k in 0..8) {
                val q = qpt(x0, h * .18f, cx, cy, ex, ey, .35f + k * .07f)
                leafShape(q[0], q[1], 10f, -40f + k * 4 + ang, K(226, 176, 60, .95f))
                leafShape(q[0], q[1], 9f, 40f + k * 3, K(226, 176, 60, .9f))
            }
        }
        birds(K(110, 80, 60, .6f), w * .5f, h * .15f, 8f, w * .58f, h * .22f, 6f, w * .44f, h * .24f, 6f)
    }

    private fun s5(w: Float, h: Float) {
        glow(w * .7f, h * .3f, w * .3f, 255, 210, 200, .5f)
        ridge(w, h, a(160, 190, 185, 70), .5f, .3f, .42f, .2f, .4f, .3f, .46f, .5f)
        ridge(w, h, a(120, 170, 140, 100), .6f, .46f, .58f, .42f, .56f, .5f, .6f)
        mist(w, h, .5f, .43f)
        ridge(w, h, a(130, 185, 110, 130), .72f, .66f, .7f, .64f, .72f, .68f)
        fillRect(K(110, 170, 100, .35f), 0f, h * .7f, w, h)
        fillPoly(K(220, 205, 180, .9f), w * .14f, h * .78f, w * .28f, h * .78f, w * .44f, h, w * -.02f, h)
        for (k in 1..4) { val y = h * .78f + k * h * .044f; val f = k / 5f; line(K(160, 140, 110, .7f), 1f, w * (.14f - .16f * f), y, w * (.28f + .16f * f), y) }
        gate(w * .21f, h * .78f, 1.15f)
        tree(w * .5f, h * .76f, .95f, K(86, 150, 96, .7f)); tree(w * .88f, h * .74f, .9f, K(86, 150, 96, .7f))
        for (x in floatArrayOf(.72f, .8f, .88f)) {
            line(K(110, 70, 50, .7f), 1f, w * x, 0f, w * x, h * .1f)
            fillOval(K(214, 52, 44, .95f), w * x - 8, h * .1f, w * x + 8, h * .1f + 20)
            fillRect(Color.rgb(236, 196, 110), w * x - 3, h * .1f - 2, w * x + 3, h * .1f + 1)
        }
        branch(-6f, h * .03f, w * .2f, 0f, w * .5f, h * .22f, 3.4f, K(100, 66, 46, .95f),
            arrayOf(floatArrayOf(.12f, 1.1f, 5f, 12f), floatArrayOf(.26f, 1.2f, 3f, 14f), floatArrayOf(.42f, 1.1f, 1f, 14f), floatArrayOf(.58f, 1.1f, -3f, 12f), floatArrayOf(.74f, 1f, -6f, 10f), floatArrayOf(.9f, .9f, -6f, 8f), floatArrayOf(.34f, .9f, 9f, -8f), floatArrayOf(.5f, .85f, 10f, -6f)),
            8.5f, K(255, 190, 212, .97f), Color.rgb(255, 150, 90))
        petals(K(255, 190, 212, .9f), w * .6f, h * .3f, 4.5f, .4f, w * .52f, h * .5f, 4f, 1.4f, w * .7f, h * .56f, 4f, 2.2f, w * .3f, h * .58f, 3.5f, .9f, w * .78f, h * .4f, 3.5f, 1.8f)
        birds(K(90, 80, 80, .55f), w * .62f, h * .16f, 8f, w * .7f, h * .2f, 6f)
    }

    private fun s6(w: Float, h: Float) {
        band(w, h * .1f, h * .7f, K(255, 214, 170, 0f), K(255, 196, 150, .5f))
        glow(w * .64f, h * .52f, w * .46f, 255, 170, 100, .59f)
        disc(w * .64f, h * .5f, w * .095f, K(255, 200, 130, .88f))
        ridge(w, h, a(150, 160, 190, 85), .58f, .5f, .56f, .46f, .58f, .52f, .6f)
        ridge(w, h, a(110, 130, 165, 100), .62f, .58f, .62f, .57f, .63f)
        mist(w, h, .6f, .39f)
        band(w, h * .62f, h, K(250, 190, 150, .55f), K(70, 130, 180, .78f))
        for (k in 0..7) { val wd = w * (.14f - k * .012f); fillRect(K(255, 214, 150, .6f), w * .64f - wd / 2, h * (.64f + k * .035f), w * .64f + wd / 2, h * (.64f + k * .035f) + 3.2f) }
        for (k in 0..6) { val x = w * (if (k % 2 == 1) .05f else .3f); val y = h * (.66f + k * .045f); fillRect(K(255, 255, 255, .22f), x, y, x + w * .28f, y + 2f) }
        sail(w * .3f, h * .7f, 1f, K(236, 140, 90, .95f)); sail(w * .82f, h * .66f, .7f, K(226, 120, 80, .95f)); sail(w * .5f, h * .78f, .55f, K(240, 160, 110, .95f))
        fillPoly(K(88, 92, 110, .95f), 0f, h * .96f, 0f, h * .82f, w * .06f, h * .78f, w * .14f, h * .86f, w * .2f, h * .96f)
        palm(w * .07f, h * .8f, 1.05f, 26f)
        fillPoly(K(88, 92, 110, .95f), w, h * .98f, w, h * .88f, w * .92f, h * .9f, w * .86f, h * .98f)
        birds(K(110, 70, 70, .7f), w * .5f, h * .2f, 9f, w * .6f, h * .14f, 7f, w * .42f, h * .26f, 6f, w * .7f, h * .24f, 6f)
    }
}
