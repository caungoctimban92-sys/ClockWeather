package com.example.clockweather

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.BitmapFactory
import android.view.View

/** (Giữ để MainActivity gọi không lỗi.) */
object LiquidLight {
    fun start(c: Context) {}
    fun stop() {}
}

/** Ảnh nền app đã làm mờ sẵn, để mỗi thẻ kính "nhìn xuyên" qua và lấy màu nền phía sau. */
object GlassBackdrop {
    var bmp: Bitmap? = null
    val views = java.util.WeakHashMap<View, Boolean>()
    private var pending = false
    private val vis = android.graphics.Rect()
    /**
     * Vẽ lại các thẻ kính lấy màu nền phía sau. Khi cuộn: gộp nhiều lần báo cuộn trong cùng một khung hình thành một lần,
     * và chỉ vẽ lại thẻ đang thấy trên màn hình (thẻ khuất sẽ được vẽ lại khi cuộn tới). force = vẽ lại tất cả (đổi giao diện, đổi nền).
     */
    fun invalidateAll(force: Boolean = false) {
        if (force) { pending = false; for (v in views.keys.toList()) if (v.isShown) v.invalidate(); return }
        if (pending) return
        pending = true
        android.view.Choreographer.getInstance().postFrameCallback {
            pending = false
            for (v in views.keys.toList()) if (v.isShown && v.getGlobalVisibleRect(vis)) v.invalidate()
        }
    }
    var bgView: View? = null
    private val loc = IntArray(2)

    fun build(bg: android.widget.ImageView, scrim: Int) {
        val w = bg.width; val h = bg.height
        val dr = bg.drawable?.constantState?.newDrawable()?.mutate() ?: bg.drawable
        if (w <= 0 || h <= 0 || dr == null) return
        bgView = bg
        val sw = (w / 8).coerceAtLeast(16); val sh = (h / 8).coerceAtLeast(16)
        val small = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
        val c = Canvas(small)
        if (dr.intrinsicWidth <= 0 || dr.intrinsicHeight <= 0) {
            dr.mutate().setBounds(0, 0, sw, sh); dr.draw(c)
        } else {
            val iw = dr.intrinsicWidth; val ih = dr.intrinsicHeight
            val s = maxOf(sw / iw.toFloat(), sh / ih.toFloat())
            val dw = (iw * s).toInt(); val dh = (ih * s).toInt()
            val l = (sw - dw) / 2; val t = (sh - dh) / 2
            dr.mutate().setBounds(l, t, l + dw, t + dh); dr.draw(c)
        }
        c.drawColor(Color.argb(scrim * 255 / 100, 0, 0, 0))
        boxBlur(small, 3); boxBlur(small, 3)
        bmp = small
    }

    private fun boxBlur(b: Bitmap, r: Int) {
        val w = b.width; val h = b.height
        val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)
        for (pass in 0..1) {
            val src = if (pass == 0) px else tmp; val dst = if (pass == 0) tmp else px
            val len = if (pass == 0) w else h; val cnt = if (pass == 0) h else w
            for (line in 0 until cnt) {
                for (i in 0 until len) {
                    var a = 0; var rr = 0; var g = 0; var bb = 0; var n = 0
                    for (k in -r..r) {
                        val j = (i + k).coerceIn(0, len - 1)
                        val p = if (pass == 0) src[line * w + j] else src[j * w + line]
                        a += p ushr 24; rr += (p shr 16) and 255; g += (p shr 8) and 255; bb += p and 255; n++
                    }
                    val o = (a / n shl 24) or (rr / n shl 16) or (g / n shl 8) or (bb / n)
                    if (pass == 0) dst[line * w + i] = o else dst[i * w + line] = o
                }
            }
        }
        b.setPixels(px, 0, w, 0, 0, w, h)
    }

    /** Vẽ phần nền mờ nằm dưới view, đã clip theo thẻ. */
    fun drawBehind(c: Canvas, v: View?, clip: Path, p: Paint, w: Float, h: Float, zoom: Float = 1f, dx: Float = 0f, dy: Float = 0f, hole: Path? = null) {
        if (v == null) return
        val b = bmp ?: return; val bg = bgView ?: return
        val a = IntArray(2); val o = IntArray(2)
        v.getLocationOnScreen(a); bg.getLocationOnScreen(o)
        c.save(); c.clipPath(clip)
        if (hole != null) c.clipPath(hole, Region.Op.DIFFERENCE)
        if (zoom != 1f) c.scale(zoom, zoom, w / 2f, h / 2f)
        c.translate((o[0] - a[0]).toFloat() + dx, (o[1] - a[1]).toFloat() + dy)
        c.drawBitmap(b, null, RectF(0f, 0f, bg.width.toFloat(), bg.height.toFloat()), p)
        c.restore()
    }
}


