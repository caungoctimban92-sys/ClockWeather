package com.example.clockweather

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** Sự kiện tự thêm trong app (dương lịch hoặc âm lịch lặp hằng năm). remind = số ngày nhắc trước, -1 = không nhắc. */
data class MyEvent(val id: Long, val title: String, val lunar: Boolean, val d: Int, val m: Int, val y: Int,
                   val repeat: Boolean, val remind: Int)

object MyEvents {
    private const val KEY = "my_events"

    fun all(ctx: Context): List<MyEvent> = try {
        val a = JSONArray(Prefs.s(ctx, KEY, "[]"))
        (0 until a.length()).map {
            val o = a.getJSONObject(it)
            MyEvent(o.getLong("id"), o.getString("t"), o.optBoolean("l"), o.getInt("d"), o.getInt("m"),
                o.optInt("y"), o.optBoolean("r"), o.optInt("n", -1))
        }
    } catch (e: Exception) { emptyList() }

    private fun save(ctx: Context, list: List<MyEvent>) {
        val a = JSONArray()
        list.forEach {
            a.put(JSONObject().put("id", it.id).put("t", it.title).put("l", it.lunar).put("d", it.d)
                .put("m", it.m).put("y", it.y).put("r", it.repeat).put("n", it.remind))
        }
        Prefs.sp(ctx).edit().putString(KEY, a.toString()).apply()
        // sự kiện dùng chung: cập nhật widget Đếm ngược và Lịch Tháng
        try { Countdown.updateAll(ctx) } catch (e: Throwable) { }
        try { MonthWidget.updateAll(ctx) } catch (e: Throwable) { }
    }

    fun add(ctx: Context, e: MyEvent) = save(ctx, all(ctx) + e)
    fun remove(ctx: Context, id: Long) = save(ctx, all(ctx).filter { it.id != id })

    /** Sự kiện rơi vào ngày dương (d/m/y) với ngày âm tương ứng l. */
    fun matches(e: MyEvent, d: Int, m: Int, y: Int, l: LunarCalendar.Lunar): Boolean =
        if (e.lunar) (!l.leap && l.day == e.d && l.month == e.m)
        else if (e.repeat) (e.d == d && e.m == m && y >= e.y)
        else (e.d == d && e.m == m && e.y == y)

    fun on(ctx: Context, d: Int, m: Int, y: Int, l: LunarCalendar.Lunar): List<MyEvent> =
        all(ctx).filter { matches(it, d, m, y, l) }

    /** Map ngày -> sự kiện trong một tháng (month: 0..11). */
    fun byDay(ctx: Context, y: Int, month: Int): Map<Int, List<MyEvent>> {
        val list = all(ctx)
        if (list.isEmpty()) return emptyMap()
        val map = HashMap<Int, MutableList<MyEvent>>()
        val max = Calendar.getInstance().apply { clear(); set(y, month, 1) }.getActualMaximum(Calendar.DAY_OF_MONTH)
        for (d in 1..max) {
            val l = LunarCalendar.convert(d, month + 1, y)
            for (e in list) if (matches(e, d, month + 1, y, l)) map.getOrPut(d) { mutableListOf() }.add(e)
        }
        return map
    }
}

/** Nhắc sự kiện: đặt báo thức (không chính xác tuyệt đối) vào 8:00 sáng của ngày cần nhắc. */
object Reminders {
    private const val CH = "events"

    fun scheduleNext(ctx: Context) {
        val events = MyEvents.all(ctx).filter { it.remind >= 0 }
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pending(ctx, "", 0)
        am.cancel(pi)
        if (events.isEmpty()) return

        val now = System.currentTimeMillis()
        var bestTime = Long.MAX_VALUE; var bestText = ""; var bestDays = 0
        val day = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }
        for (i in 0..400) {
            val d = day.get(Calendar.DAY_OF_MONTH); val m = day.get(Calendar.MONTH) + 1; val y = day.get(Calendar.YEAR)
            val l = LunarCalendar.convert(d, m, y)
            for (e in events) {
                if (!MyEvents.matches(e, d, m, y, l)) continue
                val t = (day.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_MONTH, -e.remind); set(Calendar.HOUR_OF_DAY, 8); set(Calendar.MINUTE, 0)
                }.timeInMillis
                if (t > now && t < bestTime) { bestTime = t; bestText = e.title; bestDays = e.remind }
            }
            day.add(Calendar.DAY_OF_MONTH, 1)
        }
        if (bestTime == Long.MAX_VALUE) return
        try { am.set(AlarmManager.RTC_WAKEUP, bestTime, pending(ctx, bestText, bestDays)) } catch (e: Exception) { }
    }

    private fun pending(ctx: Context, title: String, days: Int): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).setAction("com.example.clockweather.REMIND")
            .putExtra("title", title).putExtra("days", days)
        return PendingIntent.getBroadcast(ctx, 77, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun notify(ctx: Context, title: String, days: Int) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            nm.createNotificationChannel(NotificationChannel(CH, "Nhắc sự kiện", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(ctx, 78,
            Intent(ctx, MainActivity::class.java).putExtra("tab", 1).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val text = if (days <= 0) "Hôm nay: $title" else "Còn $days ngày nữa: $title"
        val n = NotificationCompat.Builder(ctx, CH).setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("Sự kiện").setContentText(text).setAutoCancel(true).setContentIntent(open).build()
        try { nm.notify((System.currentTimeMillis() % 100000).toInt(), n) } catch (e: SecurityException) { }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) { Reminders.scheduleNext(ctx); return }
        val t = intent.getStringExtra("title") ?: ""
        if (t.isNotEmpty()) Reminders.notify(ctx, t, intent.getIntExtra("days", 0))
        Reminders.scheduleNext(ctx)
    }
}
