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
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import java.util.Calendar

/**
 * Widget "Đồng hồ Robot Future" (4x3, nền kín, kéo giãn giữ tỷ lệ 1448:1086).
 * Nền vẽ sẵn rf_bg (1200 x 900) đã xoá chữ; app tự vẽ thời tiết, tên tỉnh + ảnh danh thắng, dương lịch, âm lịch.
 * Giờ là TextClock (hệ thống tự chạy, không chạy ngầm), font hệ thống đậm hẹp; hai bên là giờ mặt trời mọc / lặn.
 * Mọi toạ độ tính theo khung thiết kế 1448 x 1086.
 */
class RobotWidget : AppWidgetProvider() {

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
        private const val W = 1200; private const val H = 900
        private const val S = W / 1448f
        const val K_ICON = "rf_icon"     // bộ icon thời tiết: 0 = 3D, 1 = Chân thực (mặc định)
        private val THU = arrayOf("Chủ Nhật", "Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy")

        fun ids(ctx: Context): IntArray = try {
            AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, RobotWidget::class.java))
        } catch (e: Throwable) { IntArray(0) }

        fun updateAll(ctx: Context) {
            val ids = ids(ctx); if (ids.isEmpty()) return
            val mgr = AppWidgetManager.getInstance(ctx); val v = render(ctx)
            for (id in ids) try { mgr.updateAppWidget(id, v) } catch (e: Throwable) { }
        }

        fun render(ctx: Context): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_robot)
            try { v.setImageViewBitmap(R.id.rfBg, WidgetFit.big(background(ctx))) } catch (e: Throwable) { }
            v.setOnClickPendingIntent(R.id.rfRoot, PendingIntent.getActivity(ctx, 86,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            return v
        }

        private fun font(ctx: Context, id: Int): Typeface =
            try { ResourcesCompat.getFont(ctx, id) ?: Typeface.DEFAULT_BOLD } catch (e: Throwable) { Typeface.DEFAULT_BOLD }

        private fun Canvas.design() { scale(S, S) }

        fun background(ctx: Context): Bitmap {
            val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val oc = Canvas(out)
            try {
                val bg = BitmapFactory.decodeResource(ctx.resources, R.drawable.rf_bg, BitmapFactory.Options().apply { inScaled = false })
                oc.drawBitmap(bg, null, Rect(0, 0, W, H), Paint(Paint.FILTER_BITMAP_FLAG)); bg.recycle()
            } catch (e: Throwable) { }
            oc.save(); oc.design()

            val now = Calendar.getInstance()
            val dd = now.get(Calendar.DAY_OF_MONTH); val mm = now.get(Calendar.MONTH) + 1; val yy = now.get(Calendar.YEAR)
            val fBold = font(ctx, R.font.cb_inter_bold); val fSemi = font(ctx, R.font.cb_inter_semibold)

            // chữ trắng vẽ vào lớp riêng để làm quầng xanh + bóng đổ; chữ vàng có lớp riêng quầng cam
            val wl = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val wc = Canvas(wl).apply { design() }
            val gl = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val gc = Canvas(gl).apply { design() }
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
            /** Vẽ 1 dòng căn giữa dọc tại cy; dài quá maxW thì thu nhỏ cho vừa. skew < 0 = nghiêng. */
            fun text(c: Canvas, s: String, x: Float, cy: Float, size: Float, tf: Typeface, color: Int, align: Paint.Align, maxW: Float, skew: Float = 0f) {
                p.shader = null; p.typeface = tf; p.textSize = size; p.color = color; p.textAlign = align; p.textSkewX = skew
                val w = p.measureText(s); if (w > maxW) p.textSize = size * maxW / w
                val fm = p.fontMetrics; c.drawText(s, x, cy - (fm.ascent + fm.descent) / 2f, p); p.textSkewX = 0f
            }

            // ===== thời tiết (ô trên trái)
            val w = try { WeatherRepo.cached(ctx) } catch (e: Throwable) { null }
            if (w != null) {
                val (desc, icon0) = try { WeatherRepo.desc(w.code, w.isDay, w.wind) } catch (e: Throwable) { Pair("", R.drawable.ic_w_partly) }
                val icon = if (Prefs.i(ctx, K_ICON, 1) == 1) RongWidget.realIcon(icon0, w.code, w.isDay) else icon0
                try {
                    val ib = BitmapFactory.decodeResource(ctx.resources, icon, BitmapFactory.Options().apply { inScaled = false })
                    val k = minOf(170f / ib.width, 150f / ib.height); val iw = ib.width * k; val ih = ib.height * k
                    oc.drawBitmap(ib, null, RectF(128f - iw / 2, 385f - ih / 2, 128f + iw / 2, 385f + ih / 2), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)); ib.recycle()
                } catch (e: Throwable) { }
                val unit = if (Prefs.b(ctx, "unitF", false)) "F" else "C"
                text(wc, desc, 305f, 345f, 26f, fSemi, 0xFFFFFFFF.toInt(), Paint.Align.CENTER, 150f)
                text(wc, WeatherRepo.fmt(ctx, w.temp) + unit, 305f, 402f, 56f, fBold, 0xFFFFFFFF.toInt(), Paint.Align.CENTER, 150f)
                val ar = Paint(Paint.ANTI_ALIAS_FLAG)
                ar.color = 0xFFEB2828.toInt()
                oc.drawPath(Path().apply { moveTo(98f, 480f); lineTo(118f, 480f); lineTo(118f, 468f); lineTo(126f, 468f); lineTo(108f, 450f); lineTo(90f, 468f); lineTo(98f, 468f); close() }, ar)
                ar.color = 0xFF3296FF.toInt()
                oc.drawPath(Path().apply { moveTo(238f, 452f); lineTo(258f, 452f); lineTo(258f, 464f); lineTo(266f, 464f); lineTo(248f, 482f); lineTo(230f, 464f); lineTo(238f, 464f); close() }, ar)
                text(wc, WeatherRepo.fmt(ctx, w.max) + unit, 134f, 468f, 26f, fSemi, 0xFFFFFFFF.toInt(), Paint.Align.LEFT, 90f)
                text(wc, WeatherRepo.fmt(ctx, w.min) + unit, 274f, 468f, 26f, fSemi, 0xFFFFFFFF.toInt(), Paint.Align.LEFT, 95f)
            } else {
                text(wc, "Đang tải thời tiết…", 212f, 400f, 26f, fSemi, 0xFFEAF2FF.toInt(), Paint.Align.CENTER, 320f)
            }

            // ===== vị trí: tên tỉnh/thành (nhỏ) + ảnh danh thắng to
            val prov = try { WeatherRepo.cities[Prefs.i(ctx, "city", 0).coerceIn(WeatherRepo.cities.indices)].name } catch (e: Throwable) { "" }
            try {
                val lm = BitmapFactory.decodeResource(ctx.resources, RongWidget.LANDMARKS[prov] ?: R.drawable.rp_lm_ha_noi, BitmapFactory.Options().apply { inScaled = false })
                val k = minOf(290f / lm.width, 150f / lm.height); val lw = lm.width * k; val lh = lm.height * k
                oc.drawBitmap(lm, null, RectF(1252f - lw / 2, 494f - lh, 1252f + lw / 2, 494f), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)); lm.recycle()
            } catch (e: Throwable) { }
            if (prov.isNotBlank()) text(wc, prov, 1250f, 345f, 32f, fBold, 0xFFFFFFFF.toInt(), Paint.Align.CENTER, 280f)

            // ===== hai bên giờ: mặt trời mọc (trái) / lặn (phải), lấy từ dữ liệu thời tiết, thiếu thì tự tính theo toạ độ
            try {
                val (rise, set) = sunTimes(ctx)
                for (side in 0..1) {
                    val cx = if (side == 0) 380f else 1070f   // đối xứng quanh tâm màn hình giờ x = 725
                    val col = if (side == 0) 0xFFFFC85A.toInt() else 0xFFFF8C50.toInt()
                    val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE696CDFF.toInt(); strokeWidth = 2f; style = Paint.Style.STROKE }
                    wc.drawLine(cx - 70f, 608f, cx + 70f, 608f, lp)
                    val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col }
                    oc.drawArc(RectF(cx - 20f, 588f, cx + 20f, 628f), 180f, 180f, true, sp)
                    sp.strokeWidth = 3f; sp.strokeCap = Paint.Cap.ROUND
                    for (k in 0..4) {
                        val a = Math.toRadians(200.0 + k * 35.0)
                        oc.drawLine(cx + 28f * Math.cos(a).toFloat(), 608f + 28f * Math.sin(a).toFloat(), cx + 38f * Math.cos(a).toFloat(), 608f + 38f * Math.sin(a).toFloat(), sp)
                    }
                    val dir = if (side == 0) -1f else 1f   // mũi tên lên = mọc, xuống = lặn
                    oc.drawPath(Path().apply { moveTo(cx + 52f, 596f + 6f * dir); lineTo(cx + 44f, 596f - 6f * dir); lineTo(cx + 60f, 596f - 6f * dir); close() }, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col })
                    text(wc, if (side == 0) rise else set, cx, 646f, 40f, fBold, 0xFFF0F8FF.toInt(), Paint.Align.CENTER, 200f)
                    text(wc, if (side == 0) "Mặt trời mọc" else "Mặt trời lặn", cx, 682f, 25f, fSemi, 0xFFAAD2FF.toInt(), Paint.Align.CENTER, 200f)
                }
            } catch (e: Throwable) { }

            // ===== dương lịch
            text(wc, THU[now.get(Calendar.DAY_OF_WEEK) - 1], 312f, 858f, 38f, fBold, 0xFFFFFFFF.toInt(), Paint.Align.CENTER, 330f, -0.2f)
            text(wc, String.format("%02d/%02d/%04d", dd, mm, yy), 308f, 912f, 54f, fBold, 0xFFFFFFFF.toInt(), Paint.Align.CENTER, 340f)

            // ===== âm lịch: ngày/tháng vàng ánh kim + năm can chi
            try {
                val l = LunarCalendar.convert(dd, mm, yy)
                val s = "Ngày ${l.day}/${l.month}" + (if (l.leap) " nhuận" else "")
                p.typeface = fBold; p.textSize = 44f; p.textAlign = Paint.Align.CENTER
                val mw = p.measureText(s); if (mw > 300f) p.textSize = 44f * 300f / mw
                val r = Rect(); p.getTextBounds(s, 0, s.length, r)
                val fm = p.fontMetrics; val base = 864f - (fm.ascent + fm.descent) / 2f
                p.shader = LinearGradient(0f, base + r.top, 0f, base + r.bottom, intArrayOf(0xFFFFF0A0.toInt(), 0xFFFFC850.toInt(), 0xFFE8962A.toInt()), null, Shader.TileMode.CLAMP)
                gc.drawText(s, 1188f, base, p); p.shader = null
                text(gc, LunarCalendar.canChi(l.year), 1192f, 922f, 33f, fBold, 0xFFFFE23C.toInt(), Paint.Align.CENTER, 280f, -0.2f)
            } catch (e: Throwable) { }

            oc.restore()
            glow(oc, wl, 0xB43C8CFF.toInt())
            glow(oc, gl, 0x80FFAA28.toInt())
            oc.drawBitmap(wl, 0f, 0f, null); oc.drawBitmap(gl, 0f, 0f, null)
            wl.recycle(); gl.recycle()

            // bo góc theo viền kính dùng chung (24dp × density) rồi phủ viền kính lỏng cd_glass_rim
            try {
                val rad = 24f * ctx.resources.displayMetrics.density + 2f
                val mask = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
                Canvas(mask).drawRoundRect(RectF(0f, 0f, W.toFloat(), H.toFloat()), rad, rad, Paint(Paint.ANTI_ALIAS_FLAG))
                oc.drawBitmap(mask, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }); mask.recycle()
                ContextCompat.getDrawable(ctx, R.drawable.cd_glass_rim)?.mutate()?.let { it.setBounds(0, 0, W, H); it.draw(oc) }
            } catch (e: Throwable) { }
            return out
        }

        /** Giờ mặt trời mọc / lặn hôm nay ("HH:mm"): ưu tiên số của Open-Meteo, không có thì tính theo toạ độ (sai số ~1–2 phút). */
        private fun sunTimes(ctx: Context): Pair<String, String> {
            val r = try { WeatherRepo.sunrise(ctx) } catch (e: Throwable) { null }
            val s = try { WeatherRepo.sunset(ctx) } catch (e: Throwable) { null }
            if (r != null && s != null) return Pair(r, s)
            val c = try { WeatherRepo.city(ctx) } catch (e: Throwable) { null } ?: return Pair(r ?: "--:--", s ?: "--:--")
            val cal = Calendar.getInstance()
            val n = cal.get(Calendar.DAY_OF_YEAR)
            val tz = (cal.get(Calendar.ZONE_OFFSET) + cal.get(Calendar.DST_OFFSET)) / 3600000.0
            val g = 2 * Math.PI / 365.0 * (n - 1)
            val eq = 229.18 * (0.000075 + 0.001868 * Math.cos(g) - 0.032077 * Math.sin(g) - 0.014615 * Math.cos(2 * g) - 0.040849 * Math.sin(2 * g))
            val decl = 0.006918 - 0.399912 * Math.cos(g) + 0.070257 * Math.sin(g) - 0.006758 * Math.cos(2 * g) + 0.000907 * Math.sin(2 * g) - 0.002697 * Math.cos(3 * g) + 0.00148 * Math.sin(3 * g)
            val lat = Math.toRadians(c.lat)
            val ha = Math.toDegrees(Math.acos((Math.cos(Math.toRadians(90.833)) / (Math.cos(lat) * Math.cos(decl)) - Math.tan(lat) * Math.tan(decl)).coerceIn(-1.0, 1.0)))
            fun fmt(m: Double): String { val t = ((m % 1440) + 1440) % 1440; return String.format("%02d:%02d", (t / 60).toInt(), (t % 60).toInt()) }
            val noon = 720 - 4 * c.lon - eq + tz * 60
            return Pair(r ?: fmt(noon - 4 * ha), s ?: fmt(noon + 4 * ha))
        }

        private fun glow(oc: Canvas, layer: Bitmap, col: Int) {
            try {
                val off = IntArray(2)
                val g = layer.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(8f, BlurMaskFilter.Blur.NORMAL) }, off)
                oc.drawBitmap(g, off[0].toFloat(), off[1].toFloat(), Paint().apply { color = col }); g.recycle()
                val sh = layer.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(3f, BlurMaskFilter.Blur.NORMAL) }, off)
                oc.drawBitmap(sh, off[0] + 1.5f, off[1] + 3f, Paint().apply { color = 0xB4000018.toInt() }); sh.recycle()
            } catch (e: Throwable) { }
        }
    }
}
