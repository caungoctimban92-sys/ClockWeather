package com.example.clockweather

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.graphics.Typeface
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar

/**
 * Đếm ngược sự kiện: dùng chung danh sách "sự kiện của bạn" (MyEvents) với tab Lịch.
 * Tính lần diễn ra tiếp theo của từng sự kiện (dương lịch / âm lịch, lặp hằng năm hoặc một lần).
 */
object Countdown {
    data class Next(val ev: MyEvent, val days: Int, val d: Int, val m: Int, val y: Int, val ld: Int, val lm: Int)

    /** Các ngày lễ để thêm nhanh: tên, âm lịch?, ngày, tháng. */
    val PRESETS = listOf(
        Triple("Tết Nguyên Đán", true, 1 to 1), Triple("Rằm tháng Giêng", true, 15 to 1),
        Triple("Giỗ Tổ Hùng Vương", true, 10 to 3), Triple("Tết Đoan Ngọ", true, 5 to 5),
        Triple("Lễ Vu Lan", true, 15 to 7), Triple("Tết Trung thu", true, 15 to 8),
        Triple("Ông Táo chầu trời", true, 23 to 12), Triple("Tết Dương lịch", false, 1 to 1),
        Triple("Valentine", false, 14 to 2), Triple("Quốc tế Phụ nữ 8/3", false, 8 to 3),
        Triple("Giải phóng miền Nam 30/4", false, 30 to 4), Triple("Quốc tế Lao động 1/5", false, 1 to 5),
        Triple("Quốc tế Thiếu nhi 1/6", false, 1 to 6), Triple("Quốc khánh 2/9", false, 2 to 9),
        Triple("Phụ nữ Việt Nam 20/10", false, 20 to 10), Triple("Nhà giáo Việt Nam 20/11", false, 20 to 11),
        Triple("Giáng sinh", false, 24 to 12),
    )

    /** Lần diễn ra tiếp theo (tính cả hôm nay) của mọi sự kiện, sắp xếp gần nhất trước. Tìm trong ~13 tháng tới. */
    fun upcoming(ctx: Context): List<Next> {
        val list = try { MyEvents.all(ctx) } catch (e: Throwable) { emptyList() }
        if (list.isEmpty()) return emptyList()
        val found = HashMap<Long, Next>()
        val c = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        for (i in 0..400) {
            if (found.size == list.size) break
            val d = c.get(Calendar.DAY_OF_MONTH); val m = c.get(Calendar.MONTH) + 1; val y = c.get(Calendar.YEAR)
            val l = LunarCalendar.convert(d, m, y)
            for (e in list) {
                if (found.containsKey(e.id)) continue
                if (MyEvents.matches(e, d, m, y, l)) found[e.id] = Next(e, i, d, m, y, l.day, l.month)
            }
            c.add(Calendar.DAY_OF_MONTH, 1)
        }
        return found.values.sortedWith(compareBy({ it.days }, { it.ev.title }))
    }

    fun subtitle(n: Next): String {
        val sb = StringBuilder("%02d/%02d/%04d".format(n.d, n.m, n.y))
        sb.append(" · ${n.ld}/${n.lm} ÂL")
        if (n.ev.lunar || n.ev.repeat) sb.append(" · hằng năm")
        return sb.toString()
    }

    fun updateAll(ctx: Context) {
        try { CountdownWidget.updateAll(ctx) } catch (e: Throwable) { }
        try { CountdownListWidget.updateAll(ctx) } catch (e: Throwable) { }
    }

