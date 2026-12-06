package com.example.clockweather

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import java.util.Calendar

/**
 * Widget "Lịch Tổng Hợp" (4x4, nền trong suốt):
 * thời tiết góc trên trái · giờ nhỏ | phút cực lớn (TextClock chạy trực tiếp) · thứ in hoa ·
 * số ngày 2 chữ số trong khung góc cam → hồng · tháng năm xoay dọc · lịch tháng có số tuần và âm lịch.
 * Ảnh nền vẽ trên khung thiết kế 1000 x 980 rồi giãn vừa widget; vị trí giờ/phút trong layout khớp theo tỷ lệ.
 */
class ComboWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) try { mgr.updateAppWidget(id, render(ctx)) } catch (e: Throwable) { }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_BOOT_COMPLETED -> updateAll(ctx)
        }
    }

    companion object {
        private const val DW = 1000f
        private const val DH = 980f
        private val THU = arrayOf("CHỦ NHẬT", "THỨ HAI", "THỨ BA", "THỨ TƯ", "THỨ NĂM", "THỨ SÁU", "THỨ BẢY")

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = try { mgr.getAppWidgetIds(ComponentName(ctx, ComboWidget::class.java)) } catch (e: Throwable) { IntArray(0) }
            if (ids.isEmpty()) return
            val v = render(ctx)
            for (id in ids) try { mgr.updateAppWidget(id, v) } catch (e: Throwable) { }
        }

        fun render(ctx: Context): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_combo)
            try { v.setImageViewBitmap(R.id.cbBg, background(ctx)) } catch (e: Throwable) { }
            val fl = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            v.setOnClickPendingIntent(R.id.cbRoot, PendingIntent.getActivity(ctx, 79,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), fl))
            return v
        }

        private fun font(ctx: Context, id: Int): Typeface =
            try { ResourcesCompat.getFont(ctx, id) ?: Typeface.DEFAULT_BOLD } catch (e: Throwable) { Typeface.DEFAULT_BOLD }

        private fun background(ctx: Context): Bitmap {
            val W = 1000; val H = 980
            val layer = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val c = Canvas(layer)
            val fBold = font(ctx, R.font.cb_inter_bold)
            val fSemi = font(ctx, R.font.cb_inter_semibold)
            val fMed = font(ctx, R.font.cb_inter_medium)
            val fMon = font(ctx, R.font.cb_montserrat_xb)
            val fCond = font(ctx, R.font.cal_cond_bold)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
            val WHITE = 0xFFFFFFFF.toInt(); val RED = 0xFFFF453A.toInt(); val YEL = 0xFFFFD60A.toInt()

            fun text(s: String, x: Float, y: Float, size: Float, tf: Typeface, color: Int, align: Paint.Align = Paint.Align.LEFT, maxW: Float = 0f) {
                p.typeface = tf; p.textSize = size; p.color = color; p.textAlign = align; p.style = Paint.Style.FILL
                var t = s
                if (maxW > 0f && p.measureText(t) > maxW) {
                    while (t.length > 1 && p.measureText("$t…") > maxW) t = t.dropLast(1)
                    t = "${t.trimEnd()}…"
                }
                c.drawText(t, x, y, p)
            }
            /** chữ căn giữa theo cả hai chiều quanh (cx, cy) */
            fun center(s: String, cx: Float, cy: Float, size: Float, tf: Typeface, color: Int) {
                p.typeface = tf; p.textSize = size; p.color = color; p.textAlign = Paint.Align.CENTER
                val fm = p.fontMetrics
                c.drawText(s, cx, cy - (fm.ascent + fm.descent) / 2f, p)
            }

            val now = Calendar.getInstance()

            // ---- thời tiết (góc trên trái)
            val w = try { WeatherRepo.cached(ctx) } catch (e: Throwable) { null }
            val unit = if (Prefs.b(ctx, "unitF", false)) "F" else "C"
            if (w != null) {
                val (desc, icon) = WeatherRepo.desc(w.code, w.isDay, w.wind)
                ContextCompat.getDrawable(ctx, icon)?.let { it.setBounds(36, 50, 176, 190); it.draw(c) }
                text(WeatherRepo.fmt(ctx, w.temp) + unit, 188f, 118f, 62f, fBold, WHITE)
                val city = try { WeatherRepo.cityName(ctx) } catch (e: Throwable) { "" }
                text(if (city.isNotBlank()) "$desc · $city" else desc, 190f, 160f, 27f, fSemi, 0xDCFFFFFF.toInt(), maxW = 340f)
                text("Cao ${WeatherRepo.fmt(ctx, w.max)} · Thấp ${WeatherRepo.fmt(ctx, w.min)}", 190f, 198f, 24f, fMed, 0xAAFFFFFF.toInt(), maxW = 340f)
            } else {
                ContextCompat.getDrawable(ctx, R.drawable.ic_w_partly)?.let { it.setBounds(36, 50, 176, 190); it.draw(c) }
                text("--°$unit", 188f, 118f, 62f, fBold, WHITE)
                text("Đang tải thời tiết…", 190f, 160f, 27f, fSemi, 0xDCFFFFFF.toInt())
            }

            // ---- vạch dọc giữa giờ và phút (giờ/phút là TextClock trong layout)
            p.color = 0xC8FFFFFF.toInt(); p.style = Paint.Style.FILL
            c.drawRoundRect(RectF(537f, 95f, 543f, 348f), 3f, 3f, p)

            // ---- thứ trong tuần, in hoa đậm
            text(THU[now.get(Calendar.DAY_OF_WEEK) - 1], 965f, 430f, 74f, fMon, WHITE, Paint.Align.RIGHT)

            // ---- khung góc chuyển màu cam → hồng
            val x0 = 40f; val y0 = 488f; val x1 = 335f; val y1 = 935f; val bw = 7f
            val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, y0, 0f, y1, 0xFFFF9628.toInt(), 0xFFFF2DA0.toInt(), Shader.TileMode.CLAMP)
            }
            c.drawRect(x0, y0, x1, y0 + bw, gp)
            c.drawRect(x0, y0, x0 + bw, y1, gp)
            c.drawRect(x0, y1 - bw, x1 + 8f, y1, gp)

            // ---- số ngày: luôn 2 chữ số, mọi ngày cùng một cỡ (lấy theo "28"), ép ngang nhẹ 18% cho vừa khung
            val day = "%02d".format(now.get(Calendar.DAY_OF_MONTH))
            p.typeface = fCond; p.textSize = 100f; p.textAlign = Paint.Align.CENTER; p.color = WHITE
            val rb = Rect(); p.getTextBounds("28", 0, 2, rb)
            val bx0 = x0 + bw + 12f; val bx1 = x1; val by0 = y0 + bw + 12f; val by1 = y1 - bw - 12f
            val sq = 0.82f
            val k = minOf((by1 - by0) / rb.height(), (bx1 - bx0) / (rb.width() * sq))
            p.textSize = 100f * k
            val db = Rect(); p.getTextBounds(day, 0, day.length, db)
            val cy = (by0 + by1) / 2f
            c.save(); c.translate((bx0 + bx1) / 2f, 0f); c.scale(sq, 1f)
            c.drawText(day, -(db.left + db.right) / 2f + 0f, cy - (db.top + db.bottom) / 2f, p.apply { textAlign = Paint.Align.LEFT; })
            c.restore()

            // ---- "Tháng M, YYYY" xoay dọc (đọc từ dưới lên)
            c.save(); c.translate(x1 + 41f, (y0 + y1) / 2f); c.rotate(-90f)
            center("Tháng ${now.get(Calendar.MONTH) + 1}, ${now.get(Calendar.YEAR)}", 0f, 0f, 30f, fSemi, 0xDCFFFFFF.toInt())
            c.restore()

            // ---- lịch tháng
            val gx0 = 395f; val gx1 = 985f; val cw = (gx1 - gx0) / 8f
            listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN").forEachIndexed { i, n ->
                center(n, gx0 + cw * (i + 1.5f), 500f, 26f, fSemi, if (i == 6) RED else 0xC8FFFFFF.toInt())
            }
            val todayY = now.get(Calendar.YEAR); val todayM = now.get(Calendar.MONTH); val todayD = now.get(Calendar.DAY_OF_MONTH)
            val first = Calendar.getInstance().apply { clear(); set(todayY, todayM, 1, 12, 0) }
            val lead = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7          // số ngày tháng trước ở hàng đầu (tuần bắt đầu thứ Hai)
            val dim = first.getActualMaximum(Calendar.DAY_OF_MONTH)
            val rows = (lead + dim + 6) / 7
            val ry0 = 535f; val rh = if (rows <= 5) 82f else 68f; val fs = if (rows <= 5) 1f else 0.86f
            val cell = (first.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -lead) }
            val wk = Calendar.getInstance().apply { firstDayOfWeek = Calendar.MONDAY; minimalDaysInFirstWeek = 4 }
            for (r in 0 until rows) {
                val top = ry0 + r * rh
                wk.timeInMillis = cell.timeInMillis
                // tuần đang ở: tô nền mờ
                val rowStart = cell.timeInMillis
                val probe = (cell.clone() as Calendar)
                var hasToday = false
                for (i in 0 until 7) {
                    if (probe.get(Calendar.YEAR) == todayY && probe.get(Calendar.MONTH) == todayM && probe.get(Calendar.DAY_OF_MONTH) == todayD) hasToday = true
                    probe.add(Calendar.DAY_OF_MONTH, 1)
                }
                if (hasToday) {
                    p.color = 0x28FFFFFF; p.style = Paint.Style.FILL
                    c.drawRoundRect(RectF(gx0 + cw * 0.95f, top + 4f, gx1, top + rh - 4f), 22f, 22f, p)
                }
                center(wk.get(Calendar.WEEK_OF_YEAR).toString(), gx0 + cw * 0.5f, top + rh * 0.42f, 24f * fs, fMed, 0x78FFFFFF)
                cell.timeInMillis = rowStart
                for (col in 0 until 7) {
                    val cx = gx0 + cw * (col + 1.5f)
                    val d = cell.get(Calendar.DAY_OF_MONTH); val m = cell.get(Calendar.MONTH); val y = cell.get(Calendar.YEAR)
                    val inMonth = m == todayM
                    val isToday = inMonth && d == todayD && y == todayY
                    var col1 = if (inMonth) WHITE else 0x6EFFFFFF
                    if (col == 6 && inMonth) col1 = RED
                    val dy = top + rh * 0.40f
                    if (isToday) {
                        p.color = RED; p.style = Paint.Style.FILL
                        c.drawCircle(cx, dy, 27f * fs, p); col1 = WHITE
                    }
                    center(d.toString(), cx, dy, 33f * fs, fBold, col1)
                    val l = LunarCalendar.convert(d, m + 1, y)
                    val lt = if (l.day == 1) "${l.day}/${l.month}" else l.day.toString()
                    val lc = if (l.day == 1 || l.day == 15) YEL else if (inMonth) 0x96FFFFFF.toInt() else 0x46FFFFFF
                    center(lt, cx, top + rh * 0.83f, 19f * fs, fMed, lc)
                    cell.add(Calendar.DAY_OF_MONTH, 1)
                }
            }

            // ---- bóng đổ mềm phía sau toàn bộ nội dung để chữ trắng rõ trên mọi hình nền
            val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val oc = Canvas(out)
            try {
                val off = IntArray(2)
                val blur = Paint().apply { maskFilter = BlurMaskFilter(8f, BlurMaskFilter.Blur.NORMAL) }
                val sh = layer.extractAlpha(blur, off)
                oc.drawBitmap(sh, off[0].toFloat(), off[1] + 2f, Paint().apply { color = 0x8C000000.toInt() })
                sh.recycle()
            } catch (e: Throwable) { }
            oc.drawBitmap(layer, 0f, 0f, null)
            layer.recycle()
            return out
        }
    }
}
