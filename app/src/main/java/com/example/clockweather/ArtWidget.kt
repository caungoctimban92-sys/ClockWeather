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
            val src = try { BitmapFactory.decodeResource(ctx.resources, R.drawable.clock_art) } catch (e: Throwable) { null }
            if (src != null) {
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
                if (lunar.isNotEmpty()) txt(lunar, pad, hf - 9f * u, 8.5f, 0xFF4A4237.toInt(), true, false)
                if (showDate) {
                    val ds = String.format("%s, %02d/%02d/%04d", Vn.days[cal.get(Calendar.DAY_OF_WEEK) - 1],
                        cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.YEAR))
                    txt(ds, pad, hf - (if (lunar.isNotEmpty()) 20f else 9f) * u, 9.5f, 0xFF3B342B.toInt(), true, false)
                }
            } catch (e: Throwable) { }
            // viền kính Slab cong 3D, mảnh: cạnh trên/dưới trắng sáng, cạnh trái/phải đen bóng
            val bw = 2.2f * dens
            val rp = SlabGlass.squircle(1f + bw / 2, 1f + bw / 2, wf - 1f - bw / 2, hf - 1f - bw / 2, rad - bw / 2, 2.7)
            p.reset(); p.isAntiAlias = true; p.style = Paint.Style.STROKE
            // đường tối rất mảnh bao ngoài cho nổi khối
            p.strokeWidth = 1.2f * dens; p.color = 0x66000000; c.drawPath(path, p)
            val e = minOf(0.12f, rad * 0.9f / wf)
            // thân viền: đen ở hai bên, chuyển sang trắng ở giữa (= cạnh trên và dưới)
            p.strokeWidth = bw; p.color = -1
            p.shader = LinearGradient(0f, 0f, wf, 0f,
                intArrayOf(0xF2050505.toInt(), 0xE6101010.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xE6101010.toInt(), 0xF2050505.toInt()),
                floatArrayOf(0f, e * .8f, e * 2.1f, 1f - e * 2.1f, 1f - e * .8f, 1f), Shader.TileMode.CLAMP)
            c.drawPath(rp, p)
            // vệt bóng mảnh ngay trong cạnh đen (cảm giác kính cong)
            val gp = SlabGlass.squircle(1f + bw + 0.8f * dens, 1f + bw + 0.8f * dens, wf - 1f - bw - 0.8f * dens, hf - 1f - bw - 0.8f * dens, rad - bw - 0.8f * dens, 2.7)
            p.strokeWidth = 0.7f * dens
            p.shader = LinearGradient(0f, 0f, wf, 0f,
                intArrayOf(0x70FFFFFF, 0x38FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x38FFFFFF, 0x70FFFFFF),
                floatArrayOf(0f, e * .9f, e * 2f, 1f - e * 2f, 1f - e * .9f, 1f), Shader.TileMode.CLAMP)
            c.drawPath(gp, p)
            // ánh sáng trắng mảnh trong cạnh trên
            p.strokeWidth = 0.6f * dens
            p.shader = LinearGradient(0f, 0f, 0f, hf, intArrayOf(0x99FFFFFF.toInt(), 0x00FFFFFF, 0x00FFFFFF, 0x66FFFFFF), floatArrayOf(0f, .12f, .88f, 1f), Shader.TileMode.CLAMP)
            c.save(); c.clipRect(wf * e * 1.6f, 0f, wf * (1f - e * 1.6f), hf); c.drawPath(gp, p); c.restore()
            p.shader = null
            return bmp
        }

        fun render(ctx: Context, wDp: Int, hDp: Int): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_art)
            val dens = ctx.resources.displayMetrics.density
            var W = (wDp * dens); var H = (hDp * dens)
            val cap = minOf(1f, minOf(900f / W, 700f / H))
            W *= cap; H *= cap
            val Wi = W.toInt().coerceAtLeast(60); val Hi = H.toInt().coerceAtLeast(60)
            val u = Wi / 350f
            val s = minOf(Wi / 1303f, Hi / 816f)
            val x0 = (Wi - 1303f * s) / 2f; val y0 = (Hi - 816f * s) / 2f

            try { v.setImageViewBitmap(R.id.artBg, background(ctx, Wi, Hi, u, dens * cap)) } catch (e: Throwable) { }

            // kim giờ / phút: ô vuông 406 (đơn vị tranh) quanh tâm mặt đồng hồ (395, 405)
            val showHands = true
            v.setViewVisibility(R.id.artHandsBox, if (showHands) View.VISIBLE else View.GONE)
            if (showHands) {
                val half = 203f * s
                val l = (x0 + 395f * s - half).toInt(); val t = (y0 + 405f * s - half).toInt()
                v.setViewPadding(R.id.artHandsBox, l.coerceAtLeast(0), t.coerceAtLeast(0),
                    (Wi - l - (2 * half).toInt()).coerceAtLeast(0), (Hi - t - (2 * half).toInt()).coerceAtLeast(0))
            }

            // số giờ điện tử trên dải lụa
            val showDig = on(ctx, "aw_dig", true)
            v.setViewVisibility(R.id.artDigBox, if (showDig) View.VISIBLE else View.GONE)
            if (showDig) {
                val ts = 82f * s
                val top = (y0 + 525f * s - 1.024f * ts).toInt().coerceAtLeast(0)
                val l = (x0 + (896f - 170f) * s).toInt().coerceAtLeast(0)
                val r = (Wi - (x0 + (896f + 170f) * s)).toInt().coerceAtLeast(0)
                v.setViewPadding(R.id.artDigBox, l, top, r, 0)
                v.setTextViewTextSize(R.id.artDig, android.util.TypedValue.COMPLEX_UNIT_PX, ts)
                val fmt = if (Prefs.b(ctx, "h24", true)) "HH:mm" else "h:mm"
                v.setCharSequence(R.id.artDig, "setFormat24Hour", fmt)
                v.setCharSequence(R.id.artDig, "setFormat12Hour", fmt)
            }

            val fl = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            v.setOnClickPendingIntent(R.id.artRoot, PendingIntent.getActivity(ctx, 78,
                Intent(ctx, MainActivity::class.java).putExtra("tab", 0)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), fl))
            return v
        }
    }
}