/** Kính lỏng 3D thật (Android 13+): khúc xạ + tán sắc ở mép, đèn chiếu tạo khối, viền sáng — viết bằng AGSL. */
object GlassAgsl {
    @Volatile var failed = false
    const val SRC = """
uniform shader bg;
uniform float2 size;
uniform float radius;
uniform float bevel;
uniform float dens;

float3 satur(float3 c, float s) { float l = dot(c, float3(0.299, 0.587, 0.114)); return mix(float3(l), c, s); }

half4 main(float2 p) {
  float2 c = size * 0.5;
  float2 q = abs(p - c) - (size * 0.5 - float2(radius));
  float sd = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius;
  float d = -sd;
  if (d < -1.0) { return half4(0.0); }
  float2 s = sign(p - c);
  float2 n2;
  if (q.x > 0.0 || q.y > 0.0) { n2 = normalize(max(q, float2(0.0))); }
  else { if (q.x > q.y) { n2 = float2(1.0, 0.0); } else { n2 = float2(0.0, 1.0); } }
  n2 = n2 * s;
  float t = clamp(d / bevel, 0.0, 1.0);
  float e = 1.0 - t;
  float3 n3 = normalize(float3(n2 * pow(e, 1.5) * 1.7, 1.0));
  float off = e * e * bevel * 1.1;
  float3 col;
  col.r = bg.eval(p + n2 * off * 0.92).r;
  col.g = bg.eval(p + n2 * off * 1.00).g;
  col.b = bg.eval(p + n2 * off * 1.10).b;
  col = satur(col, 1.45) * 1.12 + float3(0.035);
  col = mix(col, float3(1.0), 0.05);
  float3 L = normalize(float3(-0.55, -0.75, 0.55));
  float3 L2 = normalize(float3(0.55, 0.75, 0.45));
  float3 V = float3(0.0, 0.0, 1.0);
  float sp = pow(max(dot(n3, normalize(L + V)), 0.0), 28.0);
  float sp2 = pow(max(dot(n3, normalize(L2 + V)), 0.0), 24.0);
  float fres = pow(1.0 - n3.z, 2.2);
  float ink = smoothstep(0.0, 1.0, e);
  col += float3(1.0) * (sp * 0.95 + sp2 * 0.55) * ink;
  float2 tl = normalize(float2(-0.6, -0.8));
  float2 br = normalize(float2(0.6, 0.8));
  col += float3(1.0) * fres * 0.30 * (0.55 + 0.45 * dot(n2, tl));
  float shd = smoothstep(0.1, 0.6, e) * max(dot(n2, br), 0.0);
  col *= 1.0 - 0.20 * shd;
  float rim = 1.0 - smoothstep(0.0, 1.7 * dens, d);
  col += float3(1.0) * rim * (0.35 + 0.40 * max(dot(n2, tl), 0.0) + 0.25 * max(dot(n2, br), 0.0));
  float gy = clamp(1.0 - p.y / (size.y * 0.42), 0.0, 1.0);
  float gx = smoothstep(0.0, radius * 0.9, d);
  col += float3(1.0) * gy * gy * 0.13 * gx;
  float a = smoothstep(-1.0, 1.0, d);
  col = min(col, float3(1.0));
  return half4(half3(col * a), half(a));
}
"""
}

/** Kiểu kính đang dùng: false = Liquid Glass 3D (mặc định, giao diện cũ), true = Liquid Glass WebGL. */
object GlassStyle {
    /** 0 = Liquid Glass 3D, 1 = Liquid Glass WebGL, 2 = Liquid Glass Slab, 3 = Liquid Glass Clear (trong suốt 100%), 4 = Tết 2027 (mặc định). */
    @Volatile var mode = TET
    const val TET = 4
    /** true với mọi kiểu "kính trong" (WebGL và Slab). */
    val webgl: Boolean get() = mode in 1..3
    /** Kính trong suốt 100%: không đổ bóng (bóng sẽ lộ qua kính). */
    val clear: Boolean get() = mode == 3
    fun load(c: Context) {
        // bản có giao diện Tết 2027: lần đầu mở sau khi cập nhật thì chuyển sang giao diện Tết (giao diện mặc định), sau đó theo lựa chọn của người dùng
        if (!Prefs.b(c, "tet2027_macdinh", false)) {
            Prefs.sp(c).edit().putInt("glass_style", TET).putBoolean("tet2027_macdinh", true).apply()
        }
        mode = Prefs.i(c, "glass_style", TET).coerceIn(0, TET)
    }
    fun save(c: Context, m: Int) { mode = m.coerceIn(0, TET); Prefs.sp(c).edit().putInt("glass_style", mode).apply() }
}

