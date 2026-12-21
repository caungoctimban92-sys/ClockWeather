package com.example.clockweather.tet

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.clockweather.ClockWidget
import com.example.clockweather.MainActivity
import com.example.clockweather.R
import com.example.clockweather.RongWidget

/**
 * Đổ dữ liệu vào 5 bố cục tet_l42..tet_l46. Mỗi bố cục = ảnh nền Thuong gửi (giãn đủ ô) + chữ thật
 * đặt đúng ô trên ảnh theo toạ độ tỉ lệ (sinh bởi tools/gen_layouts.py). Cỡ chữ tính bằng dp nên không
 * phình theo cỡ chữ hệ thống; ô "hôm nay" màu vàng là ảnh cắt từ chính nền, chạy theo ngày thật.
 */
object TetViews {
    private val WD = intArrayOf(R.id.wd0, R.id.wd1, R.id.wd2, R.id.wd3, R.id.wd4, R.id.wd5, R.id.wd6)
    private val WN = intArrayOf(R.id.wn0, R.id.wn1, R.id.wn2, R.id.wn3, R.id.wn4, R.id.wn5, R.id.wn6)
    private val WL = intArrayOf(R.id.wl0, R.id.wl1, R.id.wl2, R.id.wl3, R.id.wl4, R.id.wl5, R.id.wl6)
    private val WDT = intArrayOf(R.id.wdt0, R.id.wdt1, R.id.wdt2, R.id.wdt3, R.id.wdt4, R.id.wdt5, R.id.wdt6)
    private val WNT = intArrayOf(R.id.wnt0, R.id.wnt1, R.id.wnt2, R.id.wnt3, R.id.wnt4, R.id.wnt5, R.id.wnt6)
    private val WLT = intArrayOf(R.id.wlt0, R.id.wlt1, R.id.wlt2, R.id.wlt3, R.id.wlt4, R.id.wlt5, R.id.wlt6)
    private val WG = intArrayOf(R.id.wg0, R.id.wg1, R.id.wg2, R.id.wg3, R.id.wg4, R.id.wg5, R.id.wg6)
    private val EN = intArrayOf(R.id.e0n, R.id.e1n, R.id.e2n, R.id.e3n, R.id.e4n)
    private val ED = intArrayOf(R.id.e0d, R.id.e1d, R.id.e2d, R.id.e3d, R.id.e4d)
    private val FL = intArrayOf(R.id.f0l, R.id.f1l, R.id.f2l, R.id.f3l)
    private val FI = intArrayOf(R.id.f0i, R.id.f1i, R.id.f2i, R.id.f3i)
    private val FR = intArrayOf(R.id.f0r, R.id.f1r, R.id.f2r, R.id.f3r)
    private val FP = intArrayOf(R.id.f0p, R.id.f1p, R.id.f2p, R.id.f3p)


    fun layoutOf(l: TetLevel) = when (l) {
        TetLevel.L42 -> R.layout.tet_l42; TetLevel.L43 -> R.layout.tet_l43; TetLevel.L44 -> R.layout.tet_l44
        TetLevel.L45 -> R.layout.tet_l45; TetLevel.L46 -> R.layout.tet_l46
    }

    /** Ghép tên sự kiện cho gọn. */
    private fun shortName(n: String, narrow: Boolean): String {
        var s = n.replace("Quân đội nhân dân", "QĐND")
        if (narrow) s = s.replace("Việt Nam", "VN")
        return s
    }

