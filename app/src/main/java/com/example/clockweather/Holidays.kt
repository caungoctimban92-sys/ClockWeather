package com.example.clockweather

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.util.Calendar
import java.util.TimeZone

/** Ngày lễ Việt Nam (dương lịch + âm lịch). */
object Holidays {
    private val solar = mapOf(
        101 to "Tết Dương lịch", 214 to "Lễ tình nhân", 308 to "Quốc tế Phụ nữ",
        430 to "Giải phóng miền Nam", 501 to "Quốc tế Lao động", 519 to "Sinh nhật Bác Hồ",
        601 to "Quốc tế Thiếu nhi", 727 to "Ngày Thương binh Liệt sĩ", 902 to "Quốc khánh",
        1020 to "Ngày Phụ nữ Việt Nam", 1120 to "Ngày Nhà giáo Việt Nam",
        1222 to "Ngày thành lập QĐND Việt Nam", 1224 to "Đêm Giáng sinh", 1225 to "Giáng sinh"
    )
    private val lunar = mapOf(
        101 to "Tết Nguyên Đán", 102 to "Mùng 2 Tết", 103 to "Mùng 3 Tết", 115 to "Rằm tháng Giêng",
        303 to "Tết Hàn Thực", 310 to "Giỗ Tổ Hùng Vương", 415 to "Lễ Phật Đản", 505 to "Tết Đoan Ngọ",
        715 to "Lễ Vu Lan", 815 to "Tết Trung Thu", 1223 to "Ông Táo chầu trời"
    )
    private val off = setOf("Tết Dương lịch", "Tết Nguyên Đán", "Mùng 2 Tết", "Mùng 3 Tết", "Giỗ Tổ Hùng Vương",
        "Giải phóng miền Nam", "Quốc tế Lao động", "Quốc khánh")

    fun isOff(name: String) = name in off

    fun list(d: Int, m: Int, y: Int, l: LunarCalendar.Lunar): List<String> {
        val out = ArrayList<String>()
        if (!l.leap) {
            lunar[l.month * 100 + l.day]?.let { out.add(it) }
            if (l.month == 12 && l.day >= 29) {
                val c = Calendar.getInstance().apply { clear(); set(y, m - 1, d, 12, 0); add(Calendar.DAY_OF_MONTH, 1) }
                val n = LunarCalendar.convert(c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR))
                if (n.day == 1) out.add("Giao thừa")
            }
        }
        solar[m * 100 + d]?.let { out.add(it) }
        return out
    }

    /** Chuỗi ngày lễ / sự kiện của hôm nay (dùng cho widget và tab Đồng hồ). */
    fun todayLabel(ctx: Context): String? {
        val t = Calendar.getInstance()
        val d = t.get(Calendar.DAY_OF_MONTH); val m = t.get(Calendar.MONTH) + 1; val y = t.get(Calendar.YEAR)
        val parts = ArrayList<String>()
        if (Prefs.b(ctx, "hol_on", true)) parts.addAll(list(d, m, y, LunarCalendar.convert(d, m, y)))
        if (Prefs.b(ctx, "ev_on", false)) Events.byDay(ctx, y, m - 1)[d]?.let { parts.addAll(it.take(2)) }
        return if (parts.isEmpty()) null else parts.joinToString(" • ")
    }
}

/** Sự kiện trong lịch của điện thoại (cần quyền READ_CALENDAR). */
object Events {
    fun hasPerm(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** month: 0..11. Trả về map ngày -> danh sách sự kiện. */
    fun byDay(ctx: Context, y: Int, month: Int): Map<Int, List<String>> {
        if (!hasPerm(ctx)) return emptyMap()
        val map = HashMap<Int, MutableList<String>>()
        try {
            val start = Calendar.getInstance().apply { clear(); set(y, month, 1, 0, 0, 0) }
            val end = (start.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
            val b = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(b, start.timeInMillis - 86400000L)
            ContentUris.appendId(b, end.timeInMillis + 86400000L)
            val proj = arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY)
            ctx.contentResolver.query(b.build(), proj, null, null, CalendarContract.Instances.BEGIN + " ASC")?.use { c ->
                while (c.moveToNext()) {
                    val title = c.getString(0) ?: "(Không tiêu đề)"
                    val bg = c.getLong(1); val en = c.getLong(2); val all = c.getInt(3) == 1
                    val tz = if (all) TimeZone.getTimeZone("UTC") else TimeZone.getDefault()
                    val cb = Calendar.getInstance(tz).apply { timeInMillis = bg }
                    val ce = Calendar.getInstance(tz).apply { timeInMillis = if (en > bg) en - 1 else bg }
                    val cur = Calendar.getInstance().apply { clear(); set(cb.get(Calendar.YEAR), cb.get(Calendar.MONTH), cb.get(Calendar.DAY_OF_MONTH), 12, 0) }
                    val last = ce.get(Calendar.YEAR) * 10000 + ce.get(Calendar.MONTH) * 100 + ce.get(Calendar.DAY_OF_MONTH)
                    var guard = 0
                    while (guard++ < 40) {
                        val k = cur.get(Calendar.YEAR) * 10000 + cur.get(Calendar.MONTH) * 100 + cur.get(Calendar.DAY_OF_MONTH)
                        if (k > last) break
                        if (cur.get(Calendar.YEAR) == y && cur.get(Calendar.MONTH) == month) {
                            val label = if (all) title else String.format("%02d:%02d %s", cb.get(Calendar.HOUR_OF_DAY), cb.get(Calendar.MINUTE), title)
                            map.getOrPut(cur.get(Calendar.DAY_OF_MONTH)) { mutableListOf() }.add(label)
                        }
                        cur.add(Calendar.DAY_OF_MONTH, 1)
                    }
                }
            }
        } catch (e: Exception) { }
        return map
    }
}
