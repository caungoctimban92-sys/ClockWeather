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
    const val K_HOL = "nt_hol"; const val K_LUNAR = "nt_lunar"; const val K_BEFORE = "nt_before"
    private val THANG = arrayOf("", "Giêng", "Hai", "Ba", "Tư", "Năm", "Sáu", "Bảy", "Tám", "Chín", "Mười", "Mười một", "Chạp")

    /** Những dịp cần báo trong một ngày: ngày lễ / Tết và mùng 1 / rằm (theo cài đặt). */
    private fun occasions(ctx: Context, d: Int, m: Int, y: Int, l: LunarCalendar.Lunar): List<String> {
        val out = ArrayList<String>()
        if (Prefs.b(ctx, K_HOL, true)) out.addAll(Holidays.list(d, m, y, l))
        if (Prefs.b(ctx, K_LUNAR, true) && out.none { it.startsWith("Tết Nguyên") || it.startsWith("Rằm") || it.contains("Trung Thu") || it.contains("Vu Lan") || it.contains("Phật Đản") }) {
            val nh = if (l.leap) " nhuận" else ""
            if (l.day == 1) out.add("Mùng 1 tháng ${THANG[l.month]}$nh")
            if (l.day == 15) out.add("Rằm tháng ${THANG[l.month]}$nh")
        }
        return out
    }

    /**
     * Đặt báo thức (không chính xác tuyệt đối, không chạy ngầm) cho lần nhắc gần nhất:
     * sự kiện của bạn 8:00, ngày lễ / mùng 1 / rằm 7:00 sáng hôm đó và (tùy chọn) 20:00 tối hôm trước.
     */
    fun scheduleNext(ctx: Context) {
        val events = MyEvents.all(ctx).filter { it.remind >= 0 }
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pending(ctx, "", 0))
        val occ = Prefs.b(ctx, K_HOL, true) || Prefs.b(ctx, K_LUNAR, true)
        if (events.isEmpty() && !occ) return
        val before = Prefs.b(ctx, K_BEFORE, true)
        val now = System.currentTimeMillis()
        var bestTime = Long.MAX_VALUE; val bestTexts = ArrayList<String>(); var bestDays = 0
        fun offer(t: Long, text: String, days: Int) {
            if (t <= now + 30_000L) return
            if (t < bestTime) { bestTime = t; bestTexts.clear(); bestTexts.add(text); bestDays = days }
            else if (t == bestTime && text !in bestTexts) bestTexts.add(text)
        }
        val day = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        for (i in 0..400) {
            val d = day.get(Calendar.DAY_OF_MONTH); val m = day.get(Calendar.MONTH) + 1; val y = day.get(Calendar.YEAR)
            val l = LunarCalendar.convert(d, m, y)
            for (e in events) {
                if (!MyEvents.matches(e, d, m, y, l)) continue
                offer((day.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -e.remind); set(Calendar.HOUR_OF_DAY, 8) }.timeInMillis, e.title, e.remind)
            }
            if (occ) for (o in occasions(ctx, d, m, y, l)) {
                offer((day.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 7) }.timeInMillis, o, 0)
                if (before) offer((day.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -1); set(Calendar.HOUR_OF_DAY, 20) }.timeInMillis, o, 1)
            }
            if (bestTime != Long.MAX_VALUE && day.timeInMillis > bestTime + 86_400_000L * 2) break
            day.add(Calendar.DAY_OF_MONTH, 1)
        }
        if (bestTime == Long.MAX_VALUE) return
        try { am.set(AlarmManager.RTC_WAKEUP, bestTime, pending(ctx, bestTexts.joinToString(" • "), bestDays)) } catch (e: Exception) { }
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
        val text = if (days <= 0) "Hôm nay là $title" else if (days == 1) "Ngày mai là $title" else "Còn $days ngày nữa: $title"
        val lunar = title.startsWith("Mùng 1") || title.startsWith("Rằm")
        val sub = when {
            lunar -> "Nhớ chuẩn bị hương hoa, chúc bạn và gia đình bình an."
            Holidays.isOff(title.split(" • ").first()) -> "Chúc bạn có một kỳ nghỉ vui vẻ."
            else -> "Chúc bạn một ngày thật nhiều niềm vui."
        }
        val n = NotificationCompat.Builder(ctx, CH).setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(text).setContentText(sub).setStyle(NotificationCompat.BigTextStyle().bigText(sub)).setAutoCancel(true).setContentIntent(open).build()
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
