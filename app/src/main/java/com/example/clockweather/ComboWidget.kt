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
import androidx.core.content.res.ResourcesCompat
import java.util.Calendar

/**
 * Widget "Lịch Tổng Hợp" (4x4, nền trong suốt):
 * thời tiết góc trên trái · giờ nhỏ | phút cực lớn (TextClock chạy trực tiếp) · thứ in hoa ·
 * số ngày 2 chữ số trong khung góc cam → hồng · tháng năm xoay dọc · lịch tháng có âm lịch.
 * Ảnh nền vẽ trên khung thiết kế 1000 x 980 rồi giãn vừa widget; vị trí giờ/phút trong layout khớp theo tỷ lệ.
 */
class ComboWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) try { mgr.updateAppWidget(id, render(ctx, mgr, id)) } catch (e: Throwable) { }
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, o: android.os.Bundle) {
        try { mgr.updateAppWidget(id, render(ctx, mgr, id)) } catch (e: Throwable) { }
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
        /** Bảng màu tùy chỉnh: 8 màu trơn (dùng được cho cả số phút) + 6 màu chuyển sắc (chữ thứ, số ngày). */
        data class Swatch(val name: String, val top: Int, val bottom: Int)
        val SWATCHES = listOf(
            Swatch("Trắng", 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt()),
            Swatch("Vàng", 0xFFFFD60A.toInt(), 0xFFFFD60A.toInt()),
            Swatch("Cam", 0xFFFF9628.toInt(), 0xFFFF9628.toInt()),
            Swatch("Hồng", 0xFFFF78BE.toInt(), 0xFFFF78BE.toInt()),
            Swatch("Đỏ", 0xFFFF453A.toInt(), 0xFFFF453A.toInt()),
            Swatch("Xanh ngọc", 0xFF64DCFF.toInt(), 0xFF64DCFF.toInt()),
            Swatch("Xanh lá", 0xFF50DC78.toInt(), 0xFF50DC78.toInt()),
            Swatch("Tím", 0xFFAF82FF.toInt(), 0xFFAF82FF.toInt()),
            Swatch("Hoàng hôn", 0xFFFF9628.toInt(), 0xFFFF2DA0.toInt()),
            Swatch("Hồng phấn", 0xFFFFFFFF.toInt(), 0xFFFF78BE.toInt()),
            Swatch("Nắng vàng", 0xFFFFE65A.toInt(), 0xFFFF781E.toInt()),
            Swatch("Đại dương", 0xFF64DCFF.toInt(), 0xFFAF6EFF.toInt()),
            Swatch("Ngọn lửa", 0xFFFFD60A.toInt(), 0xFFFF3B30.toInt()),
            Swatch("Kẹo ngọt", 0xFFFF9AD5.toInt(), 0xFF8A7BFF.toInt()),
        )
        const val SOLIDS = 8
        const val K_MIN = "cb_col_min"; const val K_NAME = "cb_col_name"; const val K_DAY = "cb_col_day"
        fun sw(ctx: Context, key: String, solidOnly: Boolean = false): Swatch {
            val i = Prefs.i(ctx, key, 0).coerceIn(0, SWATCHES.size - 1)
            return SWATCHES[if (solidOnly && i >= SOLIDS) 0 else i]
        }

        private val THU = arrayOf("CHỦ NHẬT", "THỨ HAI", "THỨ BA", "THỨ TƯ", "THỨ NĂM", "THỨ SÁU", "THỨ BẢY")

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = try { mgr.getAppWidgetIds(ComponentName(ctx, ComboWidget::class.java)) } catch (e: Throwable) { IntArray(0) }
            if (ids.isEmpty()) return
            for (id in ids) try { mgr.updateAppWidget(id, render(ctx, mgr, id)) } catch (e: Throwable) { }
        }

        /** Bản cho từng widget: giữ đúng tỷ lệ thiết kế trên máy có ô widget khác tỷ lệ. */
        fun render(ctx: Context, mgr: AppWidgetManager, id: Int): RemoteViews {
            val v = render(ctx)
            val (w, h) = WidgetFit.sizeDp(ctx, mgr, id)
            WidgetFit.apply(v, WidgetFit.pads(ctx, w, h, 1000f, 980f), R.id.cbBg, R.id.cbBox1, R.id.cbBox2)
            return v
        }

        fun render(ctx: Context): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_combo)
            try { v.setImageViewBitmap(R.id.cbBg, background(ctx)) } catch (e: Throwable) { }
            v.setTextColor(R.id.cbMin, sw(ctx, K_MIN, true).top)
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
                val desc = WeatherRepo.desc(w.code, w.isDay, w.wind).first
                FlatWx.draw(c, FlatWx.kind(w.code, w.wind), w.isDay, 36f, 50f, 140f)
                // dòng 1: nhiệt độ + trạng thái (Nắng, Ít mây…) đứng cạnh nhau
                val tStr = WeatherRepo.fmt(ctx, w.temp) + unit
                text(tStr, 188f, 118f, 62f, fBold, WHITE)
                p.typeface = fBold; p.textSize = 62f
                val tx = 188f + p.measureText(tStr) + 14f
                text(desc, tx, 118f, 32f, fBold, WHITE, maxW = 530f - tx)
                // dòng 2: ghim vị trí + tên nơi ở
                val city = try { WeatherRepo.cityName(ctx) } catch (e: Throwable) { "" }
                if (city.isNotBlank()) {
                    val pin = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE53935.toInt() }
                    c.drawCircle(200f, 144f, 9f, pin)
                    c.drawPath(android.graphics.Path().apply { moveTo(192.3f, 148f); lineTo(207.7f, 148f); lineTo(200f, 164f); close() }, pin)
                    c.drawCircle(200f, 144f, 3.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WHITE })
                    text(city, 216f, 161f, 29f, fSemi, WHITE, maxW = 314f)
                }
                text("Cao ${WeatherRepo.fmt(ctx, w.max)} · Thấp ${WeatherRepo.fmt(ctx, w.min)}", 190f, 201f, 26f, fSemi, 0xE6FFFFFF.toInt(), maxW = 325f)
            } else {
                FlatWx.draw(c, "partly", true, 36f, 50f, 140f)
                text("--°$unit", 188f, 118f, 62f, fBold, WHITE)
                text("Đang tải thời tiết…", 190f, 161f, 29f, fSemi, WHITE)
            }

            // ---- vạch dọc giữa giờ và phút (giờ/phút là TextClock trong layout)
            p.color = 0xC8FFFFFF.toInt(); p.style = Paint.Style.FILL
            c.drawRoundRect(RectF(537f, 95f, 543f, 348f), 3f, 3f, p)

            // ---- thứ trong tuần, in hoa đậm
            run {
                val n = sw(ctx, K_NAME)
                p.typeface = fMon; p.textSize = 74f
                if (n.top != n.bottom) p.shader = LinearGradient(0f, 430f - 74f * 0.72f, 0f, 430f, n.top, n.bottom, Shader.TileMode.CLAMP)
                text(THU[now.get(Calendar.DAY_OF_WEEK) - 1], 965f, 430f, 74f, fMon, n.top, Paint.Align.RIGHT)
                p.shader = null
            }

            // ---- dòng âm lịch viết tắt phía trên khung số ngày
            run {
                val l = LunarCalendar.convert(now.get(Calendar.DAY_OF_MONTH), now.get(Calendar.MONTH) + 1, now.get(Calendar.YEAR))
                val lt = "ÂL ${l.day}/${l.month}${if (l.leap) " nhuận" else ""} · ${LunarCalendar.canChi(l.year)}"
                // căn giữa trên cạnh trên của khung số ngày (x 40 → 400)
                text(lt, 220f, 472f, 29f, fBold, WHITE, Paint.Align.CENTER, maxW = 360f)
            }

            // ---- khung góc chuyển màu cam → hồng
            val x0 = 40f; val y0 = 488f; val x1 = 400f; val y1 = 935f; val bw = 7f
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
            val bx0 = x0 + bw + 8f; val bx1 = x1 - 4f; val by0 = y0 + bw + 12f; val by1 = y1 - bw - 12f
            val sq = 0.82f
            val k = minOf((by1 - by0) / rb.height(), (bx1 - bx0) / (rb.width() * sq))
            p.textSize = 100f * k
            val db = Rect(); p.getTextBounds(day, 0, day.length, db)
            val cy = (by0 + by1) / 2f
            c.save(); c.translate((bx0 + bx1) / 2f, 0f); c.scale(sq, 1f)
            val dsw = sw(ctx, K_DAY)
            val base = cy - (db.top + db.bottom) / 2f
            p.color = dsw.top
            if (dsw.top != dsw.bottom) p.shader = LinearGradient(0f, base + db.top, 0f, base + db.bottom, dsw.top, dsw.bottom, Shader.TileMode.CLAMP)
            c.drawText(day, -(db.left + db.right) / 2f + 0f, base, p.apply { textAlign = Paint.Align.LEFT; })
            p.shader = null
            c.restore()

            // ---- "Tháng M, YYYY" xoay dọc (đọc từ dưới lên)
            c.save(); c.translate(x1 + 41f, (y0 + y1) / 2f); c.rotate(-90f)
            center("Tháng ${now.get(Calendar.MONTH) + 1}, ${now.get(Calendar.YEAR)}", 0f, 0f, 32f, fBold, WHITE)
            c.restore()

            // ---- lịch tháng
            val gx0 = 455f; val gx1 = 990f; val cw = (gx1 - gx0) / 7f
            listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN").forEachIndexed { i, n ->
                center(n, gx0 + cw * (i + 0.5f), 500f, 29f, fBold, if (i == 6) RED else WHITE)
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
                    c.drawRoundRect(RectF(gx0 + 4f, top + 4f, gx1, top + rh - 4f), 22f, 22f, p)
                }
                cell.timeInMillis = rowStart
                for (col in 0 until 7) {
                    val cx = gx0 + cw * (col + 0.5f)
                    val d = cell.get(Calendar.DAY_OF_MONTH); val m = cell.get(Calendar.MONTH); val y = cell.get(Calendar.YEAR)
                    val inMonth = m == todayM
                    val isToday = inMonth && d == todayD && y == todayY
                    var col1 = if (inMonth) WHITE else 0x8CFFFFFF.toInt()
                    if (col == 6 && inMonth) col1 = RED
                    val dy = top + rh * 0.37f
                    if (isToday) {
                        p.color = RED; p.style = Paint.Style.FILL
                        c.drawCircle(cx, dy, 27f * fs, p); col1 = WHITE
                    }
                    center(d.toString(), cx, dy, 33f * fs, fBold, col1)
                    val l = LunarCalendar.convert(d, m + 1, y)
                    val lt = if (l.day == 1) "${l.day}/${l.month}" else l.day.toString()
                    val lc = if (l.day == 1 || l.day == 15) YEL else if (inMonth) 0xE6FFFFFF.toInt() else 0x78FFFFFF
                    center(lt, cx, top + rh * 0.80f, 23f * fs, fSemi, lc)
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
                oc.drawBitmap(sh, off[0].toFloat(), off[1] + 2f, Paint().apply { color = 0xA6000000.toInt() })
                sh.recycle()
            } catch (e: Throwable) { }
            oc.drawBitmap(layer, 0f, 0f, null)
            layer.recycle()
            return out
        }
    }
}
