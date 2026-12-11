package com.example.clockweather

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar
import kotlin.concurrent.thread

class ClockWidget : AppWidgetProvider() {

    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REFRESH, Intent.ACTION_DATE_CHANGED, Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> { scheduleRefresh(ctx); run(ctx) }
            else -> super.onReceive(ctx, intent)
        }
    }

    override fun onEnabled(ctx: Context) { scheduleRefresh(ctx) }

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        scheduleRefresh(ctx)
        updateAll(ctx)
        run(ctx)
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle) {
        updateAll(ctx)
    }

    private fun run(ctx: Context) {
        val pr = goAsync()
        thread {
            try {
                // Tiết kiệm pin: dữ liệu còn mới (<10 phút) thì không tải lại; màn hình tắt thì chỉ tải khi cũ hơn 1 giờ
                // (mở máy lên app tự làm mới nếu cũ hơn 15 phút)
                val age = System.currentTimeMillis() - Prefs.sp(ctx).getLong("w_time", 0L)
                val screenOn = try { (ctx.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isInteractive } catch (e: Throwable) { true }
                if (age > 10 * 60_000L && (screenOn || age > 60 * 60_000L)) { WeatherRepo.refreshLocation(ctx); WeatherRepo.fetch(ctx) }
                updateAll(ctx)
            } finally { pr.finish() }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.example.clockweather.REFRESH"
        private val LAYOUTS = intArrayOf(R.layout.widget_f0, R.layout.widget_f1, R.layout.widget_f2, R.layout.widget_f3, R.layout.widget_f4)
        val PALETTE = listOf("#FFFFFF", "#FFE57F", "#7FE9F5", "#B9F6CA", "#FF9EC5", "#FFB74D").map { Color.parseColor(it) }
        private val GOLD = Color.parseColor("#FFD54F")

        const val REFRESH_MS = 30 * 60 * 1000L

        /** Hẹn lần cập nhật thời tiết kế tiếp sau 30 phút (mỗi lần chạy lại tự hẹn tiếp). */
        fun scheduleRefresh(ctx: Context) {
            try {
                val am = ctx.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
                val pi = PendingIntent.getBroadcast(ctx, 77, Intent(ctx, ClockWidget::class.java).setAction(ACTION_REFRESH),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                am.setAndAllowWhileIdle(android.app.AlarmManager.RTC, System.currentTimeMillis() + REFRESH_MS, pi)
            } catch (e: Exception) { }
        }

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, ClockWidget::class.java))
            for (id in ids) {
                val o = mgr.getAppWidgetOptions(id)
                val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300).coerceAtLeast(120)
                // dọc màn hình: rộng = MIN_WIDTH, cao = MAX_HEIGHT
                val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0).let { if (it > 0) it else o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 241) }.coerceAtLeast(100)
                try { mgr.updateAppWidget(id, build(ctx, w, h)) } catch (e: Throwable) { }
            }
            try { ArtWidget.updateAll(ctx) } catch (e: Throwable) { }
            try { ComboWidget.updateAll(ctx) } catch (e: Throwable) { }
            try { WeatherCalWidget.updateAll(ctx) } catch (e: Throwable) { }
            try { MapVnWidget.updateAll(ctx) } catch (e: Throwable) { }
            try { RongWidget.updateAll(ctx) } catch (e: Throwable) { }
            try { RobotWidget.updateAll(ctx) } catch (e: Throwable) { }
        }

        /**
         * Bấm vào giờ trên widget: mở ứng dụng Đồng hồ mặc định của máy (báo thức / hẹn giờ).
         * Máy không có ứng dụng nhận lệnh này thì mở app mình như bình thường.
         */
        fun clockIntent(ctx: Context): PendingIntent {
            val fl = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val show = Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = try { show.resolveActivity(ctx.packageManager) != null } catch (e: Throwable) { false }
            return if (ok) PendingIntent.getActivity(ctx, 90, show, fl)
            else PendingIntent.getActivity(ctx, 91, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), fl)
        }

        /** Gắn lệnh mở Đồng hồ của máy cho các ô giờ (id nào không có trong layout thì bỏ qua). */
        fun bindClock(ctx: Context, v: android.widget.RemoteViews, vararg ids: Int) {
            val pi = try { clockIntent(ctx) } catch (e: Throwable) { return }
            for (id in ids) try { v.setOnClickPendingIntent(id, pi) } catch (e: Throwable) { }
        }

        /** Hệ số thu chữ khi font hệ thống (font chủ đề) to hơn font chuẩn Roboto; 1 nếu gần bằng. */
        private fun fontFix(): Float = try {
            val p = android.graphics.Paint().apply { typeface = android.graphics.Typeface.SANS_SERIF; textSize = 100f }
            val fm = p.fontMetrics
            val f = minOf(132.7f / (fm.bottom - fm.top), 631.2f / p.measureText("Năm Bính Ngọ"), 1f)
            if (f > 0.95f) 1f else f.coerceAtLeast(0.7f)
        } catch (e: Throwable) { 1f }

        /** "Thành phố Hồ Chí Minh, TP. Hồ Chí Minh" -> "TP. Hồ Chí Minh"; "Thành phố X" -> "TP. X". */
        fun shortCity(s: String): String {
            fun core(x: String) = x.trim().removePrefix("Thành phố ").removePrefix("TP. ").removePrefix("TP ").removePrefix("Tỉnh ").trim()
            fun abbr(x: String) = x.trim().replace(Regex("^Thành phố "), "TP. ")
            val parts = s.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size >= 2 && core(parts[0]).equals(core(parts.last()), ignoreCase = true)) return abbr(parts.last()).let { if (it.startsWith("TP.")) it else it }
            return parts.joinToString(", ") { abbr(it) }
        }

        fun build(ctx: Context, wDp: Int = 300, hDp: Int = 220): RemoteViews {
            val v = RemoteViews(ctx.packageName, LAYOUTS[Prefs.i(ctx, "wfont", 0).coerceIn(0, 4)])
            val scale = Prefs.i(ctx, "wscale", 100) / 100f
            val colIdx = Prefs.i(ctx, "wcolor", 0).coerceIn(PALETTE.indices)
            val col = PALETTE[colIdx]

            // Máy có lưới 5 cột (vd vivo X200 Pro) làm widget 4x3 hẹp và cao hơn thiết kế (330 x 241):
            // thu nhỏ chữ theo tỷ lệ rộng/cao thực tế; cỡ chữ hệ thống to cũng không làm tràn chữ.
            val aspect = wDp.toFloat() / hDp.coerceAtLeast(1)
            // kéo to (vd 5x4): chữ trên khay to theo widget để bố cục cân như bản 4x3 (330 x 241)
            val grow = minOf(wDp / 330f, hDp / 241f)
            val fit = if (grow >= 1.12f) grow.coerceAtMost(1.6f) else (aspect / 1.25f).coerceIn(0.68f, 1f)
            val fontScale = ctx.resources.configuration.fontScale.coerceAtLeast(1f)
            // Font chủ đề của máy (vd vivo) to/cao hơn font chuẩn -> thu chữ trên khay cho vừa khung
            val ff = fontFix()
            fun tx(id: Int, t: CharSequence?, sp: Float, c: Int) {
                if (t != null) v.setTextViewText(id, t)
                v.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sp * scale * fit * ff / fontScale)
                v.setTextColor(id, c)
            }

            // khay kính 3D (kiểu kính + mức bo góc)
            v.setImageViewResource(R.id.shelf, Themes.shelf(ctx))
            v.setInt(R.id.shelf, "setImageAlpha", Prefs.i(ctx, "walpha", 100).coerceIn(0, 100) * 255 / 100)

            // số giờ phút: TextClock, cỡ chữ tự co theo thẻ (autosize trong layout)
            val hf = if (Prefs.b(ctx, "h24", true)) "HH" else "hh"
            v.setCharSequence(R.id.clkHour, "setFormat12Hour", hf)
            v.setCharSequence(R.id.clkHour, "setFormat24Hour", hf)
            val seamVis = if (Prefs.b(ctx, "w_seam", true)) View.VISIBLE else View.GONE
            v.setViewVisibility(R.id.seamH, seamVis); v.setViewVisibility(R.id.seamM, seamVis)
            val clipVis = if (Prefs.b(ctx, "w_clips", true)) View.VISIBLE else View.GONE
            for (cid in intArrayOf(R.id.clpH1, R.id.clpH2, R.id.clpM1, R.id.clpM2)) v.setViewVisibility(cid, clipVis)

            // dải chữ + cánh phía trên hai thẻ (tắt được trong Tùy chỉnh widget)
            val hdr = if (Prefs.b(ctx, "hdr_on", true)) try { HeaderArt.make(ctx) } catch (e: Throwable) { null } else null
            val on = hdr != null
            if (on) v.setImageViewBitmap(R.id.ivHeader, hdr)
            v.setViewVisibility(R.id.hdrBox, if (on) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.rodTopOff, if (on) View.GONE else View.VISIBLE)
            v.setViewVisibility(R.id.rodBotOff, if (on) View.GONE else View.VISIBLE)
            v.setViewVisibility(R.id.rodTopOn, if (on) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.rodBotOn, if (on) View.VISIBLE else View.GONE)

            // kiểu thẻ số: 0 = thẻ trắng (cũ), 1 = Glass Slab (kính trong, số trắng) — mặc định
            val slab = Prefs.i(ctx, "wcard", 1) == 1
            val dens = ctx.resources.displayMetrics.density
            if (slab) {
                val cwDp = ((wDp - 32f) / 2f - 2f).coerceAtLeast(40f)
                val chDp = (hDp * 0.66f * (if (on) 0.81f else 1f) - 3f).coerceAtLeast(40f)
                val bw = (cwDp * dens).toInt().coerceIn(60, 700); val bh = (chDp * dens).toInt().coerceIn(60, 700)
                try {
                    val bmp = android.graphics.Bitmap.createBitmap(bw, bh, android.graphics.Bitmap.Config.ARGB_8888)
                    SlabGlass.draw(android.graphics.Canvas(bmp), bw.toFloat(), bh.toFloat(), dens, 26f, 0, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG))
                    v.setImageViewBitmap(R.id.slabH, bmp); v.setImageViewBitmap(R.id.slabM, bmp)
                } catch (e: Throwable) { }
            }
            for (cid in intArrayOf(R.id.cardH, R.id.cardM)) v.setInt(cid, "setBackgroundResource", if (slab) 0 else R.drawable.card_white)
            // kiểu Slab: ẩn thanh kim loại ngang phía sau và các kẹp kim loại
            // kiểu Slab: thanh sắt gốc chỉ hiện ngoài phần nền kính (hai đầu và khe giữa), bị cắt bỏ phía sau hai thẻ.
            // Kẹp kim loại vẫn theo nút bật/tắt trong tùy chỉnh.
            v.setViewVisibility(R.id.rodImg, View.VISIBLE)
            var rodDone = false
            if (slab) {
                try {
                    val cwDp = ((wDp - 32f) / 2f - 2f).coerceAtLeast(40f)
                    val rw = ((wDp - 12f) * dens).toInt().coerceIn(60, 1400); val rh = (hDp * 0.26f * dens).toInt().coerceIn(8, 400)
                    val rb = android.graphics.Bitmap.createBitmap(rw, rh, android.graphics.Bitmap.Config.ARGB_8888)
                    val cv = android.graphics.Canvas(rb)
                    val dr = ctx.resources.getDrawable(R.drawable.rod_metal, null)
                    dr.setBounds(0, 0, rw, rh); dr.draw(cv)
                    val clear = android.graphics.Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR) }
                    val x1 = 10f * dens; val x2 = x1 + cwDp * dens
                    val x3 = x2 + 4f * dens; val x4 = x3 + cwDp * dens
                    cv.drawRect(x1, 0f, x2, rh.toFloat(), clear)
                    cv.drawRect(x3, 0f, x4, rh.toFloat(), clear)
                    v.setImageViewBitmap(R.id.rodImg, rb); rodDone = true
                } catch (e: Throwable) { }
            }
            if (!rodDone) v.setImageViewResource(R.id.rodImg, R.drawable.rod_metal)
            for (sid in intArrayOf(R.id.slabH, R.id.slabM)) v.setViewVisibility(sid, if (slab) View.VISIBLE else View.GONE)
            for (tid in intArrayOf(R.id.clkHour, R.id.clkMin)) v.setTextColor(tid, if (slab) Color.WHITE else Color.parseColor("#141B2A"))
            for (tid in intArrayOf(R.id.lblH, R.id.lblM)) v.setTextColor(tid, if (slab) 0xE6FFFFFF.toInt() else Color.parseColor("#222222"))
            for (tid in intArrayOf(R.id.seamH, R.id.seamM)) v.setInt(tid, "setBackgroundColor", if (slab) 0x66FFFFFF else 0x66A8A8A8)

            // chữ trên khay kính: ngày, âm lịch
            val now = Calendar.getInstance()
            tx(R.id.tvDate, Vn.dateShort(now), 12f, col)
            val (l1, l2) = Vn.lunarLines(now)
            val showL = Prefs.b(ctx, "w_lunar", true)
            val hol = Holidays.todayLabel(ctx)
            tx(R.id.tvLunar1, l1, 13f, col)
            if (hol != null) tx(R.id.tvLunar2, hol, 13f, GOLD) else tx(R.id.tvLunar2, l2, 13f, col)
            val vis = if (showL) View.VISIBLE else View.INVISIBLE
            v.setViewVisibility(R.id.tvLunar1, vis); v.setViewVisibility(R.id.tvLunar2, vis)

            // quả cầu thời tiết: giới hạn theo chiều rộng để không đè lên chữ khi widget hẹp
            run {
                val d = ctx.resources.displayMetrics.density
                val boxH = hDp * 0.39f
                val maxIcon = wDp * 0.29f
                val pad = if (boxH > maxIcon) ((boxH - maxIcon) / 2f * d).toInt() else 0
                v.setViewPadding(R.id.ivIcon, 0, pad, 0, pad)
            }

            // thời tiết: góc phải
            run {
                // tên nơi ở: rút gọn tên lặp; dài quá thì chữ tự nhỏ lại, không lấn sang icon thời tiết
                val city = shortCity(WeatherRepo.cityName(ctx))
                val base = 11f * scale * fit * ff / fontScale
                val maxWdp = (wDp * 0.5f - 42f).coerceAtLeast(60f)
                val pp = android.graphics.Paint().apply { typeface = android.graphics.Typeface.SANS_SERIF; textSize = base * fontScale * 10f }
                val wdp = pp.measureText(city) / 10f
                val sz = if (wdp > maxWdp) (base * maxWdp / wdp).coerceAtLeast(base * 0.62f) else base
                v.setTextViewText(R.id.tvCity, city)
                v.setTextViewTextSize(R.id.tvCity, TypedValue.COMPLEX_UNIT_SP, sz)
                v.setTextColor(R.id.tvCity, col)
            }
            val w = WeatherRepo.cached(ctx)
            if (w != null) {
                val (txt, icon) = WeatherRepo.desc(w.code, w.isDay, w.wind)
                tx(R.id.tvCond, txt, 13f, col)
                v.setImageViewResource(R.id.ivIcon, icon)
                tx(R.id.tvTemp, WeatherRepo.fmt(ctx, w.temp), 24f, col)
            } else {
                tx(R.id.tvCond, if (WeatherRepo.lastError(ctx) != null) "Lỗi mạng" else "Đang tải…", 13f, col)
                v.setImageViewResource(R.id.ivIcon, R.drawable.ic_w_partly)
                tx(R.id.tvTemp, "--°", 24f, col)
            }

            val fl = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            fun open(i: Int) = PendingIntent.getActivity(ctx, 10 + i,
                Intent(ctx, MainActivity::class.java).putExtra("tab", i)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), fl)
            v.setOnClickPendingIntent(R.id.content, open(0))
            v.setOnClickPendingIntent(R.id.tvCity, open(4))
            v.setOnClickPendingIntent(R.id.tvTemp, open(2))
            v.setOnClickPendingIntent(R.id.ivIcon, PendingIntent.getBroadcast(ctx, 1,
                Intent(ctx, ClockWidget::class.java).setAction(ACTION_REFRESH), fl))
            bindClock(ctx, v, R.id.clkHour, R.id.clkMin)
            return v
        }
    }
}
