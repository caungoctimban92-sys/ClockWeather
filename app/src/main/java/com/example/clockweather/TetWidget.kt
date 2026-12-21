package com.example.clockweather

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar

/**
 * Widget "Đồng Hồ Tết" phong cách kính 3D: nền gấm đỏ rượu viền vàng kim phủ kín ô, kéo giãn theo từng nấc như "Widget Pro".
 * Lớp: nền gấm (tetw_bg_gam) -> khung vàng (tetw_frame) -> trang trí 3D ở lề (tetDecoLayer) -> nội dung kính (tetContent).
 * Chữ dựng bằng view thật, cỡ cố định theo dp (không phóng ảnh, không méo). Mỗi tầng chỉ hiện khi ô đủ cao để chứa trọn:
 *   1 hàng (gọn) -> đầu (giờ + thời tiết) -> + lịch tuần -> + sự kiện (3 dòng) -> + sự kiện (4 dòng, rộng rãi) -> + dự báo 4 ngày.
 * Android 12 trở lên: gửi một lần đủ 6 bản cho màn hình chính, chính màn hình chính chọn bản theo ô thật đang hiện
 * (không dựa vào số kích thước máy báo về, vì có máy báo sai). Máy cũ hơn: chọn theo chiều cao máy báo.
 * Trang trí chỉ nằm ở phần lề quanh nội dung hoặc trong khoảng trống riêng, nên không đè chữ, và bị cắt gọn theo viền thẻ.
 */
class TetWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) push(ctx, mgr, id)
        kick(ctx)
    }

    override fun onEnabled(ctx: Context) { kick(ctx) }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, o: Bundle) {
        try { mgr.updateAppWidget(id, viewsFor(ctx, o, data(ctx))) } catch (e: Throwable) { }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_BOOT_COMPLETED -> updateAll(ctx)
        }
    }

    /** Nhờ ClockWidget hẹn giờ làm mới thời tiết 30 phút một lần (nó tự cập nhật lại mọi widget, kể cả widget này). */
    private fun kick(ctx: Context) {
        try { ctx.sendBroadcast(Intent(ctx, ClockWidget::class.java).setAction(ClockWidget.ACTION_REFRESH)) } catch (e: Throwable) { }
    }

    /** Số liệu đã chuẩn bị sẵn để hiện. */
    class Data(
        val time: String, val date: String, val dateShort: String, val lunar: String, val ward: String, val prov: String,
        val temp: String, val icon: Int, val desc: String, val hilo: String, val range: String, val rain: String, val aqi: String?,
        val days: List<Array<String>>, val today: Int, val hol: List<Pair<String, String>>,
        val fc: List<Fc>
    )
    class Fc(val label: String, val icon: Int, val t: String, val pr: String)

    companion object {
        // ---------------- các nấc ----------------
        const val T1 = 0; const val T2 = 1; const val T3 = 2; const val T4 = 3; const val T5 = 4; const val T6 = 5
        /** Tên nấc theo máy 1 màn hình phổ biến (ô rộng ~330 dp). */
        val NAMES = arrayOf("1 hàng", "4x2", "4x3", "4x4", "4x5", "4x6")
        /**
         * Chiều cao ô tối thiểu (dp) để bật từng nấc. Mỗi số lớn hơn chiều cao nội dung của nấc đó, có chừa phần dư
         * cho phông chữ to hơn chuẩn, nên không bao giờ cắt nửa dòng chữ (bài thử trên máy ảo kiểm tra điều này).
         * Nấc 4x5, 4x6 để dư chỗ: khoảng dư thành khoảng thở có hoa mai, lì xì.
         */
        val TIER_H = floatArrayOf(0f, 140f, 220f, 305f, 375f, 460f)

        fun tierFor(hDp: Float): Int { var t = T1; for (i in TIER_H.indices) if (hDp >= TIER_H[i]) t = i; return t }

        fun ids(ctx: Context): IntArray = try {
            AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, TetWidget::class.java))
        } catch (e: Throwable) { IntArray(0) }

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = ids(ctx)
            if (ids.isEmpty()) return
            val d = data(ctx)
            for (id in ids) push(ctx, mgr, id, d)
        }

        private fun push(ctx: Context, mgr: AppWidgetManager, id: Int, d: Data? = null) {
            try { mgr.updateAppWidget(id, viewsFor(ctx, mgr.getAppWidgetOptions(id), d ?: data(ctx))) } catch (e: Throwable) { }
        }

        /** Chiều cao ô máy báo (dp): dọc lấy MAX_HEIGHT, ngang lấy MIN_HEIGHT. Chỉ dùng cho máy Android 11 trở xuống. */
        fun reportedHeight(ctx: Context, o: Bundle?): Float {
            if (o == null) return 0f
            val port = ctx.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
            return o.getInt(if (port) AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0).toFloat()
        }

        /** Đủ 6 nấc, khoá theo chiều cao tối thiểu; bề rộng khoá 1 dp nên nấc nào cũng vừa ngang, chỉ chiều cao quyết định. */
        fun viewMap(ctx: Context, d: Data): Map<SizeF, RemoteViews> {
            val m = LinkedHashMap<SizeF, RemoteViews>()
            for (t in TIER_H.indices) m[SizeF(1f, maxOf(1f, TIER_H[t]))] = views(ctx, t, d)
            return m
        }

        fun viewsFor(ctx: Context, o: Bundle?, d: Data): RemoteViews {
            val h = reportedHeight(ctx, o)
            // ghi lại số máy báo để hiện trong app (giúp dò lỗi trên từng máy)
            try { if (h > 0f) Prefs.sp(ctx).edit().putString("tet_sizes", "cao ${h.toInt()} dp").apply() } catch (e: Throwable) { }
            if (android.os.Build.VERSION.SDK_INT >= 31) return RemoteViews(viewMap(ctx, d))
            return views(ctx, if (h > 0f) tierFor(h) else T4, d)
        }

        private val WEEK = arrayOf(
            intArrayOf(R.id.tetW0, R.id.tetW0a, R.id.tetW0b, R.id.tetW0c), intArrayOf(R.id.tetW1, R.id.tetW1a, R.id.tetW1b, R.id.tetW1c),
            intArrayOf(R.id.tetW2, R.id.tetW2a, R.id.tetW2b, R.id.tetW2c), intArrayOf(R.id.tetW3, R.id.tetW3a, R.id.tetW3b, R.id.tetW3c),
            intArrayOf(R.id.tetW4, R.id.tetW4a, R.id.tetW4b, R.id.tetW4c), intArrayOf(R.id.tetW5, R.id.tetW5a, R.id.tetW5b, R.id.tetW5c),
            intArrayOf(R.id.tetW6, R.id.tetW6a, R.id.tetW6b, R.id.tetW6c))
        private val EVENTS = arrayOf(
            intArrayOf(R.id.tetE0, R.id.tetE0a, R.id.tetE0b), intArrayOf(R.id.tetE1, R.id.tetE1a, R.id.tetE1b),
            intArrayOf(R.id.tetE2, R.id.tetE2a, R.id.tetE2b), intArrayOf(R.id.tetE3, R.id.tetE3a, R.id.tetE3b))
        private val FCS = arrayOf(
            intArrayOf(R.id.tetF0a, R.id.tetF0i, R.id.tetF0b, R.id.tetF0c), intArrayOf(R.id.tetF1a, R.id.tetF1i, R.id.tetF1b, R.id.tetF1c),
            intArrayOf(R.id.tetF2a, R.id.tetF2i, R.id.tetF2b, R.id.tetF2c), intArrayOf(R.id.tetF3a, R.id.tetF3i, R.id.tetF3b, R.id.tetF3c))

        private const val C_WINE = 0xFF5E0E0B.toInt(); private const val C_CREAM = 0xFFFCEEDA.toInt()
        private const val C_CREAM_SOFT = 0xB3FCEEDA.toInt()

        /** Dựng một nấc. */
        fun views(ctx: Context, tier: Int, d: Data = data(ctx)): RemoteViews {
            val rv: RemoteViews
            if (tier == T1) {
                rv = RemoteViews(ctx.packageName, R.layout.widget_tet_1)
                rv.setTextViewText(R.id.tetDate, d.dateShort)
                rv.setTextViewText(R.id.tetLunar, d.lunar)
                rv.setImageViewResource(R.id.tetIcon, d.icon)
                rv.setTextViewText(R.id.tetTemp, d.temp)
                rv.setTextViewText(R.id.tetHiLo, d.range)
            } else {
                rv = RemoteViews(ctx.packageName, R.layout.widget_tet)
                // đầu
                rv.setTextViewText(R.id.tetDate, d.date)
                rv.setTextViewText(R.id.tetLunar, d.lunar)
                rv.setTextViewText(R.id.tetPlace, listOf(d.ward, d.prov).filter { it.isNotBlank() }.joinToString(", ").ifEmpty { "Vị trí" })
                rv.setImageViewResource(R.id.tetIcon, d.icon)
                rv.setTextViewText(R.id.tetTemp, d.temp)
                rv.setTextViewText(R.id.tetDesc, d.desc)
                rv.setTextViewText(R.id.tetHiLo, d.hilo)
                rv.setTextViewText(R.id.tetRain, d.rain)
                if (d.aqi != null) { rv.setTextViewText(R.id.tetAqi, d.aqi); rv.setViewVisibility(R.id.tetAqi, View.VISIBLE) }
                else rv.setViewVisibility(R.id.tetAqi, View.GONE)
                // lịch tuần
                rv.setViewVisibility(R.id.tetWeek, if (tier >= T3) View.VISIBLE else View.GONE)
                if (tier >= T3) for (i in 0 until 7) {
                    val w = WEEK[i]; val day = d.days.getOrNull(i) ?: arrayOf("", "", "")
                    val today = i == d.today
                    rv.setTextViewText(w[1], day[0]); rv.setTextViewText(w[2], day[1]); rv.setTextViewText(w[3], day[2])
                    rv.setInt(w[0], "setBackgroundResource", if (today) R.drawable.tetw_glass_today else R.drawable.tetw_glass_tile)
                    rv.setTextColor(w[1], if (today) C_WINE else C_CREAM_SOFT)
                    rv.setTextColor(w[2], if (today) C_WINE else C_CREAM)
                    rv.setTextColor(w[3], if (today) C_WINE else C_CREAM_SOFT)
                }
                // sự kiện: 3 dòng ở 4x4, 4 dòng từ 4x5
                val nEv = when { tier >= T5 -> 4; tier == T4 -> 3; else -> 0 }
                val shown = minOf(nEv, d.hol.size)
                rv.setViewVisibility(R.id.tetEvents, if (shown > 0) View.VISIBLE else View.GONE)
                for (i in 0 until 4) {
                    val e = EVENTS[i]; val h = d.hol.getOrNull(i)
                    if (i < shown && h != null) {
                        rv.setViewVisibility(e[0], View.VISIBLE); rv.setTextViewText(e[1], h.first); rv.setTextViewText(e[2], "• " + h.second)
                    } else rv.setViewVisibility(e[0], View.GONE)
                }
<<<<<<< HEAD
                // hoa trang trí ở khoảng thừa: chỉ bật khi nấc chắc chắn còn đủ chỗ (không hiện thành chấm nhỏ)
                //  4x2, 4x3: không; 4x4: hoa mai, dồn hết khoảng thừa lên trên sự kiện; 4x5, 4x6: hoa mai + lì xì
                rv.setViewVisibility(R.id.tetDeco2, if (tier >= T4) View.VISIBLE else View.GONE)
                rv.setViewVisibility(R.id.tetDeco3, if (tier >= T5) View.VISIBLE else View.GONE)
                rv.setViewVisibility(R.id.tetGapB, if (tier == T4) View.GONE else View.VISIBLE)
=======
                // đường phân tách và trang trí 3D, bật theo nấc (chỉ khi chắc chắn còn chỗ, không đè chữ)
                fun show(id: Int, on: Boolean) = rv.setViewVisibility(id, if (on) View.VISIBLE else View.GONE)
                show(R.id.tetDiv1, tier >= T3)          // đồng xu giữa đầu và lịch tuần
                show(R.id.tetDecoScroll, tier >= T3)    // câu đối dọc mép phải
                show(R.id.tetDiv2, tier >= T4)          // nút thắt trước sự kiện
                show(R.id.tetDecoQue, tier == T4 || tier == T5) // ống quẻ xăm dưới sự kiện
                show(R.id.tetDiv3, tier >= T6)          // nút thắt trước dự báo
                show(R.id.tetDecoBR, tier >= T6)        // hoa mai góc dưới phải (cạnh thẻ dự báo)
>>>>>>> widget-tet-kinh
                // dự báo 4 ngày
                rv.setViewVisibility(R.id.tetFc, if (tier >= T6) View.VISIBLE else View.GONE)
                if (tier >= T6) for (i in 0 until 4) {
                    val f = FCS[i]; val x = d.fc.getOrNull(i) ?: continue
                    rv.setTextViewText(f[0], x.label); rv.setImageViewResource(f[1], x.icon); rv.setTextViewText(f[2], x.t); rv.setTextViewText(f[3], x.pr)
                }
                val refresh = PendingIntent.getBroadcast(ctx, 78, Intent(ctx, ClockWidget::class.java).setAction(ClockWidget.ACTION_REFRESH),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                rv.setOnClickPendingIntent(R.id.tetRefresh, refresh)
            }
            val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            rv.setOnClickPendingIntent(R.id.tetRoot, open)
            ClockWidget.bindClock(ctx, rv, R.id.tetTime)
            return rv
        }

        // ---------------- số liệu ----------------
        private val THU = arrayOf("CN", "T2", "T3", "T4", "T5", "T6", "T7")

        private fun stripPrefix(s: String, pre: List<String>): String {
            var t = s.trim()
            for (p in pre) if (t.startsWith(p, ignoreCase = true) && t.length > p.length + 1) { t = t.substring(p.length).trim(); break }
            return t
        }

        fun data(ctx: Context, now: Calendar = Calendar.getInstance()): Data {
            val d = now.get(Calendar.DAY_OF_MONTH); val m = now.get(Calendar.MONTH) + 1; val y = now.get(Calendar.YEAR)
            val dow = now.get(Calendar.DAY_OF_WEEK) - 1
            val lu = LunarCalendar.convert(d, m, y)
            val time = String.format("%02d:%02d", now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE))
            val date = "${THU[dow]}, $d tháng $m"
            val dateShort = "${THU[dow]}, $d/$m"
            val lunar = "${lu.day}/${lu.month} ÂL"

            // vị trí: "phường/xã, tỉnh/thành" (bỏ chữ Phường/Xã/Tỉnh/Thành phố cho gọn)
            val wardPre = listOf("Phường", "Xã", "Thị trấn", "Đặc khu", "Thị xã", "Quận", "Huyện")
            val provPre = listOf("Thành phố", "Tỉnh", "TP.", "TP")
            val gps = Prefs.b(ctx, "gps_coords", false)
            val prov0 = try { WeatherRepo.provinceName(ctx) } catch (e: Throwable) { "" }
            val name0 = try { WeatherRepo.city(ctx).name } catch (e: Throwable) { "" }
            val prov = stripPrefix(prov0, provPre)
            val ward = if (gps && name0.isNotBlank() && stripPrefix(name0, provPre) != prov) stripPrefix(name0, wardPre) else ""

            val w = try { WeatherRepo.cached(ctx) } catch (e: Throwable) { null }
            val temp: String; val icon: Int; val desc: String; val hilo: String; val range: String
            if (w != null) {
                val (ds, ic) = WeatherRepo.desc(w.code, w.isDay, w.wind)
                temp = WeatherRepo.fmt(ctx, w.temp); icon = ic; desc = ds
                hilo = "Thấp ${WeatherRepo.fmt(ctx, w.min)} · Cao ${WeatherRepo.fmt(ctx, w.max)}"
                range = "${WeatherRepo.fmt(ctx, w.min).removeSuffix("°")}–${WeatherRepo.fmt(ctx, w.max)}"
            } else { temp = "--°"; icon = R.drawable.ic_w_partly; desc = "Chưa có dữ liệu"; hilo = "Mở app để cập nhật"; range = "--" }
            val fcList = try { WeatherRepo.forecast(ctx) } catch (e: Throwable) { emptyList() }
            val pop = (try { WeatherRepo.hourly(ctx).firstOrNull()?.pop } catch (e: Throwable) { null })?.takeIf { it >= 0 }
                ?: fcList.firstOrNull()?.pop?.takeIf { it >= 0 }
            val rain = if (pop != null) "$pop%" else "--%"
            val aqi = (try { WeatherRepo.aqi(ctx) } catch (e: Throwable) { null })?.let { "AQI $it" }

            // tuần hiện tại, thứ Hai → Chủ Nhật
            val start = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -((get(Calendar.DAY_OF_WEEK) + 5) % 7)) }
            val days = ArrayList<Array<String>>(); var today = 0
            for (i in 0 until 7) {
                val c = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, i) }
                val cd = c.get(Calendar.DAY_OF_MONTH); val cm = c.get(Calendar.MONTH) + 1; val cy = c.get(Calendar.YEAR)
                val l = LunarCalendar.convert(cd, cm, cy)
                days.add(arrayOf(THU[c.get(Calendar.DAY_OF_WEEK) - 1], "$cd", if (l.day == 1) "1/${l.month}" else "${l.day}"))
                if (cd == d && cm == m && cy == y) today = i
            }

            // ngày lễ sắp tới (kể cả hôm nay), tối đa 4
            val hol = ArrayList<Pair<String, String>>()
            val c = (now.clone() as Calendar)
            var k = 0
            while (hol.size < 4 && k < 400) {
                val cd = c.get(Calendar.DAY_OF_MONTH); val cm = c.get(Calendar.MONTH) + 1; val cy = c.get(Calendar.YEAR)
                for (n in Holidays.list(cd, cm, cy, LunarCalendar.convert(cd, cm, cy))) if (hol.size < 4)
                    hol.add(n to "${THU[c.get(Calendar.DAY_OF_WEEK) - 1]} $cd/$cm")
                c.add(Calendar.DAY_OF_MONTH, 1); k++
            }

            // dự báo 4 ngày: Nay, rồi các thứ tiếp theo
            val fc = ArrayList<Fc>()
            for (i in 0 until 4) {
                val dd = fcList.getOrNull(i)
                val lbl = if (i == 0) "Nay" else THU[(dow + i) % 7]
                if (dd != null) {
                    val ic = WeatherRepo.desc(dd.code, true).second
                    val lo = WeatherRepo.fmt(ctx, dd.min).removeSuffix("°"); val hi = WeatherRepo.fmt(ctx, dd.max)
                    fc.add(Fc(lbl, ic, "$lo–$hi", if (dd.pop >= 0) "${dd.pop}%" else "--%"))
                } else fc.add(Fc(lbl, R.drawable.ic_w_partly, "--", "--%"))
            }
            return Data(time, date, dateShort, lunar, ward, prov, temp, icon, desc, hilo, range, rain, aqi, days, today, hol, fc)
        }
    }
}
