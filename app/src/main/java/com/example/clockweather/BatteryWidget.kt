package com.example.clockweather

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat

/**
 * Widget "Pin thiết bị": vòng pin kiểu iOS cho điện thoại + thiết bị Bluetooth đang kết nối
 * (tai nghe, đồng hồ, loa…). Tối đa 4 vòng, tự xếp 1 hàng hoặc 2 hàng cho vừa kích thước widget.
 */
class BatteryWidget : AppWidgetProvider() {

    /** Một thiết bị: loại (icon), mức pin 0..100 hoặc -1 nếu máy không báo, đang sạc. */
    data class Dev(val kind: Int, val level: Int, val charging: Boolean)

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val list = devices(ctx)
        for (id in ids) push(ctx, mgr, id, list)
        schedule(ctx)
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, o: Bundle) {
        push(ctx, mgr, id, devices(ctx))
    }

    override fun onEnabled(ctx: Context) { schedule(ctx) }

    override fun onDisabled(ctx: Context) {
        (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(tickIntent(ctx))
    }

    override fun onReceive(ctx: Context, i: Intent) {
        super.onReceive(ctx, i)
        when (i.action) {
            AppWidgetManager.ACTION_APPWIDGET_UPDATE, AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED -> {}
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                updateAll(ctx)
                // tai nghe thường báo pin sau vài giây kể từ lúc kết nối → cập nhật lại thêm 2 lần
                later(ctx, 6_000L, 1); later(ctx, 25_000L, 2)
            }
            else -> updateAll(ctx)
        }
    }

    companion object {
        const val K_PHONE = 0; const val K_WATCH = 1; const val K_BUDS = 2; const val K_SPEAKER = 3
        const val K_HEADPHONES = 4; const val K_OTHER = 5
        private const val ACT_TICK = "com.example.clockweather.BATTERY_TICK"
        const val BT_BATTERY_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        private val SLOTS = intArrayOf(R.id.btS0, R.id.btS1, R.id.btS2, R.id.btS3, R.id.btS4, R.id.btS5)
        private var lastSig = ""

        fun ids(ctx: Context): IntArray = try {
            AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, BatteryWidget::class.java))
        } catch (e: Exception) { IntArray(0) }

        fun updateAll(ctx: Context) {
            val ids = ids(ctx)
            if (ids.isEmpty()) return
            val mgr = AppWidgetManager.getInstance(ctx)
            val list = devices(ctx)
            for (id in ids) push(ctx, mgr, id, list)
        }

        /** Gọi khi pin máy thay đổi (rất thường xuyên): chỉ vẽ lại khi % hoặc trạng thái sạc đổi. */
        fun onBatteryTick(ctx: Context) {
            if (ids(ctx).isEmpty()) return
            val p = phone(ctx)
            val sig = "${p.level}/${p.charging}"
            if (sig == lastSig) return
            lastSig = sig
            updateAll(ctx)
        }

        private fun push(ctx: Context, mgr: AppWidgetManager, id: Int, list: List<Dev>) {
            val o = try { mgr.getAppWidgetOptions(id) } catch (e: Exception) { null }
            val w = o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
            val h = o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0
            try { mgr.updateAppWidget(id, views(ctx, list, rowsFor(list.size, w, h))) } catch (e: Exception) { }
        }

        /** 1 hay 2 hàng: chọn cách nào cho vòng pin to hơn. Không biết kích thước thì 1 hàng. */
        fun rowsFor(n: Int, wDp: Int, hDp: Int): Int {
            if (n <= 1 || wDp <= 0 || hDp <= 0) return 1
            fun scale(r: Int): Float {
                val cols = (n + r - 1) / r
                return minOf(wDp.toFloat() / cols / 0.8f, hDp.toFloat() / r)
            }
            return if (scale(2) > scale(1) * 1.08f) 2 else 1
        }

        /** Xem trước trong app: điện thoại thật + 3 thiết bị mẫu, xếp 1 hàng. */
        fun preview(ctx: Context): RemoteViews {
            val p = phone(ctx)
            val demo = listOf(p, Dev(K_WATCH, 45, false), Dev(K_BUDS, 100, false), Dev(K_SPEAKER, 16, true))
            return views(ctx, demo, 1)
        }

        fun views(ctx: Context, list: List<Dev>, rows: Int): RemoteViews {
            val rv = RemoteViews(ctx.packageName, R.layout.widget_battery)
            val n = list.size.coerceIn(1, 4)
            val top = if (rows == 2) (n + 1) / 2 else n
            for (s in SLOTS) rv.setViewVisibility(s, View.GONE)
            rv.setViewVisibility(R.id.btRow1, if (rows == 2 && n > 1) View.VISIBLE else View.GONE)
            list.take(4).forEachIndexed { k, d ->
                val slot = if (k < top) SLOTS[k] else SLOTS[4 + (k - top)]
                rv.setViewVisibility(slot, View.VISIBLE)
                rv.setImageViewBitmap(slot, ring(ctx, d))
            }
            val open = PendingIntent.getActivity(ctx, 7800, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            rv.setOnClickPendingIntent(R.id.btRoot, open)
            return rv
        }

        // ---------- dữ liệu ----------

        fun phone(ctx: Context): Dev {
            val app = ctx.applicationContext
            var level = -1; var charging = false
            try {
                val i = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                if (i != null) {
                    val l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                    if (l >= 0 && sc > 0) level = l * 100 / sc
                    val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL ||
                        i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                }
            } catch (e: Exception) { }
            if (level < 0) try {
                level = (app.getSystemService(Context.BATTERY_SERVICE) as BatteryManager).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            } catch (e: Exception) { }
            return Dev(K_PHONE, level.coerceIn(-1, 100), charging)
        }

        fun btAllowed(ctx: Context) = Build.VERSION.SDK_INT < 31 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

        /** Điện thoại + các thiết bị Bluetooth đang kết nối (tối đa 3). */
        fun devices(ctx: Context): List<Dev> {
            val out = mutableListOf(phone(ctx))
            if (!btAllowed(ctx)) return out
            try {
                val ad: BluetoothAdapter = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter ?: return out
                if (!ad.isEnabled) return out
                val found = mutableListOf<Dev>()
                for (d in ad.bondedDevices ?: emptySet()) {
                    if (!connected(d)) continue
                    found += Dev(kindOf(d), batteryOf(d), false)
                }
                // thiết bị báo được pin lên trước
                out += found.sortedByDescending { if (it.level >= 0) 1 else 0 }.take(3)
            } catch (e: SecurityException) { } catch (e: Exception) { }
            return out
        }

        private fun connected(d: BluetoothDevice): Boolean = try {
            d.javaClass.getMethod("isConnected").invoke(d) as Boolean
        } catch (e: Throwable) { false }

        private fun batteryOf(d: BluetoothDevice): Int = try {
            (d.javaClass.getMethod("getBatteryLevel").invoke(d) as Int).let { if (it in 0..100) it else -1 }
        } catch (e: Throwable) { -1 }

        private fun kindOf(d: BluetoothDevice): Int {
            val name = (try { d.name } catch (e: SecurityException) { null } ?: "").lowercase()
            when {
                Regex("watch|band|fit|gt ?\\d|amazfit|mi band").containsMatchIn(name) -> return K_WATCH
                Regex("bud|pod|tws|earbud|free|air|liberty").containsMatchIn(name) -> return K_BUDS
                Regex("speaker|loa|boom|flip|charge|soundcore|jbl|sound").containsMatchIn(name) -> return K_SPEAKER
                Regex("headphone|wh-|qc|max").containsMatchIn(name) -> return K_HEADPHONES
            }
            val c = try { d.bluetoothClass } catch (e: Exception) { null } ?: return K_OTHER
            return when (c.majorDeviceClass) {
                BluetoothClass.Device.Major.WEARABLE -> K_WATCH
                BluetoothClass.Device.Major.PHONE -> K_PHONE
                BluetoothClass.Device.Major.AUDIO_VIDEO -> when (c.deviceClass) {
                    BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER, BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO,
                    BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO -> K_SPEAKER
                    BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES -> K_HEADPHONES
                    else -> K_BUDS
                }
                else -> K_OTHER
            }
        }

        // ---------- vẽ một vòng pin ----------

        private const val BW = 240; private const val BH = 300

        fun color(level: Int) = when {
            level < 0 -> 0x80FFFFFF.toInt()
            level < 20 -> 0xFFFF3B30.toInt()
            level < 50 -> 0xFFFFCC00.toInt()
            else -> 0xFF34C759.toInt()
        }

        private fun icon(kind: Int) = when (kind) {
            K_PHONE -> R.drawable.bt_ic_phone
            K_WATCH -> R.drawable.bt_ic_watch
            K_BUDS -> R.drawable.bt_ic_buds
            K_SPEAKER -> R.drawable.bt_ic_speaker
            K_HEADPHONES -> R.drawable.bt_ic_headphones
            else -> R.drawable.bt_ic_bluetooth
        }

        fun ring(ctx: Context, d: Dev): Bitmap {
            val b = Bitmap.createBitmap(BW, BH, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val cx = BW / 2f; val cy = 112f; val r = 92f; val sw = 22f
            val oval = RectF(cx - r, cy - r, cx + r, cy + r)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = sw }
            // rãnh vòng: trắng mờ
            p.color = 0x40FFFFFF; c.drawOval(oval, p)
            // phần pin: bắt đầu từ 12 giờ, chạy theo chiều kim đồng hồ
            if (d.level > 0) {
                p.color = color(d.level); p.strokeCap = Paint.Cap.ROUND
                if (d.level >= 100) { p.strokeCap = Paint.Cap.BUTT; c.drawOval(oval, p) }
                else c.drawArc(oval, -90f, 360f * d.level / 100f, false, p)
            }
            // biểu tượng thiết bị ở giữa
            ContextCompat.getDrawable(ctx, icon(d.kind))?.mutate()?.let {
                val s = (r * 0.92f).toInt()
                it.setBounds((cx - s / 2).toInt(), (cy - s / 2).toInt(), (cx + s / 2).toInt(), (cy + s / 2).toInt())
                it.draw(c)
            }
            // số %: chữ đậm trắng, có tia sét xanh khi đang sạc
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; textSize = 50f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setShadowLayer(4f, 0f, 1.5f, 0x55000000)
            }
            val txt = if (d.level >= 0) "${d.level}%" else "--"
            val tw = tp.measureText(txt)
            val boltW = if (d.charging) 22f else 0f
            val gap = if (d.charging) 4f else 0f
            var x = cx - (tw + boltW + gap) / 2f
            val base = 280f
            if (d.charging) {
                val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF34C759.toInt(); style = Paint.Style.FILL }
                val top = base - 38f; val hh = 40f
                val path = Path().apply {
                    moveTo(x + 14f, top); lineTo(x + 2f, top + hh * 0.56f); lineTo(x + 10f, top + hh * 0.56f)
                    lineTo(x + 7f, top + hh); lineTo(x + 20f, top + hh * 0.40f); lineTo(x + 12f, top + hh * 0.40f); close()
                }
                c.drawPath(path, bp)
                x += boltW + gap
            }
            c.drawText(txt, x, base, tp)
            return b
        }

        // ---------- hẹn giờ cập nhật ----------

        private fun tickIntent(ctx: Context, code: Int = 0): PendingIntent =
            PendingIntent.getBroadcast(ctx, 7810 + code, Intent(ctx, BatteryWidget::class.java).setAction(ACT_TICK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        /** Làm mới định kỳ ~15 phút (pin tai nghe/đồng hồ không có sự kiện riêng trên mọi máy). */
        fun schedule(ctx: Context) {
            try {
                (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).setInexactRepeating(
                    AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + AlarmManager.INTERVAL_FIFTEEN_MINUTES,
                    AlarmManager.INTERVAL_FIFTEEN_MINUTES, tickIntent(ctx))
            } catch (e: Exception) { }
        }

        private fun later(ctx: Context, ms: Long, code: Int) {
            try {
                (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
                    .set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + ms, tickIntent(ctx, code))
            } catch (e: Exception) { }
        }
    }
}