/** Kính "Liquid Glass Slab": tấm kính trong, góc squircle, viền sáng mảnh trên-dưới, hai cạnh bên đen cho nổi khối. Vẽ tay, không cần shader. */
object SlabGlass {
    fun squircle(l: Float, t: Float, r: Float, b: Float, rad: Float, n: Double): Path {
        val p = Path()
        val steps = 16
        var first = true
        fun quarter(cx: Float, cy: Float, sx: Int, sy: Int, fx: Boolean) {
            for (i in 0..steps) {
                val k = i.toDouble() / steps
                val ang = (Math.PI / 2) * (if (fx) k else 1 - k)
                val x = cx + sx * rad * Math.pow(Math.abs(Math.cos(ang)), 2.0 / n).toFloat()
                val y = cy + sy * rad * Math.pow(Math.abs(Math.sin(ang)), 2.0 / n).toFloat()
                if (first) { p.moveTo(x, y); first = false } else p.lineTo(x, y)
            }
        }
        quarter(l + rad, t + rad, -1, -1, true)
        quarter(r - rad, t + rad, 1, -1, false)
        quarter(r - rad, b - rad, 1, 1, true)
        quarter(l + rad, b - rad, -1, 1, false)
        p.close()
        return p
    }

    /** Vẽ vào vùng (0,0,w,h). side = độ đậm hai viền đen bên (0..1): khung lớn đậm, khung nhỏ nhạt. */
    fun draw(c: Canvas, w: Float, h: Float, d: Float, radiusDp: Float, tint: Int, p: Paint) {
        val m = 2f * d
        val mn = minOf(w, h)
        val rad = minOf(radiusDp * d, mn / 2f - m)
        val stadium = rad * 2f >= mn * 0.8f
        val path = squircle(m, m, w - m, h - m, rad.coerceAtLeast(2f), if (stadium) 2.15 else 2.7)
        val side = (0.3f + 0.6f * ((mn / d - 40f) / 80f).coerceIn(0f, 1f))
        val sa = { a: Float -> ((a * side).coerceIn(0f, 1f) * 255).toInt() shl 24 }
        p.style = Paint.Style.FILL; p.color = -1
        p.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(0x33101A2C, 0x1A101A2C, 0x2C101A2C), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(path, p)
        if (tint != 0) { p.shader = null; p.color = tint; c.drawPath(path, p) }
        c.save(); c.clipPath(path)
        p.style = Paint.Style.STROKE; p.shader = null
        p.strokeWidth = 10f * d; p.color = 0x14000000; c.drawPath(path, p)
        p.strokeWidth = 4f * d; p.color = 0x0F000000; c.drawPath(path, p)
        p.strokeWidth = 3.5f * d
        p.color = -1
        p.shader = LinearGradient(0f, 0f, w, h, intArrayOf(0x38FFFFFF, 0x10FFFFFF, 0x00FFFFFF, 0x30FFFFFF), floatArrayOf(0f, .35f, .65f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(path, p)
        c.restore()
        p.shader = null; p.strokeWidth = 2f * d; p.color = 0x66000000
        c.drawPath(path, p)
        p.color = -1
        p.strokeWidth = 1.8f * d
        p.shader = LinearGradient(0f, 0f, w, h, intArrayOf(0x59FFFFFF, 0x38FFFFFF, 0x38FFFFFF, 0x66FFFFFF), floatArrayOf(0f, .4f, .65f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(path, p)
        p.strokeWidth = 0.7f * d
        p.shader = LinearGradient(0f, 0f, w, h, intArrayOf(0xFFFFFFFF.toInt(), 0xD9FFFFFF.toInt(), 0xD9FFFFFF.toInt(), 0xFFFFFFFF.toInt()), floatArrayOf(0f, .4f, .65f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(path, p)
        // hai viền bên đen
        val e = minOf(0.09f, 14f * d / w)
        p.strokeWidth = 1.5f * d
        p.color = -1
        p.shader = LinearGradient(0f, 0f, w, 0f,
            intArrayOf(sa(.9f), sa(.8f), 0, 0, sa(.8f), sa(.9f)),
            floatArrayOf(0f, e * .4f, e, 1f - e, 1f - e * .4f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(path, p)
        p.shader = null
    }
}

/** Kính "Liquid Glass WebGL" (Android 13+): kính trong, khúc xạ mỏng ở mép, tán sắc nhẹ, viền sáng mảnh. Bám theo bản v3 đã duyệt. */
object GlassAgslWeb {
    @Volatile var failed = false
    @Volatile var errs = 0
    const val SRC = """
uniform shader bg;
uniform float2 size;
uniform float radius;
uniform float depth;
uniform float dens;
uniform float4 tint;
uniform float dome;

float sdr(float2 p) {
  float2 q = abs(p - size * 0.5) - (size * 0.5 - float2(radius));
  return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius;
}

half4 main(float2 p) {
  float e = -sdr(p);
  if (e < -1.0) { return half4(0.0); }
  float2 g = float2(sdr(p + float2(1.0, 0.0)) - sdr(p - float2(1.0, 0.0)),
                    sdr(p + float2(0.0, 1.0)) - sdr(p - float2(0.0, 1.0)));
  float2 n = g / max(length(g), 0.0001);
  float f = clamp(1.0 - e / depth, 0.0, 1.0);
  float2 off = -n * pow(f, 2.6) * depth * 0.95;
  float ca = 0.10 + 0.45 * f;
  float3 col;
  col.r = bg.eval(p + off * (1.0 + ca * 0.5)).r;
  col.g = bg.eval(p + off).g;
  col.b = bg.eval(p + off * (1.0 - ca * 0.5)).b;
  col = mix(col, tint.rgb, tint.a);
  col = mix(col, float3(1.0), 0.015 + 0.05 * f);
  float2 L = normalize(float2(-0.6, -0.8));
  float ndl = dot(n, L);
  float rim = 1.0 - smoothstep(0.0, depth * 0.34, e);
  float sp = rim * (pow(max(ndl, 0.0), 1.5) * 1.0 + pow(max(-ndl, 0.0), 2.0) * 0.55);
  col += float3(sp);
  float line = 1.0 - smoothstep(0.0, 2.0 * dens, e);
  col += float3(0.85, 0.92, 0.95) * line * 0.55 * (0.5 + 0.5 * max(ndl, 0.0));
  col += float3(0.07) * (1.0 - smoothstep(0.0, depth * 1.4, e));
  col += float3(0.9) * pow(max(-ndl, 0.0), 3.0) * rim * 0.15;
  float2 lp = (p - size * 0.5) / (size * 0.5);
  float glow = 1.0 - smoothstep(0.0, 1.6, length(lp + float2(0.55, 0.65)));
  float up = 1.0 - smoothstep(-0.9, 0.15, lp.y);
  col += float3(glow * 0.06 + up * 0.025);
  col *= 1.0 - smoothstep(0.0, 1.4, dot(lp, float2(0.6, 0.8))) * 0.05;
  col += float3(1.0) * dome * (1.0 - smoothstep(0.0, 0.95, length(lp - float2(-0.35, -0.5)))) * 0.08;
  col *= 1.0 - dome * 0.12 * smoothstep(0.2, 1.3, dot(lp, float2(0.6, 0.8)));
  float a = smoothstep(-1.0, 1.0, e);
  col = min(col, float3(1.0));
  return half4(half3(col * a), half(a));
}
"""
}

/**
 * Kính lỏng bóng: nền mờ & đậm màu phía sau, thân kính, dải bóng phía trên, vệt phản chiếu chéo,
 * viền dày (sáng trên-trái, tối dưới-phải) — viết lại theo ảnh phác thảo đã duyệt.
 */
class LiquidGlassDrawable(private val density: Float, private val radiusDp: Float, private val tint: Int = 0, private val forceStyle: Int = -1, private val dome: Float = 0f) : Drawable() {
    /** Dùng khi drawable không gắn trực tiếp vào View (ví dụ vạch chọn của TabLayout). */
    var hostView: View? = null
    private var rsW: Any? = null
    private val plainP = Paint(Paint.FILTER_BITMAP_FLAG)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bp = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply {
            setSaturation(1.5f)
            postConcat(ColorMatrix(floatArrayOf(1.06f, 0f, 0f, 0f, 2f, 0f, 1.06f, 0f, 0f, 2f, 0f, 0f, 1.06f, 0f, 2f, 0f, 0f, 0f, 1f, 0f)))
        })
    }
    private val rect = RectF()
    private val path = Path()
    private val hole = Path()
    private var rs: Any? = null
    private val agslPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val redP = bp2(true)
    private val blueP = bp2(false)
    private fun bp2(red: Boolean) = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        val m = ColorMatrix(floatArrayOf(
            if (red) 1f else 0f, 0f, 0f, 0f, 0f,
            0f, 0f, 0f, 0f, 0f,
            0f, 0f, if (red) 0f else 1f, 0f, 0f,
            0f, 0f, 0f, 0.55f, 0f))
        colorFilter = ColorMatrixColorFilter(m); xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    }

    private fun lin(x0: Float, y0: Float, x1: Float, y1: Float, cols: IntArray, pos: FloatArray? = null) =
        LinearGradient(x0, y0, x1, y1, cols, pos, Shader.TileMode.CLAMP)

    /** Giao diện Tết: -1 = tự chọn theo màu phủ (phủ đậm = nút đang chọn màu đỏ), hoặc một kiểu Tet.SURF_*. */
    var tetOverride = -1
    private val tetP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tetS = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val tetR = RectF()

    /** Kiểu nền Tết của thẻ này (null khi không ở giao diện Tết). */
    fun tetKind(): Int? {
        if (GlassStyle.mode != GlassStyle.TET) return null
        if (tetOverride >= 0) return tetOverride
        val a = tint ushr 24
        if (tint == 0 || a < 0x60) return Tet.SURF_CREAM
        val lum = (0.299 * ((tint shr 16) and 255) + 0.587 * ((tint shr 8) and 255) + 0.114 * (tint and 255)) / 255.0
        return if (lum > 0.25) Tet.SURF_RED else Tet.SURF_CREAM
    }

    override fun draw(c: Canvas) {
        val b = bounds
        if (b.width() < 4 || b.height() < 4) return
        val d = density
        if (GlassStyle.mode == GlassStyle.TET) {
            TetPainter.draw(c, b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(), d, radiusDp, tetKind() ?: Tet.SURF_CREAM, tetP, tetS, tetR)
            return
        }
        val w = b.width().toFloat(); val h = b.height().toFloat()
        val r = minOf(radiusDp * d, minOf(w, h) / 2f)
        rect.set(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        path.reset(); path.addRoundRect(rect, r, r, Path.Direction.CW)

        val mode = if (forceStyle >= 0) forceStyle else GlassStyle.mode
        if (mode == 2) {
            val host = hostView ?: (callback as? View)
            if (host != null) GlassBackdrop.views[host] = true
            c.save(); c.translate(b.left.toFloat(), b.top.toFloat())
            SlabGlass.draw(c, w, h, d, radiusDp, tint, p)
            c.restore()
            return
        }
        if (mode == 1) { drawWebgl(c, w, h, r); return }
        if (mode == 3) { drawClear(c, w, h, r); return }
        if (android.os.Build.VERSION.SDK_INT >= 33 && !GlassAgsl.failed) {
            val hv = callback as? View
            if (hv != null) GlassBackdrop.views[hv] = true
            if (hv != null && GlassBackdrop.bmp != null && drawAgsl(c, hv, w, h, r)) return
        }
        // 0) nền mờ, sáng & đậm màu lấy từ ảnh nền phía sau (có "nhìn xuyên")
        val host = callback as? View
        if (host != null) GlassBackdrop.views[host] = true
        val ringW = minOf(6f * d, minOf(w, h) * 0.2f)
        if (GlassBackdrop.bmp != null && host != null) {
            GlassBackdrop.drawBehind(c, host, path, bp, w, h, 1.04f)
        }

        if (tint != 0) { p.style = Paint.Style.FILL; p.shader = null; p.color = tint; c.drawRoundRect(rect, r, r, p) }
        // 1) lớp tối rất nhẹ để chữ trắng luôn đọc được
        p.style = Paint.Style.FILL; p.shader = null; p.color = 0x14000A1E
        c.drawRoundRect(rect, r, r, p)

        // 2) thân kính
        p.style = Paint.Style.FILL
        p.shader = lin(rect.left, rect.top, rect.right, rect.bottom, intArrayOf(0x30FFFFFF, 0x0CFFFFFF, 0x04FFFFFF, 0x1CFFFFFF), floatArrayOf(0f, .4f, .6f, 1f))
        c.drawRoundRect(rect, r, r, p)

        // 3) vệt phản chiếu chéo
        c.save(); c.clipPath(path)
        p.shader = lin(rect.left, rect.top, rect.left + w * 0.9f, rect.top + h * 0.9f, intArrayOf(0x00FFFFFF, 0x00FFFFFF, 0x40FFFFFF, 0x00FFFFFF), floatArrayOf(0f, .2f, .32f, .42f))
        c.drawRect(rect, p)
        c.restore()

        // 4) tối nhẹ ở đáy để thấy độ dày kính
        p.shader = lin(0f, rect.bottom - h * 0.4f, 0f, rect.bottom, intArrayOf(0x00000000, 0x26000000))
        c.save(); c.clipPath(path); c.drawRect(rect.left, rect.bottom - h * 0.4f, rect.right, rect.bottom, p); c.restore()

        // 5) viền: sáng trên-trái, mờ dưới-phải, kèm viền trong dày
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f * d
        p.shader = lin(rect.left, rect.top, rect.right, rect.bottom, intArrayOf(0x60FFFFFF, 0x10FFFFFF, 0x00FFFFFF, 0x30FFFFFF), floatArrayOf(0f, .35f, .65f, 1f))
        c.save(); c.clipPath(path)
        c.drawRoundRect(rect, r, r, p); c.restore()
        p.strokeWidth = 1.2f * d
        p.shader = lin(rect.left, rect.top, rect.right, rect.bottom, intArrayOf(0xF2FFFFFF.toInt(), 0x66FFFFFF, 0x4DFFFFFF, 0xA0FFFFFF.toInt()), floatArrayOf(0f, .4f, .65f, 1f))
        c.drawRoundRect(rect.left + .8f * d, rect.top + .8f * d, rect.right - .8f * d, rect.bottom - .8f * d, r, r, p)

        // 5b) bóng trong ở mép dưới-phải (tạo cảm giác khối dày)
        p.style = Paint.Style.STROKE; p.strokeWidth = 5f * d
        p.shader = lin(rect.left, rect.top, rect.right, rect.bottom, intArrayOf(0x00000000, 0x00000000, 0x00000000, 0x40000000), floatArrayOf(0f, .45f, .6f, 1f))
        c.save(); c.clipPath(path); c.drawRoundRect(rect, r, r, p); c.restore()
        // 5c) viền trong thứ hai + ánh sáng tụ ở đáy (độ dày của kính)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f * d
        p.shader = lin(rect.left, rect.top, rect.right, rect.bottom, intArrayOf(0x55FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x66FFFFFF), floatArrayOf(0f, .3f, .7f, 1f))
        val k = 3.5f * d
        c.drawRoundRect(rect.left + k, rect.top + k, rect.right - k, rect.bottom - k, maxOf(r - k, 2f), maxOf(r - k, 2f), p)
        val cb = minOf(14f * d, h * 0.3f)
        p.style = Paint.Style.FILL
        p.shader = lin(0f, rect.bottom - cb, 0f, rect.bottom, intArrayOf(0x00FFFFFF, 0x28FFFFFF))
        c.save(); c.clipPath(path); c.drawRect(rect.left, rect.bottom - cb, rect.right, rect.bottom, p); c.restore()
        // 6) dải bóng phía trên
        val th = minOf(h * 0.34f, 70f * d)
        p.style = Paint.Style.FILL
        p.shader = lin(0f, rect.top, 0f, rect.top + th, intArrayOf(0x30FFFFFF, 0x08FFFFFF, 0x00FFFFFF), floatArrayOf(0f, .6f, 1f))
        c.save(); c.clipPath(path); c.drawRect(rect.left, rect.top, rect.right, rect.top + th, p); c.restore()
        p.shader = null
    }

    /**
     * Liquid Glass Clear: bên trong trong suốt 100% (chỉ phủ màu khi có tint, vd. nút đang chọn, hộp thoại),
     * viền kính mảnh nhưng vẫn cong 3D: dải sáng hẹp mép trong, khuất sáng dưới-phải, tán sắc mảnh,
     * vạch tối mảnh nằm ngay trong vạch sáng ngoài (mép vát), điểm loá hai góc.
     */
    private fun drawClear(c: Canvas, w: Float, h: Float, r: Float) {
        val k = density * (if (radiusDp >= 40f) 0.55f else 0.85f) * minOf(1f, minOf(w, h) / (60f * density))
        val L = rect.left; val T = rect.top; val R = rect.right; val B = rect.bottom
        fun diag(cols: IntArray, pos: FloatArray) = lin(L, T, R, B, cols, pos)
        fun ring(e: Float, sw: Float) { val rr = maxOf(0f, r - e); c.drawRoundRect(L + e, T + e, R - e, B - e, rr, rr, p) }
        if (tint != 0) { p.style = Paint.Style.FILL; p.shader = null; p.color = tint; c.drawPath(path, p) }
        p.style = Paint.Style.STROKE; p.strokeJoin = Paint.Join.ROUND
        c.save(); c.clipPath(path)
        // mặt kính cong: dải sáng hẹp ở mép trong
        p.strokeWidth = 14f * k; p.shader = diag(intArrayOf(0x40FFFFFF, 0x0CFFFFFF, 0x04FFFFFF, 0x22FFFFFF), floatArrayOf(0f, .35f, .65f, 1f)); ring(0f, 0f)
        // khuất sáng dưới-phải
        p.strokeWidth = 7f * k; p.shader = diag(intArrayOf(0x00000000, 0x00000000, 0x0C000000, 0x30000000), floatArrayOf(0f, .5f, .75f, 1f)); ring(0f, 0f)
        // tán sắc mảnh
        p.strokeWidth = 2.2f * k; p.shader = diag(intArrayOf(0x38BFE8FF, 0x0CFFFFFF, 0x0CFFFFFF, 0x30FFE0C0), floatArrayOf(0f, .4f, .6f, 1f)); ring(3.2f * k, 0f)
        // vạch tối mảnh ngay trong vạch sáng → cảm giác mép vát cong
        p.strokeWidth = 0.9f * k; p.shader = diag(intArrayOf(0x28000000, 0x18000000, 0x18000000, 0x30000000), floatArrayOf(0f, .4f, .6f, 1f)); ring(2.1f * k, 0f)
        c.restore()
        // vạch sáng mép ngoài
        p.strokeWidth = 1.3f * k; p.shader = diag(intArrayOf(0xF2FFFFFF.toInt(), 0x8CFFFFFF.toInt(), 0x5CFFFFFF, 0xD9FFFFFF.toInt()), floatArrayOf(0f, .4f, .65f, 1f)); ring(0.9f * k, 0f)
        // điểm loá góc trên-trái và dưới-phải
        p.shader = null; p.strokeCap = Paint.Cap.ROUND
        val g = 2f * k
        p.strokeWidth = 2.2f * k; p.color = 0xEBFFFFFF.toInt()
        c.drawArc(L + g, T + g, L + g + r * 2, T + g + r * 2, 196f, 56f, false, p)
        p.strokeWidth = 1.6f * k; p.color = 0x96FFFFFF.toInt()
        c.drawArc(R - g - r * 2, B - g - r * 2, R - g, B - g, 16f, 56f, false, p)
        p.strokeCap = Paint.Cap.BUTT
    }

    private fun drawWebgl(c: Canvas, w: Float, h: Float, r: Float) {
        val host = hostView ?: (callback as? View)
        if (host != null) GlassBackdrop.views[host] = true
        if (android.os.Build.VERSION.SDK_INT >= 33 && !GlassAgslWeb.failed && c.isHardwareAccelerated && host != null && GlassBackdrop.bmp != null && drawAgslWeb(c, host, w, h, r)) return
        // Bản dự phòng (máy cũ): kính trong, viền sáng mảnh, quầng sáng góc trên-trái
        val d = density
        if (GlassBackdrop.bmp != null && host != null) GlassBackdrop.drawBehind(c, host, path, plainP, w, h, 1.0f)
        if (tint != 0) { p.style = Paint.Style.FILL; p.shader = null; p.color = tint; c.drawRoundRect(rect, r, r, p) }
        c.save(); c.clipPath(path)
        p.style = Paint.Style.FILL; p.shader = null; p.color = 0x08FFFFFF; c.drawRect(rect, p)
        p.shader = RadialGradient(rect.left + w * 0.22f, rect.top + h * 0.18f, maxOf(w, h) * 0.8f, 0x16FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawRect(rect, p)
        p.shader = lin(rect.left, rect.top, rect.right, rect.bottom, intArrayOf(0x00000000, 0x00000000, 0x12000000), floatArrayOf(0f, .55f, 1f))
        c.drawRect(rect, p)
        if (dome > 0f) {
            p.shader = RadialGradient(rect.left + w * 0.33f, rect.top + h * 0.25f, maxOf(w, h) * 0.5f, 0x20FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
            c.drawRect(rect, p)
            p.shader = lin(rect.left, rect.top, rect.right, rect.bottom, intArrayOf(0x00000000, 0x00000000, 0x1E000000), floatArrayOf(0f, .5f, 1f))
            c.drawRect(rect, p)
        }
        p.style = Paint.Style.STROKE; p.strokeWidth = 5f * d
        p.shader = lin(rect.left, rect.top, rect.right, rect.bottom, intArrayOf(0x30FFFFFF, 0x10FFFFFF, 0x00FFFFFF, 0x24FFFFFF), floatArrayOf(0f, .35f, .65f, 1f))
        c.drawRoundRect(rect, r, r, p)
        c.restore()
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.1f * d
        p.shader = lin(rect.left, rect.top, rect.right, rect.bottom, intArrayOf(0xE6FFFFFF.toInt(), 0x66FFFFFF, 0x55FFFFFF, 0xB0FFFFFF.toInt()), floatArrayOf(0f, .4f, .65f, 1f))
        c.drawRoundRect(rect.left + .6f * d, rect.top + .6f * d, rect.right - .6f * d, rect.bottom - .6f * d, r, r, p)
        p.shader = null
    }

    @androidx.annotation.RequiresApi(33)
    private fun drawAgslWeb(c: Canvas, host: View, w: Float, h: Float, r: Float): Boolean {
        try {
            val bmp = GlassBackdrop.bmp ?: return false
            val bgv = GlassBackdrop.bgView ?: return false
            val a = IntArray(2); val o = IntArray(2)
            host.getLocationOnScreen(a); bgv.getLocationOnScreen(o)
            val sh = (rsW as? RuntimeShader) ?: RuntimeShader(GlassAgslWeb.SRC).also { rsW = it }
            val bl = bounds.left; val bt = bounds.top
            val m = Matrix().apply {
                setScale(bgv.width / bmp.width.toFloat(), bgv.height / bmp.height.toFloat())
                postTranslate((o[0] - a[0] - bl).toFloat(), (o[1] - a[1] - bt).toFloat())
            }
            val bs = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(m) }
            sh.setInputShader("bg", bs)
            sh.setFloatUniform("size", w, h)
            sh.setFloatUniform("radius", r)
            val depthDp = if (radiusDp > 34f) 14f else 12f
            sh.setFloatUniform("depth", minOf(depthDp * density, minOf(w, h) * 0.3f))
            sh.setFloatUniform("dens", density)
            sh.setFloatUniform("tint", Color.red(tint) / 255f, Color.green(tint) / 255f, Color.blue(tint) / 255f, Color.alpha(tint) / 255f)
            sh.setFloatUniform("dome", dome)
            agslPaint.shader = sh
            c.save(); c.translate(bl.toFloat(), bt.toFloat())
            c.drawRect(0f, 0f, w, h, agslPaint)
            c.restore()
            GlassAgslWeb.errs = 0
            return true
        } catch (t: Throwable) {
            if (++GlassAgslWeb.errs > 40) GlassAgslWeb.failed = true
            return false
        }
    }

    @androidx.annotation.RequiresApi(33)
    private fun drawAgsl(c: Canvas, host: View, w: Float, h: Float, r: Float): Boolean {
        try {
            val bmp = GlassBackdrop.bmp ?: return false
            val bgv = GlassBackdrop.bgView ?: return false
            val a = IntArray(2); val o = IntArray(2)
            host.getLocationOnScreen(a); bgv.getLocationOnScreen(o)
            val sh = (rs as? RuntimeShader) ?: RuntimeShader(GlassAgsl.SRC).also { rs = it }
            val m = Matrix().apply {
                setScale(bgv.width / bmp.width.toFloat(), bgv.height / bmp.height.toFloat())
                postTranslate((o[0] - a[0]).toFloat(), (o[1] - a[1]).toFloat())
            }
            val bs = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(m) }
            sh.setInputShader("bg", bs)
            sh.setFloatUniform("size", w, h)
            sh.setFloatUniform("radius", r)
            val bevelDp = if (radiusDp > 34f) 12f else 16f
            sh.setFloatUniform("bevel", minOf(bevelDp * density, minOf(w, h) * 0.45f))
            sh.setFloatUniform("dens", density)
            agslPaint.shader = sh
            c.drawRect(0f, 0f, w, h, agslPaint)
            return true
        } catch (t: Throwable) {
            GlassAgsl.failed = true
            return false
        }
    }

    override fun setAlpha(a: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("x") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
