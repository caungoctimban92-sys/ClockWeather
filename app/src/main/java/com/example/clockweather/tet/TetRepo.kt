package com.example.clockweather.tet

import android.content.Context
import com.example.clockweather.Holidays
import com.example.clockweather.LunarCalendar
import com.example.clockweather.Prefs
import com.example.clockweather.R
import com.example.clockweather.WeatherRepo
import java.util.Calendar

/** Đọc số liệu thật của app (lịch, âm lịch, thời tiết đã lưu, AQI, ngày lễ) thành TetUiState. */
object TetRepo {
    private val THU = arrayOf("CN", "T2", "T3", "T4", "T5", "T6", "T7")

    fun load(ctx: Context, now: Calendar = Calendar.getInstance()): TetUiState {
        val d = now.get(Calendar.DAY_OF_MONTH); val m = now.get(Calendar.MONTH) + 1; val y = now.get(Calendar.YEAR)
        val dow = now.get(Calendar.DAY_OF_WEEK) - 1
        val lu = LunarCalendar.convert(d, m, y)
        val unitF = try { Prefs.b(ctx, "unitF", false) } catch (e: Throwable) { false }

        val w = try { WeatherRepo.cached(ctx) } catch (e: Throwable) { null }
        val temp: String; val icon: Int; val desc: String; val hiLo: String
        if (w != null) {
            val (ds, ic) = WeatherRepo.desc(w.code, w.isDay, w.wind)
            temp = WeatherRepo.fmt(ctx, w.temp) + if (unitF) "F" else "C"; icon = com.example.clockweather.RongWidget.realIcon(ic, w.code, w.isDay); desc = ds
            hiLo = "Thấp ${WeatherRepo.fmt(ctx, w.min)} · Cao ${WeatherRepo.fmt(ctx, w.max)}"
        } else { temp = "--°"; icon = R.drawable.ic_w_partly; desc = "Chưa có dữ liệu"; hiLo = "Chạm để cập nhật" }
        val fcList = try { WeatherRepo.forecast(ctx) } catch (e: Throwable) { emptyList() }
        val pop = (try { WeatherRepo.hourly(ctx).firstOrNull()?.pop } catch (e: Throwable) { null })?.takeIf { it >= 0 }
            ?: fcList.firstOrNull()?.pop?.takeIf { it >= 0 }
        val aqi = (try { WeatherRepo.aqi(ctx) } catch (e: Throwable) { null })?.let { "AQI $it" }

        // tuần hiện tại, thứ Hai -> Chủ Nhật; ô hôm nay ghi đủ ngày/tháng âm
        val start = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -((get(Calendar.DAY_OF_WEEK) + 5) % 7)) }
        val week = (0 until 7).map { i ->
            val c = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, i) }
            val cd = c.get(Calendar.DAY_OF_MONTH); val cm = c.get(Calendar.MONTH) + 1; val cy = c.get(Calendar.YEAR)
            val l = LunarCalendar.convert(cd, cm, cy)
            val today = cd == d && cm == m && cy == y
            TetDay(THU[c.get(Calendar.DAY_OF_WEEK) - 1], "$cd", if (today || l.day == 1) "${l.day}/${l.month}" else "${l.day}", today)
        }

        // ngày lễ sắp tới (kể cả hôm nay), tối đa 4; Tết Nguyên Đán tính riêng
        val events = ArrayList<TetEvent>()
        var tetDays = -1; var tetYear = y
        val c = now.clone() as Calendar
        for (k in 0 until 400) {
            val cd = c.get(Calendar.DAY_OF_MONTH); val cm = c.get(Calendar.MONTH) + 1; val cy = c.get(Calendar.YEAR)
            val l = LunarCalendar.convert(cd, cm, cy)
            if (tetDays < 0 && l.day == 1 && l.month == 1 && !l.leap) { tetDays = k; tetYear = cy }
            if (events.size < 4) for (n in Holidays.list(cd, cm, cy, l)) if (events.size < 4 && !n.contains("Nguyên Đán"))
                events.add(TetEvent(n, "${THU[c.get(Calendar.DAY_OF_WEEK) - 1]} $cd/$cm"))
            if (events.size >= 4 && tetDays >= 0) break
            c.add(Calendar.DAY_OF_MONTH, 1)
        }
        // mới qua Tết (trong 45 ngày): vẫn hiện năm vừa đón
        val sinceTet = daysSinceTet(now)
        val year = if (sinceTet in 0..45) y else tetYear
        val tet = TetEvent("Tết Nguyên Đán $tetYear", when (tetDays) { 0 -> "Hôm nay"; in 1..400 -> "còn $tetDays ngày"; else -> "" })

        val fc = (0 until 4).map { i ->
            val dd = fcList.getOrNull(i)
            val lbl = if (i == 0) "Nay" else THU[(dow + i) % 7]
            if (dd != null) {
                val ic = com.example.clockweather.RongWidget.realIcon(WeatherRepo.desc(dd.code, true).second, dd.code, true)
                TetForecast(lbl, ic, "${WeatherRepo.fmt(ctx, dd.min)}–${WeatherRepo.fmt(ctx, dd.max)}", if (dd.pop >= 0) "${dd.pop}%" else "--%")
            } else TetForecast(lbl, R.drawable.ic_w_partly, "--", "--%")
        }
        return TetUiState("${THU[dow]}, $d tháng $m", "${lu.day}/${lu.month} ÂL", temp, icon, desc, hiLo,
            if (pop != null) "$pop%" else "--%", aqi, week, events, tet, year, fc,
            place = try { com.example.clockweather.ClockWidget.shortCity(WeatherRepo.cityName(ctx)) } catch (e: Throwable) { "" })
    }

    /** Số ngày kể từ mùng 1 Tết gần nhất đã qua (-1 nếu không thấy trong 60 ngày). */
    private fun daysSinceTet(now: Calendar): Int {
        val c = now.clone() as Calendar
        for (k in 0..60) {
            val l = LunarCalendar.convert(c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR))
            if (l.day == 1 && l.month == 1 && !l.leap) return k
            c.add(Calendar.DAY_OF_MONTH, -1)
        }
        return -1
    }
}