    fun build(ctx: Context, s: TetUiState, level: TetLevel): RemoteViews {
        val rv = RemoteViews(ctx.packageName, layoutOf(level))
        rv.setTextViewText(R.id.tDate, s.date)
        rv.setTextViewText(R.id.tLunar, s.lunar)
        rv.setTextViewText(R.id.tPlace, s.place)
        // bộ icon thời tiết Chân thực (như widget robot); trạng thái chưa có ảnh chân thực giữ icon 3D
        rv.setImageViewResource(R.id.tIcon, RongWidget.realIcon(s.icon, 0, true))
        rv.setContentDescription(R.id.tIcon, s.desc)
        rv.setTextViewText(R.id.tTemp, s.temp)
        rv.setTextViewText(R.id.tDesc, s.desc)
        rv.setTextViewText(R.id.tHiLo, s.hiLo)
        if (level != TetLevel.L46) {
            rv.setTextViewText(R.id.tRain, s.rain)
            if (s.aqi != null) rv.setTextViewText(R.id.tAqi, s.aqi) else rv.setViewVisibility(R.id.tAqi, View.GONE)
        }
        if (level >= TetLevel.L43) {
            s.week.take(7).forEachIndexed { i, d ->
                // ô hôm nay dùng bộ chữ riêng (đỏ nâu, viền sáng) cho rõ trên nền vàng; ô thường dùng chữ sáng có bóng tối
                val on = if (d.today) View.GONE else View.VISIBLE; val onT = if (d.today) View.VISIBLE else View.GONE
                rv.setTextViewText(WD[i], d.dow); rv.setTextViewText(WN[i], d.day); rv.setTextViewText(WL[i], d.lunar)
                rv.setTextViewText(WDT[i], d.dow); rv.setTextViewText(WNT[i], d.day); rv.setTextViewText(WLT[i], d.lunar)
                rv.setViewVisibility(WD[i], on); rv.setViewVisibility(WN[i], on); rv.setViewVisibility(WL[i], on)
                rv.setViewVisibility(WDT[i], onT); rv.setViewVisibility(WNT[i], onT); rv.setViewVisibility(WLT[i], onT)
                rv.setViewVisibility(WG[i], onT)
            }
        }
        val rows: List<TetEvent> = when (level) {
            TetLevel.L44 -> s.events.take(1) + s.tet
            TetLevel.L45 -> s.events.take(4) + s.tet
            TetLevel.L46 -> s.events.take(2) + s.tet
            else -> emptyList()
        }
        val slots = when (level) { TetLevel.L44 -> 2; TetLevel.L45 -> 5; TetLevel.L46 -> 3; else -> 0 }
        for (i in 0 until slots) {
            // sự kiện cuối luôn là Tết Nguyên Đán; thiếu sự kiện thì ô trống được ẩn, Tết vẫn ở dòng cuối
            val e = if (i == slots - 1) s.tet else rows.getOrNull(i)?.takeIf { it !== s.tet }
            if (e == null) { rv.setViewVisibility(EN[i], View.INVISIBLE); rv.setViewVisibility(ED[i], View.INVISIBLE); continue }
            rv.setTextViewText(EN[i], shortName(e.name, level == TetLevel.L45))
            rv.setTextViewText(ED[i], e.date)
        }
        if (level == TetLevel.L46) {
            for (i in 0 until 4) {
                val f = s.forecast.getOrNull(i)
                if (f == null) { rv.setViewVisibility(FL[i], View.INVISIBLE); continue }
                rv.setTextViewText(FL[i], f.label); rv.setImageViewResource(FI[i], RongWidget.realIcon(f.icon, 0, true))
                rv.setTextViewText(FR[i], f.range); rv.setTextViewText(FP[i], f.rain)
            }
        }
        // chạm: cả widget mở app, cụm thời tiết làm mới số liệu, giờ mở Đồng hồ của máy
        try {
            rv.setOnClickPendingIntent(R.id.tRoot, PendingIntent.getActivity(ctx, 61, Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            rv.setOnClickPendingIntent(R.id.tWeather, PendingIntent.getBroadcast(ctx, 77,
                Intent(ctx, ClockWidget::class.java).setAction(ClockWidget.ACTION_REFRESH),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        } catch (e: Throwable) { }
        ClockWidget.bindClock(ctx, rv, R.id.tClock)
        return rv
    }
}
