package com.example.clockweather

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin

/**
 * Widget "Đồng hồ Bản Đồ VN" (4x4, kéo giãn được):
 * câu châm ngôn · vị trí · giờ to (TextClock) · ngày/thứ/âm lịch · bản đồ Việt Nam (có Hoàng Sa, Trường Sa,
 * ngôi sao miền Bắc, vòng sáng ở đúng vị trí người dùng) · dải thời tiết kính với 3 buổi tiếp theo.
 * Tùy chỉnh: màu số ngày, màu thứ, màu bản đồ, hình nền (trong suốt / hoàng hôn trống đồng), bật tắt châm ngôn.
 * Ảnh nền vẽ trên khung thiết kế 1000 x 880, giữ tỷ lệ bằng layout (xem WidgetFit).
 */
class MapVnWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) try { mgr.updateAppWidget(id, render(ctx)) } catch (e: Throwable) { }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> updateAll(ctx)
        }
    }

    companion object {
        private const val W = 1000; private const val H = 880
        const val K_DAY = "mv_day"; const val K_WD = "mv_wd"; const val K_MAP = "mv_map"; const val K_BG = "mv_bg"; const val K_QUOTE = "mv_quote"

        data class MapCol(val name: String, val color: Int)
        val MAP_COLS = listOf(
            MapCol("Đỏ", 0xFFB22228.toInt()), MapCol("Trắng", 0xFFFAFAFA.toInt()), MapCol("Vàng", 0xFFFFC83C.toInt()),
            MapCol("Xanh ngọc", 0xFF3CC8B4.toInt()), MapCol("Xanh dương", 0xFF5096F0.toInt()), MapCol("Hồng", 0xFFF06EA0.toInt()),
            MapCol("Tím", 0xFF9664E6.toInt()),
        )
        val BGS = listOf("Trong suốt", "Trống đồng")

        private const val GOLD = 0xFFFFC850.toInt(); private const val SOFT = 0xFFE8ECF0.toInt(); private const val WHITE = 0xFFFFFFFF.toInt()
        private val THU = arrayOf("Chủ Nhật", "Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy")

        // Bản đồ: ảnh mặt nạ 404 x 500 (vn_map), toạ độ thật: x = 26.0929*lon - 2640.128 ; y = -30.8575*lat + 739.758
        private const val MSC = 0.98f; private const val MOX = 552f; private const val MOY = 92f
        private fun mapX(lon: Double) = MOX + ((26.0929 * lon - 2640.128) * MSC).toFloat()
        private fun mapY(lat: Double) = MOY + ((-30.8575 * lat + 739.758) * MSC).toFloat()
        private val ISLANDS = floatArrayOf(257f,188f, 290f,196f, 296f,203f, 270f,213f, 278f,220f, 266f,232f, 272f,238f, 306f,240f, 320f,242f, 300f,226f, 241f,257f,
            270f,378f, 282f,376f, 296f,366f, 304f,361f, 317f,366f, 330f,361f, 345f,357f, 358f,356f, 290f,372f)

        fun ids(ctx: Context): IntArray = try {
            AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, MapVnWidget::class.java))
        } catch (e: Throwable) { IntArray(0) }

        fun updateAll(ctx: Context) {
            val ids = ids(ctx); if (ids.isEmpty()) return
            val mgr = AppWidgetManager.getInstance(ctx); val v = render(ctx)
            for (id in ids) try { mgr.updateAppWidget(id, v) } catch (e: Throwable) { }
        }

        fun render(ctx: Context): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_mapvn)
            try { v.setImageViewBitmap(R.id.mvBg, WidgetFit.big(background(ctx))) } catch (e: Throwable) { }
            v.setOnClickPendingIntent(R.id.mvRoot, PendingIntent.getActivity(ctx, 83,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            ClockWidget.bindClock(ctx, v, R.id.mvTime)   // bấm vào giờ: mở Đồng hồ của máy
            return v
        }

        private fun font(ctx: Context, id: Int): Typeface =
            try { ResourcesCompat.getFont(ctx, id) ?: Typeface.DEFAULT_BOLD } catch (e: Throwable) { Typeface.DEFAULT_BOLD }

        private fun rim(ctx: Context, c: Canvas, r: RectF) {
            try { ContextCompat.getDrawable(ctx, R.drawable.cd_glass_rim)?.mutate()?.let { it.setBounds(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt()); it.draw(c) } } catch (e: Throwable) { }
        }

        fun background(ctx: Context): Bitmap {
            val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val oc = Canvas(out)
            val now = Calendar.getInstance()
            val dd = now.get(Calendar.DAY_OF_MONTH); val mm = now.get(Calendar.MONTH) + 1; val yy = now.get(Calendar.YEAR)
            val rad = 24f * ctx.resources.displayMetrics.density + 2f

            // ===== nền: trong suốt hoặc hoàng hôn + trống đồng
            if (Prefs.i(ctx, K_BG, 0) == 1) {
                val box = RectF(0f, 0f, W.toFloat(), H.toFloat())
                oc.save(); oc.clipPath(Path().apply { addRoundRect(box, rad, rad, Path.Direction.CW) })
                oc.drawRect(box, Paint().apply {
                    shader = LinearGradient(0f, 0f, 0f, H.toFloat(), intArrayOf(0xFF3A2478.toInt(), 0xFF963C6E.toInt(), 0xFFEC8C28.toInt()),
                        floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
                })
                drum(oc, 780f, 370f, 280f, 0x46FFE8C8)
                oc.restore()
                rim(ctx, oc, box)
            }

            // ===== dải thời tiết: kính 85%
            val strip = RectF(30f, 640f, 970f, 840f)
            oc.drawRoundRect(strip, rad, rad, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x26141820 })
            rim(ctx, oc, strip)

            // ===== bản đồ
            drawMap(ctx, oc, font(ctx, R.font.cb_inter_semibold))

            // ===== lớp chữ (có bóng đổ)
            val layer = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val c = Canvas(layer)
            val fBold = font(ctx, R.font.cb_inter_bold); val fSemi = font(ctx, R.font.cb_inter_semibold); val fMed = font(ctx, R.font.cb_inter_medium)
            val italic = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
            fun text(s: String, x: Float, cy: Float, size: Float, tf: Typeface, color: Int, align: Paint.Align = Paint.Align.LEFT, maxW: Float = 0f) {
                p.shader = null; p.typeface = tf; p.textSize = size; p.color = color; p.textAlign = align
                if (maxW > 0f) { val w = p.measureText(s); if (w > maxW) p.textSize = size * maxW / w }
                val fm = p.fontMetrics; c.drawText(s, x, cy - (fm.ascent + fm.descent) / 2f, p)
            }
            fun gradText(s: String, x: Float, base: Float, size: Float, tf: Typeface, sw: ComboWidget.Companion.Swatch) {
                p.typeface = tf; p.textSize = size; p.textAlign = Paint.Align.LEFT; p.color = WHITE
                val r = Rect(); p.getTextBounds(s, 0, s.length, r)
                p.shader = if (sw.top == sw.bottom) null else LinearGradient(0f, base + r.top, 0f, base + r.bottom, sw.top, sw.bottom, Shader.TileMode.CLAMP)
                if (sw.top == sw.bottom) p.color = sw.top
                c.drawText(s, x, base, p); p.shader = null
            }

            // --- vị trí (góc trên phải) + câu châm ngôn (góc trên trái, tự co chữ)
            val city = try { ClockWidget.shortCity(WeatherRepo.cityName(ctx)) } catch (e: Throwable) { "" }
            var locLeft = 965f
            if (city.isNotBlank()) {
                // tên nơi ở: tối đa ~nửa chiều ngang; dài thì nhỏ dần tới cỡ 22, vẫn dài nữa thì cắt "…" ở cuối (không bao giờ tràn)
                p.typeface = fSemi; p.textSize = 34f
                val maxLw = 360f
                var shown = city
                var ls = 34f
                if (p.measureText(city) > maxLw) {
                    ls = maxOf(22f, 34f * maxLw / p.measureText(city)); p.textSize = ls
                    while (p.measureText(shown) > maxLw && shown.length > 4) shown = shown.dropLast(2).trimEnd(' ', ',') + "…"
                }
                text(shown, 965f, 62f, ls, fSemi, WHITE, Paint.Align.RIGHT)
                p.textSize = ls; var lw = p.measureText(shown)
                val px = 965f - lw - 24f
                c.drawCircle(px, 62f, 11f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF28AAFF.toInt() })
                c.drawCircle(px, 62f, 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WHITE })
                locLeft = px - 11f
            }
            if (Prefs.b(ctx, K_QUOTE, true)) {
                val q = WeatherCalWidget.quoteOfDay(now)
                val avail = locLeft - 44f - 72f
                var fs = 28f
                p.typeface = italic
                while (fs > 19f) { p.textSize = fs; if (p.measureText(q) <= avail) break; fs -= 1f }
                p.textSize = fs
                // vẫn không vừa (tên nơi ở quá dài) thì hôm đó ẩn câu châm ngôn, tránh chữ bé li ti hoặc đè nhau
                if (p.measureText(q) <= avail) {
                    text("“", 40f, 62f, 40f, fBold, GOLD)
                    text(q, 72f, 62f, fs, italic, SOFT)
                }
            }

            // --- ngày · thứ · tháng · âm lịch
            val dayCol = ComboWidget.SWATCHES[Prefs.i(ctx, K_DAY, 1).coerceIn(0, ComboWidget.SWATCHES.size - 1)]
            val wdCol = ComboWidget.SWATCHES[Prefs.i(ctx, K_WD, 1).coerceIn(0, ComboWidget.SWATCHES.size - 1)]
            gradText("$dd", 40f, 571f, 150f, fBold, dayCol)
            p.typeface = fBold; p.textSize = 150f
            val nx = 40f + p.measureText("$dd") + 30f
            p.typeface = fBold; p.textSize = 46f
            val fm = p.fontMetrics
            gradText(THU[now.get(Calendar.DAY_OF_WEEK) - 1], nx, 452f - (fm.ascent + fm.descent) / 2f, 46f, fBold, wdCol)
            text("T$mm/$yy", nx, 506f, 36f, fSemi, WHITE)
            try {
                val l = LunarCalendar.convert(dd, mm, yy)
                text("ÂL ${l.day}/${l.month}${if (l.leap) " nhuận" else ""} · ${LunarCalendar.canChi(l.year)}", nx, 558f, 34f, fMed, SOFT, maxW = 560f - nx)
            } catch (e: Throwable) { }

            // --- nhãn quần đảo
            for ((t1, t2, lx, ly) in listOf(Quad("QUẦN ĐẢO", "HOÀNG SA", 318f, 196f), Quad("QUẦN ĐẢO", "TRƯỜNG SA", 310f, 318f))) {
                val x = MOX + lx * MSC; val y = MOY + ly * MSC
                p.typeface = fBold; p.textSize = 16f; p.color = SOFT; p.textAlign = Paint.Align.LEFT; c.drawText(t1, x, y - 3f, p)
                p.textSize = 23f; p.color = WHITE; val f2 = p.fontMetrics; c.drawText(t2, x, y + 3f - f2.ascent, p)
            }

            // --- dải thời tiết
            val w = try { WeatherRepo.cached(ctx) } catch (e: Throwable) { null }
            if (w != null) {
                FlatWx.draw(c, FlatWx.kind(w.code, w.wind), w.isDay, 60f, 694f, 100f)
                text(WeatherRepo.fmt(ctx, w.temp), 175f, 742f, 78f, fBold, WHITE, maxW = 150f)
                val desc = try { WeatherRepo.desc(w.code, w.isDay, w.wind).first } catch (e: Throwable) { "" }
                text(desc, 330f, 700f, 36f, fBold, WHITE, maxW = 270f)
                val hum = try { WeatherRepo.humidity(ctx) } catch (e: Throwable) { null }
                text("${WeatherRepo.fmt(ctx, w.max)}/${WeatherRepo.fmt(ctx, w.min)}" + (if (hum != null) " · ẩm $hum%" else ""), 330f, 748f, 30f, fMed, SOFT, maxW = 270f)
                text(rainLine(ctx, now), 330f, 792f, 28f, fMed, SOFT, maxW = 270f)
                val hours = try { WeatherRepo.hourly(ctx) } catch (e: Throwable) { emptyList() }
                periods(hours, now).forEachIndexed { i, (name, h) ->
                    val cx = 650f + i * 112f
                    text(name, cx, 682f, 30f, fMed, SOFT, Paint.Align.CENTER)
                    FlatWx.draw(c, FlatWx.kind(h.code, 0.0), h.isDay, cx - 32f, 705f, 64f)
                    text(WeatherRepo.fmt(ctx, h.temp), cx, 800f, 32f, fBold, WHITE, Paint.Align.CENTER)
                }
            } else {
                text("Đang tải thời tiết…", 60f, 740f, 36f, fMed, SOFT)
            }

            // bóng đổ cho chữ: lớp rộng + lớp sát chữ
            try {
                val off = IntArray(2)
                for ((r, a) in listOf(Pair(14f, 0x80000000.toInt()), Pair(4f, 0xB3000000.toInt()))) {
                    val sh = layer.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL) }, off)
                    oc.drawBitmap(sh, off[0].toFloat(), off[1] + 2f, Paint().apply { color = a }); sh.recycle()
                }
            } catch (e: Throwable) { }
            oc.drawBitmap(layer, 0f, 0f, null); layer.recycle()
            return out
        }

        private data class Quad(val a: String, val b: String, val x: Float, val y: Float)

        /** Bản đồ: bóng mờ, viền trắng, tô màu đã chọn, ngôi sao miền Bắc, vòng sáng ở vị trí người dùng. */
        private fun drawMap(ctx: Context, oc: Canvas, fSemi: Typeface) {
            val land = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val lc = Canvas(land)
            try {
                val src = BitmapFactory.decodeResource(ctx.resources, R.drawable.vn_map, BitmapFactory.Options().apply { inScaled = false })
                lc.drawBitmap(src, null, RectF(MOX, MOY, MOX + src.width * MSC, MOY + src.height * MSC), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
                src.recycle()
            } catch (e: Throwable) { }
            val wp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WHITE }
            for (i in ISLANDS.indices step 2) lc.drawCircle(MOX + ISLANDS[i] * MSC, MOY + ISLANDS[i + 1] * MSC, 3.6f, wp)

            val off = IntArray(2)
            try {   // bóng mờ
                val sh = land.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(7f, BlurMaskFilter.Blur.NORMAL) }, off)
                oc.drawBitmap(sh, off[0].toFloat(), off[1] + 3f, Paint().apply { color = 0x78000000 }); sh.recycle()
            } catch (e: Throwable) { }
            val tint = Paint(Paint.FILTER_BITMAP_FLAG)
            tint.colorFilter = PorterDuffColorFilter(0x96FFFFFF.toInt(), PorterDuff.Mode.SRC_IN)   // viền trắng mảnh
            for ((dx, dy) in listOf(-2f to 0f, 2f to 0f, 0f to -2f, 0f to 2f, -1.5f to -1.5f, 1.5f to 1.5f, -1.5f to 1.5f, 1.5f to -1.5f)) oc.drawBitmap(land, dx, dy, tint)
            val col = MAP_COLS[Prefs.i(ctx, K_MAP, 0).coerceIn(0, MAP_COLS.size - 1)].color
            tint.colorFilter = PorterDuffColorFilter((col and 0x00FFFFFF) or 0xF0000000.toInt(), PorterDuff.Mode.SRC_IN)
            oc.drawBitmap(land, 0f, 0f, tint)
            land.recycle()

            // ngôi sao vàng giữa miền Bắc (vàng đậm hơn khi bản đồ màu vàng/trắng để vẫn thấy rõ)
            val sx = mapX(105.0); val sy = mapY(21.75)
            val star = Path()
            for (k in 0 until 10) {
                val r = if (k % 2 == 0) 11f else 4.6f; val a = Math.toRadians(k * 36.0)
                val x = sx + r * sin(a).toFloat(); val y = sy - r * cos(a).toFloat()
                if (k == 0) star.moveTo(x, y) else star.lineTo(x, y)
            }
            star.close()
            val lightMap = col == MAP_COLS[1].color || col == MAP_COLS[2].color
            oc.drawPath(star, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (lightMap) 0xFFE53935.toInt() else 0xFFFFDD00.toInt() })

            // vòng sáng vị trí người dùng (chỉ khi ở trong vùng bản đồ)
            try {
                val cty = WeatherRepo.city(ctx)
                if (cty.lat in 8.0..23.6 && cty.lon in 102.0..117.5) {
                    val x = mapX(cty.lon); val y = mapY(cty.lat)
                    oc.drawCircle(x, y, 26f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(x, y, 26f, 0xAA78DCFF.toInt(), 0x0078DCFF, Shader.TileMode.CLAMP)
                    })
                    val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = 0x46FFFFFF }
                    oc.drawCircle(x, y, 30f, ring); ring.color = 0x78FFFFFF; oc.drawCircle(x, y, 23f, ring)
                    // nhãn tên tỉnh (viên kính tối + đường nối), tự chọn chỗ không đè Hoàng Sa, Trường Sa, chữ, dải thời tiết
                    val prov = try { ClockWidget.shortCity(WeatherRepo.cityName(ctx)).split(",").last().trim() } catch (e: Throwable) { "" }
                    if (prov.isNotEmpty()) {
                        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = fSemi; textSize = 30f; color = WHITE; textAlign = Paint.Align.CENTER }
                        var tw = tp.measureText(prov); if (tw > 300f) { tp.textSize = 30f * 300f / tw; tw = 300f }
                        val pw = tw + 44f; val ph = 56f
                        fun bx(x0: Float, y0: Float, x1: Float, y1: Float) = RectF(MOX + x0 * MSC, MOY + y0 * MSC, MOX + x1 * MSC, MOY + y1 * MSC)
                        val obst = listOf(bx(235f, 182f, 445f, 262f), bx(262f, 298f, 445f, 384f),
                            RectF(0f, 0f, W.toFloat(), 80f), RectF(0f, 80f, 578f, 400f), RectF(0f, 400f, 560f, 620f), RectF(0f, 628f, W.toFloat(), H.toFloat()))
                        fun ok(r: RectF) = r.left >= 10f && r.right <= W - 10f && obst.none { RectF.intersects(it, r) }
                        val cands = listOf(x + 46f to y - 92f, x - 46f - pw to y - 92f, x - pw / 2 to y - 130f, x + 46f to y + 40f, x - 46f - pw to y + 40f,
                            x - pw / 2 to y + 60f, x + 60f to y - 28f, x - 60f - pw to y - 28f, x + 46f to y - 150f, x - 46f - pw to y - 150f)
                        val pick = cands.map { RectF(it.first, it.second, it.first + pw, it.second + ph) }.firstOrNull { ok(it) }
                            ?: RectF(x + 46f, y - 92f, x + 46f + pw, y - 92f + ph)
                        val lx = x.coerceIn(pick.left + 18f, pick.right - 18f); val ly = if (pick.top < y) pick.bottom else pick.top
                        oc.drawLine(x, y, lx, ly, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xC8FFFFFF.toInt(); strokeWidth = 3f })
                        oc.drawRoundRect(pick, ph / 2, ph / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xAA141C2C.toInt() })
                        oc.drawRoundRect(pick, ph / 2, ph / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = 0x96FFFFFF.toInt() })
                        val fm = tp.fontMetrics
                        oc.drawText(prov, pick.centerX(), pick.centerY() - (fm.ascent + fm.descent) / 2f, tp)
                    }
                    oc.drawCircle(x, y, 15f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f; color = 0xFF78DCFF.toInt() })
                    oc.drawCircle(x, y, 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WHITE })
                }
            } catch (e: Throwable) { }
        }

        /** Hoa văn trống đồng (tự vẽ): sao 14 cánh, vành vạch, vành vòng tròn có chấm, vành chim Lạc. */
        private fun drum(c: Canvas, cx: Float, cy: Float, R: Float, col: Int) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; style = Paint.Style.STROKE; strokeWidth = 1.6f }
            val f = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; style = Paint.Style.FILL }
            val star = Path()
            for (k in 0 until 28) {
                val r = if (k % 2 == 0) R * 0.16f else R * 0.055f; val a = Math.PI * k / 14
                val x = cx + r * sin(a).toFloat(); val y = cy - r * cos(a).toFloat()
                if (k == 0) star.moveTo(x, y) else star.lineTo(x, y)
            }
            star.close(); c.drawPath(star, f)
            for (k in floatArrayOf(0.19f, 0.21f, 0.33f, 0.35f, 0.52f, 0.54f, 0.74f, 0.76f, 0.95f, 0.98f)) c.drawCircle(cx, cy, R * k, p)
            for ((f0, f1, n) in listOf(Triple(0.21f, 0.33f, 90), Triple(0.76f, 0.95f, 140))) {
                for (k in 0 until n) {
                    val a = 2 * Math.PI * k / n
                    c.drawLine(cx + R * f0 * cos(a).toFloat(), cy + R * f0 * sin(a).toFloat(),
                        cx + R * f1 * cos(a + 0.05).toFloat(), cy + R * f1 * sin(a + 0.05).toFloat(), p)
                }
            }
            for (k in 0 until 36) {
                val a = 2 * Math.PI * k / 36; val rr = R * 0.435f; val s = R * 0.045f
                val x = cx + rr * cos(a).toFloat(); val y = cy + rr * sin(a).toFloat()
                c.drawCircle(x, y, s, p); c.drawCircle(x, y, s * 0.3f, f)
            }
            p.strokeWidth = 2f
            for (k in 0 until 18) {
                val a = 2 * Math.PI * k / 18; val rr = R * 0.64f
                val x = cx + rr * cos(a).toFloat(); val y = cy + rr * sin(a).toFloat(); val t = a + Math.PI / 2; val L = R * 0.09f
                fun px(u: Float, v: Float) = x + u * cos(t).toFloat() - v * sin(t).toFloat()
                fun py(u: Float, v: Float) = y + u * sin(t).toFloat() + v * cos(t).toFloat()
                val body = Path().apply {
                    moveTo(px(-L, 0f), py(-L, 0f)); lineTo(px(-L * 0.3f, -L * 0.18f), py(-L * 0.3f, -L * 0.18f))
                    lineTo(px(L * 0.6f, -L * 0.1f), py(L * 0.6f, -L * 0.1f)); lineTo(px(L, 0f), py(L, 0f))
                    lineTo(px(L * 0.6f, L * 0.1f), py(L * 0.6f, L * 0.1f)); lineTo(px(-L * 0.3f, L * 0.18f), py(-L * 0.3f, L * 0.18f)); close()
                }
                c.drawPath(body, f)
                c.drawLine(px(-L * 0.1f, 0f), py(-L * 0.1f, 0f), px(-L * 0.5f, -L * 0.7f), py(-L * 0.5f, -L * 0.7f), p)
                c.drawLine(px(-L * 0.1f, 0f), py(-L * 0.1f, 0f), px(-L * 0.5f, L * 0.7f), py(-L * 0.5f, L * 0.7f), p)
                c.drawLine(px(L, 0f), py(L, 0f), px(L * 1.4f, -L * 0.12f), py(L * 1.4f, -L * 0.12f), p)
            }
        }

        /** 3 buổi tiếp theo: Sáng 8h · Trưa 12h · Chiều 15h · Tối 19h · Đêm 23h. */
        private fun periods(hours: List<Hour>, now: Calendar): List<Pair<String, Hour>> {
            if (hours.isEmpty()) return emptyList()
            val slots = listOf("Sáng" to 8, "Trưa" to 12, "Chiều" to 15, "Tối" to 19, "Đêm" to 23)
            val out = ArrayList<Pair<String, Hour>>()
            var seenNow = false; var prev = -1
            for ((i, h) in hours.withIndex()) {
                val hr = h.time.take(2).toIntOrNull() ?: continue
                if (i == 0) { prev = hr; seenNow = true; continue }
                val slot = slots.firstOrNull { it.second == hr } ?: continue
                if (seenNow) out.add(slot.first to h)
                if (out.size == 3) break
            }
            return out
        }

        /** Dòng mưa: "Đang mưa · tạnh ~12h", "Mưa ~18h · 60%" hoặc "Không mưa hôm nay". */
        private fun rainLine(ctx: Context, now: Calendar): String {
            val hours = try { WeatherRepo.hourly(ctx) } catch (e: Throwable) { emptyList() }
            if (hours.isEmpty()) return ""
            fun rainy(h: Hour) = h.code in 51..67 || h.code in 80..82 || h.code in 95..99
            val first = hours.first()
            if (rainy(first)) {
                val stop = hours.drop(1).take(12).firstOrNull { !rainy(it) }
                return if (stop != null) "Đang mưa · tạnh ~${stop.time.take(2).trimStart('0').ifEmpty { "0" }}h" else "Mưa kéo dài"
            }
            val next = hours.drop(1).take(12).firstOrNull { rainy(it) && it.pop >= 40 }
            return if (next != null) "Mưa ~${next.time.take(2).trimStart('0').ifEmpty { "0" }}h · ${next.pop}%" else "Không mưa 12 giờ tới"
        }
    }
}
