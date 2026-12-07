package com.example.clockweather

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar

/**
 * Sơn Thủy Widget (4x3): đồng hồ nghệ thuật. Nền (tranh + viền kính + chữ thời tiết/ngày) là một ảnh vẽ sẵn;
 * kim giờ, kim phút (AnalogClock) và số giờ điện tử (TextClock) là view thật nên tự chạy đúng giờ.
 */
class ArtWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) try { mgr.updateAppWidget(id, build(ctx, mgr, id)) } catch (e: Throwable) { }
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle) {
        try { mgr.updateAppWidget(id, build(ctx, mgr, id)) } catch (e: Throwable) { }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_BOOT_COMPLETED -> updateAll(ctx)
        }
    }

    companion object {
        val OPTS: List<Triple<String, String, Boolean>> = listOf(
            Triple("aw_dig", "Giờ điện tử trên dải lụa", true))
        /** Giao diện: 0 = Cổ điển (nền xám, viền vàng), 1 = Trong suốt (tách nền, viền kính lỏng 3D). */
        const val K_STYLE = "aw_style"
        fun clear(ctx: Context) = Prefs.i(ctx, K_STYLE, 0) == 1

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, ArtWidget::class.java))
            for (id in ids) try { mgr.updateAppWidget(id, build(ctx, mgr, id)) } catch (e: Throwable) { }
        }

        fun build(ctx: Context, mgr: AppWidgetManager, id: Int): RemoteViews {
            val o = mgr.getAppWidgetOptions(id)
            // kích thước thật của widget: máy dọc = (rộng nhỏ nhất, cao lớn nhất); máy ngang = (rộng lớn nhất, cao nhỏ nhất)
            val land = ctx.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            val w = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250).coerceAtLeast(120)
            val h = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 180).coerceAtLeast(90)
            return render(ctx, w, h)
        }

        private fun on(ctx: Context, key: String, def: Boolean) = Prefs.b(ctx, key, def)

        /** Ảnh nền: tranh vừa khung (phần dư kéo giãn từ mép), chữ góc, viền kính. */
        private fun background(ctx: Context, W: Int, H: Int, u: Float, dens: Float): Bitmap {
            val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val wf = W.toFloat(); val hf = H.toFloat()
            val rad = minOf(30f * u, minOf(wf, hf) / 2.2f)
            val path = SlabGlass.squircle(1f, 1f, wf - 1f, hf - 1f, rad, 2.7)
            val clr = clear(ctx)
            val src = try { BitmapFactory.decodeResource(ctx.resources, if (clr) R.drawable.clock_art_clear else R.drawable.clock_art) } catch (e: Throwable) { null }
            if (src != null && clr) {
                // trong suốt: chỉ đặt tranh đã tách nền vào giữa, không lấp phần dư
                val s = minOf(wf / src.width, hf / src.height)
                val cw = src.width * s; val ch = src.height * s
                c.drawBitmap(src, null, RectF((wf - cw) / 2f, (hf - ch) / 2f, (wf + cw) / 2f, (hf + ch) / 2f), p)
                src.recycle()
            } else if (src != null) {
                val sw = src.width; val sh = src.height
                val s = minOf(wf / sw, hf / sh)
                val cw = sw * s; val ch = sh * s
                val x0 = (wf - cw) / 2f; val y0 = (hf - ch) / 2f
                c.save(); c.clipPath(path)
                // phần dư hai bên / trên dưới: kéo giãn hàng, cột ngoài cùng của tranh
                if (x0 > 0.5f) {
                    c.drawBitmap(src, Rect(0, 0, 2, sh), RectF(0f, y0, x0 + 1f, y0 + ch), p)
                    c.drawBitmap(src, Rect(sw - 2, 0, sw, sh), RectF(x0 + cw - 1f, y0, wf, y0 + ch), p)
                }
                if (y0 > 0.5f) {
                    c.drawBitmap(src, Rect(0, 0, sw, 2), RectF(x0, 0f, x0 + cw, y0 + 1f), p)
                    c.drawBitmap(src, Rect(0, sh - 2, sw, sh), RectF(x0, y0 + ch - 1f, x0 + cw, hf), p)
                    // bốn góc
                    val px = { x: Int, y: Int -> Rect(x, y, x + 2, y + 2) }
                    c.drawBitmap(src, px(0, 0), RectF(0f, 0f, x0 + 1f, y0 + 1f), p)
                    c.drawBitmap(src, px(sw - 2, 0), RectF(x0 + cw - 1f, 0f, wf, y0 + 1f), p)
                    c.drawBitmap(src, px(0, sh - 2), RectF(0f, y0 + ch - 1f, x0 + 1f, hf), p)
                    c.drawBitmap(src, px(sw - 2, sh - 2), RectF(x0 + cw - 1f, y0 + ch - 1f, wf, hf), p)
                }
                c.drawBitmap(src, null, RectF(x0, y0, x0 + cw, y0 + ch), p)
                c.restore()
                src.recycle()
            }
            // chữ ở các góc
            fun txt(s: String, x: Float, y: Float, size: Float, col: Int, bold: Boolean, right: Boolean) {
                p.reset(); p.isAntiAlias = true; p.color = col; p.textSize = size * u
                p.typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
                p.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
                // trong suốt: chữ trắng có bóng đổ để đọc rõ trên mọi hình nền
                if (clr) { p.color = Color.WHITE; p.setShadowLayer(3f * u, 0f, 1.2f * u, 0xC0000000.toInt()) }
                c.drawText(s, x, y, p)
            }
            val pad = 16f * u
            val wx = true
            val showDate = true
            val showLunar = true
            try {
                val cal = Calendar.getInstance()
                if (wx) {
                    val city = WeatherRepo.cityName(ctx)
                    val w = WeatherRepo.cached(ctx)
                    txt("📍 $city", pad, 24f * u, 12f, 0xFF3B342B.toInt(), true, false)
                    if (w != null) {
                        txt(WeatherRepo.fmt(ctx, w.temp), wf - pad, 36f * u, 26f, 0xFF2B2417.toInt(), false, true)
                        txt(WeatherRepo.desc(w.code, w.isDay, w.wind).first, wf - pad, 53f * u, 12f, 0xFF3B342B.toInt(), true, true)
                        txt("Cao ${WeatherRepo.fmt(ctx, w.max)} · Thấp ${WeatherRepo.fmt(ctx, w.min)}", wf - pad, hf - 14f * u, 10.5f, 0xFF4A4237.toInt(), true, true)
                    } else {
                        txt("--°", wf - pad, 36f * u, 26f, 0xFF2B2417.toInt(), false, true)
                        txt("Đang tải…", wf - pad, 53f * u, 12f, 0xFF3B342B.toInt(), true, true)
                    }
                }
                var lunar = ""
                if (showLunar) {
                    val l = LunarCalendar.convert(cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.YEAR))
                    lunar = "Âm lịch ${l.day}/${l.month}${if (l.leap) " nhuận" else ""} năm ${LunarCalendar.canChi(l.year)}"
                }
                // ngày dương + âm: chữ to hơn, dòng âm lịch thẳng hàng với "Cao · Thấp"
                if (lunar.isNotEmpty()) txt(lunar, pad, hf - 14f * u, 10.5f, 0xFF4A4237.toInt(), true, false)
                if (showDate) {
                    val ds = String.format("%s, %02d/%02d/%04d", Vn.days[cal.get(Calendar.DAY_OF_WEEK) - 1],
                        cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.YEAR))
                    txt(ds, pad, hf - (if (lunar.isNotEmpty()) 29f else 14f) * u, 12.5f, 0xFF3B342B.toInt(), true, false)
                }
            } catch (e: Throwable) { }
            if (clr) { liquidRim(c, wf, hf, rad, wf / 900f * 1.6f); return bmp }
            // viền kính Slab cong 3D, mảnh: cạnh trên/dưới trắng sáng, cạnh trái/phải đen bóng
            val bw = 1.4f * dens
            val rp = SlabGlass.squircle(1f + bw / 2, 1f + bw / 2, wf - 1f - bw / 2, hf - 1f - bw / 2, rad - bw / 2, 2.7)
            p.reset(); p.isAntiAlias = true; p.style = Paint.Style.STROKE
            // đường tối rất mảnh bao ngoài cho nổi khối
            p.strokeWidth = 0.9f * dens; p.color = 0x59000000; c.drawPath(path, p)
            val e = minOf(0.12f, rad * 0.9f / wf)
            // thân viền: đen ở hai bên, chuyển sang trắng ở giữa (= cạnh trên và dưới)
            p.strokeWidth = bw; p.color = -1
            p.shader = LinearGradient(0f, 0f, wf, 0f,
                intArrayOf(0xFF6E4A0E.toInt(), 0xFF966C1E.toInt(), 0xFFFFDF80.toInt(), 0xFFFFDF80.toInt(), 0xFF966C1E.toInt(), 0xFF6E4A0E.toInt()),
                floatArrayOf(0f, e * .8f, e * 2.1f, 1f - e * 2.1f, 1f - e * .8f, 1f), Shader.TileMode.CLAMP)
            c.drawPath(rp, p)
            // vệt bóng mảnh ngay trong cạnh đen (cảm giác kính cong)
            val gp = SlabGlass.squircle(1f + bw + 0.6f * dens, 1f + bw + 0.6f * dens, wf - 1f - bw - 0.6f * dens, hf - 1f - bw - 0.6f * dens, rad - bw - 0.6f * dens, 2.7)
            p.strokeWidth = 0.5f * dens
            p.shader = LinearGradient(0f, 0f, wf, 0f,
                intArrayOf(0x70FFECAA, 0x38FFECAA, 0x00FFECAA, 0x00FFECAA, 0x38FFECAA, 0x70FFECAA),
                floatArrayOf(0f, e * .9f, e * 2f, 1f - e * 2f, 1f - e * .9f, 1f), Shader.TileMode.CLAMP)
            c.drawPath(gp, p)
            // ánh sáng trắng mảnh trong cạnh trên
            p.strokeWidth = 0.5f * dens
            p.shader = LinearGradient(0f, 0f, 0f, hf, intArrayOf(0x99FFECAA.toInt(), 0x00FFECAA, 0x00FFECAA, 0x66FFECAA), floatArrayOf(0f, .12f, .88f, 1f), Shader.TileMode.CLAMP)
            c.save(); c.clipRect(wf * e * 1.6f, 0f, wf * (1f - e * 1.6f), hf); c.drawPath(gp, p); c.restore()
            p.shader = null
            return bmp
        }

        /** Viền kính lỏng cong 3D (cùng kiểu viền tờ lịch ngày), nền bên trong để trong suốt. */
        private fun liquidRim(cv: Canvas, W: Float, H: Float, RAD: Float, k: Float) {
            val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
            fun lin(cols: IntArray, pos: FloatArray) = LinearGradient(0f, 0f, W, H, cols, pos, Shader.TileMode.CLAMP)
            val r = RectF(0f, 0f, W, H)
            val clip = Path().apply { addRoundRect(r, RAD, RAD, Path.Direction.CW) }
            cv.save(); cv.clipPath(clip)
            // 1) độ dày kính: dải sáng mờ chạy vòng mép trong
            rp.strokeWidth = 30f * k
            rp.shader = lin(intArrayOf(0x5CFFFFFF, 0x14FFFFFF, 0x06FFFFFF, 0x2EFFFFFF), floatArrayOf(0f, .35f, .65f, 1f))
            cv.drawRoundRect(r, RAD, RAD, rp)
            // 2) mặt cong khuất sáng ở dưới-phải
            rp.strokeWidth = 14f * k
            rp.shader = lin(intArrayOf(0x00000000, 0x00000000, 0x10000000, 0x3A000000), floatArrayOf(0f, .5f, .75f, 1f))
            cv.drawRoundRect(r, RAD, RAD, rp)
            // 3) khúc xạ mảnh sát mép (tán sắc nhẹ)
            rp.strokeWidth = 7f * k
            rp.shader = lin(intArrayOf(0x40BFE8FF, 0x10FFFFFF, 0x10FFFFFF, 0x38FFE0C0), floatArrayOf(0f, .4f, .6f, 1f))
            cv.drawRoundRect(RectF(4f * k, 4f * k, W - 4f * k, H - 4f * k), RAD - 4f * k, RAD - 4f * k, rp)
            cv.restore()
            // 4) vạch sáng mảnh ở mép ngoài
            rp.strokeWidth = 2.4f * k
            rp.shader = lin(intArrayOf(0xF2FFFFFF.toInt(), 0x8CFFFFFF.toInt(), 0x66FFFFFF, 0xD9FFFFFF.toInt()), floatArrayOf(0f, .4f, .65f, 1f))
            val e = 1.4f * k
            cv.drawRoundRect(RectF(e, e, W - e, H - e), RAD - e, RAD - e, rp)
            // 5) điểm loá ở góc trên-trái và dưới-phải
            rp.shader = null; rp.strokeCap = Paint.Cap.ROUND
            rp.strokeWidth = 4f * k; rp.color = 0xE6FFFFFF.toInt()
            cv.drawArc(RectF(3f * k, 3f * k, 3f * k + RAD * 2, 3f * k + RAD * 2), 192f, 66f, false, rp)
            rp.strokeWidth = 3f * k; rp.color = 0x99FFFFFF.toInt()
            cv.drawArc(RectF(W - 3f * k - RAD * 2, H - 3f * k - RAD * 2, W - 3f * k, H - 3f * k), 12f, 66f, false, rp)
        }

        /** Khung chuẩn 1000x730 (4x3): mọi thành phần đặt theo tỷ lệ phần trăm khung nên không phụ thuộc kích thước launcher báo. */
        fun render(ctx: Context, wDp: Int = 0, hDp: Int = 0): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_art)
            val wi = 900; val hi = 657
            try { v.setImageViewBitmap(R.id.artBg, background(ctx, wi, hi, wi / 350f, wi / 360f)) } catch (e: Throwable) { }
            v.setViewVisibility(R.id.artDigBox, if (on(ctx, "aw_dig", true)) View.VISIBLE else View.GONE)
            WidgetFit.apply(v, WidgetFit.pads(ctx, wDp, hDp, wi.toFloat(), hi.toFloat()), R.id.artBg, R.id.artHandsBox, R.id.artDigBox)
            val fmt = if (Prefs.b(ctx, "h24", true)) "HH:mm" else "h:mm"
            v.setCharSequence(R.id.artDig, "setFormat24Hour", fmt)
            v.setCharSequence(R.id.artDig, "setFormat12Hour", fmt)
            val fl = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            v.setOnClickPendingIntent(R.id.artRoot, PendingIntent.getActivity(ctx, 78,
                Intent(ctx, MainActivity::class.java).putExtra("tab", 0)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), fl))
            return v
        }
    }
}
