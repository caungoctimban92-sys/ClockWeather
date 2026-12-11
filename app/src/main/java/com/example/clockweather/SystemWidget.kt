package com.example.clockweather

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.usage.StorageStatsManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.os.storage.StorageManager
import android.provider.Settings
import android.view.View
import android.widget.RemoteViews

/**
 * Widget "Hệ thống": 4 vòng Pin · Nhiệt độ pin · RAM · ROM, nền trong suốt viền kính lỏng.
 * Không chạy ngầm: vẽ lại khi pin đổi % / nhiệt độ đổi ≥1°C (nghe ké bộ thu pin của App)
 * và làm mới ~15 phút bằng hẹn giờ linh hoạt (không đánh thức máy).
 */
class SystemWidget : AppWidgetProvider() {

    data class Info(
        val level: Int, val charging: Boolean, val temp: Float,
        val ramUsed: Long, val ramTotal: Long, val romUsed: Long, val romTotal: Long
    )

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val info = read(ctx)
        for (id in ids) push(ctx, mgr, id, info)
        schedule(ctx)
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, o: Bundle) {
        push(ctx, mgr, id, read(ctx))
    }

    override fun onEnabled(ctx: Context) { schedule(ctx) }

    override fun onDisabled(ctx: Context) {
        (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(tickIntent(ctx))
    }

    override fun onReceive(ctx: Context, i: Intent) {
        super.onReceive(ctx, i)
        when (i.action) {
            AppWidgetManager.ACTION_APPWIDGET_UPDATE, AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED,
            AppWidgetManager.ACTION_APPWIDGET_ENABLED, AppWidgetManager.ACTION_APPWIDGET_DISABLED,
            AppWidgetManager.ACTION_APPWIDGET_DELETED -> {}
            else -> updateAll(ctx)
        }
    }

    companion object {
        private const val ACT_TICK = "com.example.clockweather.SYSTEM_TICK"
        private val SLOTS = intArrayOf(R.id.syS0, R.id.syS1, R.id.syS2, R.id.syS3, R.id.syS4, R.id.syS5)
        private var lastSig = ""

        const val K_BAT = 0; const val K_TEMP = 1; const val K_RAM = 2; const val K_ROM = 3

        fun ids(ctx: Context): IntArray = try {
            AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, SystemWidget::class.java))
        } catch (e: Exception) { IntArray(0) }

        fun updateAll(ctx: Context) {
            val ids = ids(ctx)
            if (ids.isEmpty()) return
            val mgr = AppWidgetManager.getInstance(ctx)
            val info = read(ctx)
            lastSig = sig(info)
            for (id in ids) push(ctx, mgr, id, info)
        }

        private fun sig(i: Info) = "${i.level}/${i.charging}/${Math.round(i.temp)}"

        /** Gọi mỗi khi hệ thống báo pin (rất dày): chỉ vẽ lại khi % / sạc / nhiệt độ (làm tròn 1°C) đổi. */
        fun onBatteryTick(ctx: Context) {
            if (ids(ctx).isEmpty()) return
            val b = battery(ctx)
            val s = "${b.first}/${b.second}/${Math.round(b.third)}"
            if (s == lastSig) return
            updateAll(ctx)
        }

        private fun push(ctx: Context, mgr: AppWidgetManager, id: Int, info: Info) {
            val o = try { mgr.getAppWidgetOptions(id) } catch (e: Exception) { null }
            val w = o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
            val h = o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0
            val rows = if (w > 0 && h > 0) BatteryWidget.rowsFor(4, w, h) else 2
            // mỗi vòng đủ rộng thì hiện thêm GB dưới RAM / ROM
            val cellW = if (w > 0) w.toFloat() / (if (rows == 2) 2 else 4) else 0f
            val detail = cellW >= 118f
            try { mgr.updateAppWidget(id, views(ctx, info, rows, detail)) } catch (e: Exception) { }
        }

        /** Xem trước trong app: số liệu thật, xếp 1 hàng. */
        /** Số đo gần nhất (giữ trong bộ nhớ) để ô xem trước hiện ngay, không phải chờ đọc bộ nhớ máy. */
        @Volatile var last: Info? = null

        fun preview(ctx: Context): RemoteViews = views(ctx, last ?: read(ctx), 1, false)
        fun preview(ctx: Context, info: Info): RemoteViews = views(ctx, info, 1, false)

        fun views(ctx: Context, info: Info, rows: Int, detail: Boolean): RemoteViews {
            val rv = RemoteViews(ctx.packageName, R.layout.widget_system)
            for (s in SLOTS) rv.setViewVisibility(s, View.GONE)
            rv.setViewVisibility(R.id.syRow1, if (rows == 2) View.VISIBLE else View.GONE)
            val order = intArrayOf(K_BAT, K_TEMP, K_RAM, K_ROM)
            val slots = if (rows == 2) intArrayOf(SLOTS[0], SLOTS[1], SLOTS[4], SLOTS[5]) else intArrayOf(SLOTS[0], SLOTS[1], SLOTS[2], SLOTS[3])
            for (k in 0 until 4) {
                val slot = slots[k]
                rv.setViewVisibility(slot, View.VISIBLE)
                rv.setImageViewBitmap(slot, ring(info, order[k], detail))
                openFor(ctx, order[k])?.let { rv.setOnClickPendingIntent(slot, it) }
            }
            return rv
        }

        // ---------- chạm vòng → mở cài đặt máy ----------

        private fun openFor(ctx: Context, kind: Int): PendingIntent? {
            val tries = when (kind) {
                K_BAT, K_TEMP -> listOf(Intent(Intent.ACTION_POWER_USAGE_SUMMARY), Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
                K_RAM -> listOf(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS), Intent(Settings.ACTION_DEVICE_INFO_SETTINGS))
                else -> listOf(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS), Intent(Settings.ACTION_DEVICE_INFO_SETTINGS))
            } + Intent(Settings.ACTION_SETTINGS)
            val pm = ctx.packageManager
            val it = tries.firstOrNull { t -> try { t.resolveActivity(pm) != null } catch (e: Exception) { false } } ?: return null
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return PendingIntent.getActivity(ctx, 7900 + kind, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        // ---------- đọc số liệu ----------

        /** (% pin, đang sạc, nhiệt độ °C) */
        fun battery(ctx: Context): Triple<Int, Boolean, Float> {
            var level = -1; var charging = false; var temp = Float.NaN
            try {
                val i = ctx.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                if (i != null) {
                    val l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                    if (l >= 0 && sc > 0) level = l * 100 / sc
                    val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL ||
                        i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                    val t = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                    if (t != Int.MIN_VALUE) temp = t / 10f
                }
            } catch (e: Exception) { }
            if (level < 0) level = BatteryWidget.phone(ctx).level
            return Triple(level.coerceIn(-1, 100), charging, temp)
        }

        fun read(ctx: Context): Info {
            val b = battery(ctx)
            var rt = 0L; var ru = 0L
            try {
                val mi = ActivityManager.MemoryInfo()
                (ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi)
                rt = mi.totalMem; ru = (mi.totalMem - mi.availMem).coerceAtLeast(0)
            } catch (e: Exception) { }
            var st = 0L; var su = 0L
            if (android.os.Build.VERSION.SDK_INT >= 26) try {
                // dung lượng "danh nghĩa" (vd 256 GB) giống trong Cài đặt của máy
                val ssm = ctx.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
                st = ssm.getTotalBytes(StorageManager.UUID_DEFAULT)
                su = st - ssm.getFreeBytes(StorageManager.UUID_DEFAULT)
            } catch (e: Exception) { }
            if (st <= 0) {
                try {
                    val fs = StatFs(Environment.getDataDirectory().path)
                    st = fs.totalBytes; su = fs.totalBytes - fs.availableBytes
                } catch (e2: Exception) { }
            }
            return Info(b.first, b.second, b.third, ru, rt, su.coerceAtLeast(0), st).also { last = it }
        }

        // ---------- vẽ một vòng ----------

        private const val BW = 260; private const val BH = 330
        private const val GREEN = 0xFF34C759.toInt(); private const val YELLOW = 0xFFFFCC00.toInt(); private const val RED = 0xFFFF3B30.toInt()

        private fun pct(u: Long, t: Long) = if (t > 0) (u * 100 / t).toInt().coerceIn(0, 100) else -1

        private fun gb(b: Long, ram: Boolean): String {
            val v = if (ram) b / 1073741824.0 else b / 1e9
            return if (v >= 100 || (v >= 10 && Math.abs(v - Math.round(v)) < 0.05)) Math.round(v).toString()
            else String.format("%.1f", v).replace('.', ',')
        }

        private fun ramTotalLabel(b: Long): String {
            // RAM máy báo thiếu một ít so với số in trên hộp (vd 11,2 → 12): làm tròn lên số chẵn GB gần nhất
            val v = b / 1073741824.0
            return Math.ceil(v).toInt().toString()
        }

        fun ring(info: Info, kind: Int, detail: Boolean): Bitmap {
            val bw = if (detail) 330 else BW
            val b = Bitmap.createBitmap(bw, BH, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val cx = bw / 2f; val cy = 112f; val r = 92f; val sw = 22f
            val oval = RectF(cx - r, cy - r, cx + r, cy + r)

            val value: Float; val frac: Float; val col: Int; val main: String; val label: String
            when (kind) {
                K_BAT -> {
                    value = info.level.toFloat(); frac = info.level / 100f
                    col = when { info.level < 0 -> 0x80FFFFFF.toInt(); info.level < 20 -> RED; info.level < 50 -> YELLOW; else -> GREEN }
                    main = if (info.level >= 0) "${info.level}%" else "--"
                    label = if (info.charging) "Đang sạc" else "Pin"
                }
                K_TEMP -> {
                    value = info.temp; frac = if (info.temp.isNaN()) 0f else (info.temp / 50f).coerceIn(0f, 1f)
                    col = when { info.temp.isNaN() -> 0x80FFFFFF.toInt(); info.temp < 38f -> GREEN; info.temp < 43f -> YELLOW; else -> RED }
                    main = if (info.temp.isNaN()) "--" else String.format("%.1f°C", info.temp).replace('.', ',')
                    label = "Nhiệt độ pin"
                }
                K_RAM -> {
                    val p = pct(info.ramUsed, info.ramTotal); value = p.toFloat(); frac = p / 100f
                    col = when { p < 0 -> 0x80FFFFFF.toInt(); p < 70 -> GREEN; p < 85 -> YELLOW; else -> RED }
                    main = if (p >= 0) "$p%" else "--"
                    label = if (detail && info.ramTotal > 0) "RAM · ${gb(info.ramUsed, true)}/${ramTotalLabel(info.ramTotal)} GB" else "RAM"
                }
                else -> {
                    val p = pct(info.romUsed, info.romTotal); value = p.toFloat(); frac = p / 100f
                    col = when { p < 0 -> 0x80FFFFFF.toInt(); p < 70 -> GREEN; p < 85 -> YELLOW; else -> RED }
                    main = if (p >= 0) "$p%" else "--"
                    label = if (detail && info.romTotal > 0) "ROM · ${gb(info.romUsed, false)}/${gb(info.romTotal, false)} GB" else "ROM"
                }
            }

            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = sw }
            p.color = 0x46FFFFFF; c.drawOval(oval, p)
            if (frac > 0f && value >= 0f) {
                p.color = col
                if (frac >= 1f) c.drawOval(oval, p)
                else { p.strokeCap = Paint.Cap.ROUND; c.drawArc(oval, -90f, 360f * frac, false, p) }
            }
            drawIcon(c, kind, cx, cy, r * 0.95f, kind == K_BAT && info.charging)

            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; textAlign = Paint.Align.CENTER
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                setShadowLayer(7f, 0f, 2f, 0xF2000000.toInt())
            }
            tp.textSize = 50f; fit(tp, main, bw - 8f)
            c.drawText(main, cx, 268f, tp)
            tp.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            tp.textSize = 31f; fit(tp, label, bw - 8f)
            c.drawText(label, cx, 314f, tp)
            return b
        }

        private fun fit(p: Paint, s: String, maxW: Float) {
            val w = p.measureText(s)
            if (w > maxW) p.textSize = p.textSize * maxW / w
        }

        /** Icon trắng nét liền vẽ trên lưới 24×24, tâm (x, y), cạnh s. */
        private fun drawIcon(c: Canvas, kind: Int, x: Float, y: Float, s: Float, charging: Boolean) {
            val k = s / 24f
            fun X(v: Float) = x + (v - 12f) * k
            fun Y(v: Float) = y + (v - 12f) * k
            val st = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 2.1f * k; strokeCap = Paint.Cap.ROUND }
            val fl = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
            fun rr(l: Float, t: Float, r: Float, b: Float, rad: Float, pt: Paint) = c.drawRoundRect(RectF(X(l), Y(t), X(r), Y(b)), rad * k, rad * k, pt)
            when (kind) {
                K_BAT -> {
                    rr(2.5f, 7f, 19.5f, 17f, 2.5f, st); rr(20.3f, 10f, 22f, 14f, 0.8f, fl)
                    if (charging) {
                        val path = Path().apply {
                            moveTo(X(12f), Y(8.3f)); lineTo(X(8.3f), Y(12.6f)); lineTo(X(11f), Y(12.6f))
                            lineTo(X(10f), Y(15.7f)); lineTo(X(13.9f), Y(11.3f)); lineTo(X(11.3f), Y(11.3f)); close()
                        }
                        c.drawPath(path, Paint(fl).apply { color = GREEN })
                    } else rr(4.6f, 9.1f, 13f, 14.9f, 1f, fl)
                }
                K_TEMP -> {
                    rr(8f, 2.5f, 13f, 15f, 2.5f, st)
                    c.drawCircle(X(10.5f), Y(17.5f), 4.3f * k, fl)
                    c.drawLine(X(10.5f), Y(7f), X(10.5f), Y(16f), st)
                    for (yy in floatArrayOf(5f, 8f, 11f)) c.drawLine(X(15.5f), Y(yy), X(19f), Y(yy), st)
                }
                K_RAM -> {
                    rr(6f, 6f, 18f, 18f, 1.6f, st)
                    c.drawRect(X(9.5f), Y(9.5f), X(14.5f), Y(14.5f), fl)
                    for (t in floatArrayOf(8.5f, 12f, 15.5f)) {
                        c.drawLine(X(t), Y(2.5f), X(t), Y(5f), st); c.drawLine(X(t), Y(19f), X(t), Y(21.5f), st)
                        c.drawLine(X(2.5f), Y(t), X(5f), Y(t), st); c.drawLine(X(19f), Y(t), X(21.5f), Y(t), st)
                    }
                }
                else -> {
                    rr(2.5f, 5.5f, 21.5f, 18.5f, 2.5f, st)
                    c.drawLine(X(6f), Y(10f), X(18f), Y(10f), st); c.drawLine(X(6f), Y(13.8f), X(12f), Y(13.8f), st)
                    c.drawCircle(X(16f), Y(14f), 0.95f * k, fl); c.drawCircle(X(18.6f), Y(14f), 0.95f * k, fl)
                }
            }
        }

        // ---------- hẹn giờ ----------

        private fun tickIntent(ctx: Context): PendingIntent =
            PendingIntent.getBroadcast(ctx, 7910, Intent(ctx, SystemWidget::class.java).setAction(ACT_TICK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        /** Làm mới RAM/ROM ~15 phút, kiểu linh hoạt (ELAPSED_REALTIME: máy ngủ thì chờ, không đánh thức). */
        fun schedule(ctx: Context) {
            try {
                (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).setInexactRepeating(
                    AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + AlarmManager.INTERVAL_FIFTEEN_MINUTES,
                    AlarmManager.INTERVAL_FIFTEEN_MINUTES, tickIntent(ctx))
            } catch (e: Exception) { }
        }
    }
}
