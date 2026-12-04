package com.example.clockweather

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** days: bit0 = Thứ 2 ... bit6 = Chủ nhật; 0 = chỉ một lần. */
data class AlarmItem(
    val id: Int, var h: Int, var m: Int, var days: Int, var label: String,
    var on: Boolean, var vibrate: Boolean = true, var snooze: Boolean = true,
    var snoozeMin: Int = 5, var snoozeCount: Int = 5
)

object AlarmStore {
    const val ACT_ALARM = "com.example.clockweather.ALARM"
    const val ACT_SNOOZE = "com.example.clockweather.SNOOZE_FIRE"
    const val ACT_TIMER = "com.example.clockweather.TIMER_FIRE"
    const val SNOOZE_MIN = 5

    fun list(c: Context): MutableList<AlarmItem> {
        val out = mutableListOf<AlarmItem>()
        try {
            val a = JSONArray(Prefs.s(c, "alarms", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out.add(AlarmItem(o.getInt("id"), o.getInt("h"), o.getInt("m"), o.optInt("d", 0), o.optString("l", ""),
                    o.optBoolean("on", true), o.optBoolean("v", true), o.optBoolean("s", true), o.optInt("sm", 5), o.optInt("sc", 5)))
            }
        } catch (e: Exception) { }
        return out.sortedWith(compareBy({ it.h }, { it.m })).toMutableList()
    }

    fun save(c: Context, l: List<AlarmItem>) {
        val a = JSONArray()
        for (x in l) a.put(JSONObject().put("id", x.id).put("h", x.h).put("m", x.m).put("d", x.days)
            .put("l", x.label).put("on", x.on).put("v", x.vibrate).put("s", x.snooze).put("sm", x.snoozeMin).put("sc", x.snoozeCount))
        Prefs.sp(c).edit().putString("alarms", a.toString()).apply()
    }

    fun nextId(l: List<AlarmItem>): Int = (l.maxOfOrNull { it.id } ?: 0) + 1

    fun find(c: Context, id: Int): AlarmItem? = list(c).firstOrNull { it.id == id }

    /** Thời điểm kêu kế tiếp của báo thức (ms), hoặc -1 nếu không có. */
    fun nextTrigger(a: AlarmItem, now: Long = System.currentTimeMillis()): Long {
        for (off in 0..7) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = now; add(Calendar.DAY_OF_YEAR, off)
                set(Calendar.HOUR_OF_DAY, a.h); set(Calendar.MINUTE, a.m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            if (cal.timeInMillis <= now) continue
            val idx = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7   // Thứ 2 = 0 ... CN = 6
            if (a.days == 0 || (a.days shr idx) and 1 == 1) return cal.timeInMillis
        }
        return -1L
    }

    private fun pi(c: Context, code: Int, action: String, id: Int = 0): PendingIntent {
        val i = Intent(c, AlarmReceiver::class.java).setAction(action).putExtra("id", id)
        return PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun showPi(c: Context): PendingIntent =
        PendingIntent.getActivity(c, 4999, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun setClock(c: Context, at: Long, p: PendingIntent) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try { am.setAlarmClock(AlarmManager.AlarmClockInfo(at, showPi(c)), p) } catch (e: Exception) { }
    }

    fun schedule(c: Context, a: AlarmItem) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val p = pi(c, 5000 + a.id, ACT_ALARM, a.id)
        if (!a.on) { am.cancel(p); return }
        val t = nextTrigger(a)
        if (t > 0) setClock(c, t, p)
    }

    fun cancel(c: Context, a: AlarmItem) {
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi(c, 5000 + a.id, ACT_ALARM, a.id))
    }

    fun scheduleAll(c: Context) {
        for (a in list(c)) schedule(c, a)
        val se = Prefs.sp(c).getLong("snooze_end", 0L)
        if (se > System.currentTimeMillis()) setClock(c, se, pi(c, 6000, ACT_SNOOZE))
        val te = Prefs.sp(c).getLong("timer_end", 0L)
        if (te > System.currentTimeMillis()) setClock(c, te, pi(c, 7000, ACT_TIMER))
    }

    fun snoozeMin(c: Context): Int = Prefs.i(c, "snooze_min", SNOOZE_MIN)
    fun snoozeLeft(c: Context): Int = Prefs.i(c, "snooze_left", 1)

    fun snooze(c: Context, label: String) {
        val at = System.currentTimeMillis() + snoozeMin(c) * 60_000L
        Prefs.sp(c).edit().putLong("snooze_end", at).putString("snooze_label", label)
            .putInt("snooze_left", (snoozeLeft(c) - 1).coerceAtLeast(0)).apply()
        setClock(c, at, pi(c, 6000, ACT_SNOOZE))
    }

    fun startTimer(c: Context, seconds: Int) {
        val at = System.currentTimeMillis() + seconds * 1000L
        Prefs.sp(c).edit().putLong("timer_end", at).apply()
        setClock(c, at, pi(c, 7000, ACT_TIMER))
    }

    fun cancelTimer(c: Context) {
        Prefs.sp(c).edit().putLong("timer_end", 0L).apply()
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi(c, 7000, ACT_TIMER))
    }

    /** "Thứ 2 – Thứ 6", "Hằng ngày", "T2, T4"... */
    fun daysText(d: Int): String {
        if (d == 0) return "Chỉ một lần"
        if (d == 127) return "Hằng ngày"
        if (d == 31) return "Thứ 2 – Thứ 6"
        if (d == 96) return "Thứ 7, CN"
        val n = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")
        return n.filterIndexed { i, _ -> (d shr i) and 1 == 1 }.joinToString(", ")
    }
}