    fun openApp(ctx: Context, code: Int): PendingIntent =
        PendingIntent.getActivity(ctx, code, Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("tab", 3).putExtra("wsel", 4),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    const val CYAN = 0xFF4FC3F7.toInt()

    /** "còn 62 ngày": số to màu xanh, chữ trắng nhỏ. */
    fun remainSpan(days: Int): CharSequence {
        if (days == 0) return SpannableStringBuilder("Hôm nay").apply {
            setSpan(ForegroundColorSpan(CYAN), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val sb = SpannableStringBuilder("còn ")
        val st = sb.length; sb.append(days.toString())
        sb.setSpan(RelativeSizeSpan(2.1f), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(ForegroundColorSpan(CYAN), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(StyleSpan(Typeface.BOLD), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.append(" ngày")
        return sb
    }
}

/** Widget Đếm ngược 2x2 (kéo được 3x2, 2x3, 3x3): sự kiện gần nhất, số ngày cực to. */
class CountdownWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val v = views(ctx)
        for (id in ids) try { mgr.updateAppWidget(id, v) } catch (e: Throwable) { }
    }
    override fun onReceive(ctx: Context, i: Intent) {
        super.onReceive(ctx, i)
        when (i.action) {
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_BOOT_COMPLETED -> Countdown.updateAll(ctx)
        }
    }
    companion object {
        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, CountdownWidget::class.java))
            if (ids.isEmpty()) return
            val v = views(ctx)
            for (id in ids) try { mgr.updateAppWidget(id, v) } catch (e: Throwable) { }
        }
        fun views(ctx: Context): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_countdown)
            val n = Countdown.upcoming(ctx).firstOrNull()
            if (n == null) {
                v.setTextViewText(R.id.cdTitle, "Đếm ngược")
                v.setTextViewText(R.id.cdNum, "+")
                v.setTextViewText(R.id.cdUnit, "Chạm để thêm sự kiện")
                v.setTextViewText(R.id.cdDate, "")
            } else {
                v.setTextViewText(R.id.cdTitle, n.ev.title)
                v.setTextViewText(R.id.cdNum, if (n.days == 0) "🎉" else n.days.toString())
                v.setTextViewText(R.id.cdUnit, if (n.days == 0) "Hôm nay!" else "ngày nữa")
                v.setTextViewText(R.id.cdDate, "%02d/%02d/%04d · %d/%d ÂL".format(n.d, n.m, n.y, n.ld, n.lm))
            }
            v.setOnClickPendingIntent(R.id.cdRoot, Countdown.openApp(ctx, 7901))
            return v
        }
    }
}

/** Widget Đếm ngược · danh sách 4x2 (kéo được 4x3): 3 sự kiện gần nhất. */
class CountdownListWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val v = views(ctx)
        for (id in ids) try { mgr.updateAppWidget(id, v) } catch (e: Throwable) { }
    }
    override fun onReceive(ctx: Context, i: Intent) {
        super.onReceive(ctx, i)
        when (i.action) {
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_BOOT_COMPLETED -> Countdown.updateAll(ctx)
        }
    }
    companion object {
        private val ROWS = intArrayOf(R.id.clRow0, R.id.clRow1, R.id.clRow2)
        private val NAMES = intArrayOf(R.id.clName0, R.id.clName1, R.id.clName2)
        private val DATES = intArrayOf(R.id.clDate0, R.id.clDate1, R.id.clDate2)
        private val NUMS = intArrayOf(R.id.clNum0, R.id.clNum1, R.id.clNum2)

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, CountdownListWidget::class.java))
            if (ids.isEmpty()) return
            val v = views(ctx)
            for (id in ids) try { mgr.updateAppWidget(id, v) } catch (e: Throwable) { }
        }
        fun views(ctx: Context): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_countdown_list)
            val list = Countdown.upcoming(ctx).take(3)
            for (i in 0 until 3) {
                val n = list.getOrNull(i)
                if (n == null) {
                    v.setViewVisibility(ROWS[i], if (i == 0 && list.isEmpty()) View.VISIBLE else View.INVISIBLE)
                    if (i == 0) {
                        v.setTextViewText(NAMES[0], "Chưa có sự kiện")
                        v.setTextViewText(DATES[0], "Chạm để thêm sự kiện")
                        v.setTextViewText(NUMS[0], "+")
                    }
                } else {
                    v.setViewVisibility(ROWS[i], View.VISIBLE)
                    v.setTextViewText(NAMES[i], n.ev.title)
                    v.setTextViewText(DATES[i], Countdown.subtitle(n))
                    v.setTextViewText(NUMS[i], Countdown.remainSpan(n.days))
                }
            }
            v.setOnClickPendingIntent(R.id.clRoot, Countdown.openApp(ctx, 7902))
            return v
        }
    }
}
