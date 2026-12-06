package com.example.clockweather

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.SuperscriptSpan
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar

/**
 * Widget "Lịch Tháng": kính trong suốt, dựng bằng view thật (chữ + khung co giãn) nên luôn khớp khung widget,
 * không bị phóng to hay cắt dù launcher báo kích thước lệch.
 * Bố cục theo kích thước: rộng = ô ngày + lịch tháng; vừa = lịch tháng; nhỏ = ô ngày.
 * Android 12+: gửi cả 3 bố cục, hệ thống tự chọn theo khung thật. Máy cũ: chọn theo kích thước launcher báo.
 */
class MonthWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) push(ctx, mgr, id)
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle) = push(ctx, mgr, id)

    override fun onDeleted(ctx: Context, ids: IntArray) {
        val e = Prefs.sp(ctx).edit(); for (id in ids) e.remove("mw_off_$id"); e.apply()
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        when (intent.action) {
            ACT_PREV, ACT_NEXT, ACT_TODAY -> if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val k = "mw_off_$id"
                val off = when (intent.action) { ACT_PREV -> Prefs.i(ctx, k, 0) - 1; ACT_NEXT -> Prefs.i(ctx, k, 0) + 1; else -> 0 }
                Prefs.sp(ctx).edit().putInt(k, off).apply()
                push(ctx, AppWidgetManager.getInstance(ctx), id)
            }
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_BOOT_COMPLETED -> {
                val mgr = AppWidgetManager.getInstance(ctx)
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, MonthWidget::class.java))
                val e = Prefs.sp(ctx).edit(); for (i in ids) e.remove("mw_off_$i"); e.apply()
                updateAll(ctx)
            }
        }
    }

    companion object {
        private const val ACT_PREV = "com.example.clockweather.MW_PREV"
        private const val ACT_NEXT = "com.example.clockweather.MW_NEXT"
        private const val ACT_TODAY = "com.example.clockweather.MW_TODAY"

        const val MODE_FULL = 0
        const val MODE_MONTH = 1
        const val MODE_DAY = 2

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            for (id in mgr.getAppWidgetIds(ComponentName(ctx, MonthWidget::class.java))) push(ctx, mgr, id)
        }

        private fun push(ctx: Context, mgr: AppWidgetManager, id: Int) {
            try { mgr.updateAppWidget(id, build(ctx, mgr, id)) } catch (e: Throwable) { }
        }

        // máy cũ (dưới Android 12): theo kích thước tối thiểu launcher báo (4 ô ≈ 250dp, 3 ô ≈ 180dp)
        fun modeFor(wDp: Int, hDp: Int) = when {
            wDp >= 250 && hDp >= 100 -> MODE_FULL
            wDp >= 180 && hDp >= 100 -> MODE_MONTH
            else -> MODE_DAY
        }

        fun build(ctx: Context, mgr: AppWidgetManager, id: Int): RemoteViews {
            val off = Prefs.i(ctx, "mw_off_$id", 0)
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                // hệ thống chọn bố cục lớn nhất vừa với khung thật
                // mốc theo kích thước thật (đo trên máy, giống Widget Pro): 4 cột ≈ 350–390dp → đầy đủ,
                // 3 cột ≈ 260–290dp → chỉ lịch tháng, 2 cột ≈ 170–200dp → chỉ ô ngày
                return RemoteViews(mapOf(
                    android.util.SizeF(100f, 100f) to views(ctx, MODE_DAY, off, id),
                    android.util.SizeF(230f, 100f) to views(ctx, MODE_MONTH, off, id),
                    android.util.SizeF(320f, 100f) to views(ctx, MODE_FULL, off, id)))
            }
            val o = mgr.getAppWidgetOptions(id)
            val land = ctx.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            val w = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320)
            val h = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 240)
            return views(ctx, modeFor(w, h), off, id)
        }

        /** Bản xem trong app theo kích thước (dp). */
        fun preview(ctx: Context, wDp: Int, hDp: Int): RemoteViews = views(ctx, modeFor(wDp, hDp), 0, -1)

        private val DOW = arrayOf("CHỦ NHẬT", "THỨ HAI", "THỨ BA", "THỨ TƯ", "THỨ NĂM", "THỨ SÁU", "THỨ BẢY")
        private val RED = Color.rgb(255, 107, 107)
        private val YEL = Color.rgb(255, 213, 79)

        /** id < 0 = bản xem trước trong app (không gắn nút bấm). */
        fun views(ctx: Context, mode: Int, offset: Int, id: Int): RemoteViews {
            val layout = when (mode) { MODE_FULL -> R.layout.widget_month_full; MODE_MONTH -> R.layout.widget_month_grid; else -> R.layout.widget_month_day }
            val rv = RemoteViews(ctx.packageName, layout)
            val today = Calendar.getInstance()
            if (mode != MODE_MONTH) fillDay(rv, today, compact = mode == MODE_DAY)
            if (mode != MODE_DAY) fillMonth(ctx, rv, today, offset)

            if (id >= 0) {
                val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                fun act(a: String, rq: Int) = PendingIntent.getBroadcast(ctx, id * 10 + rq,
                    Intent(ctx, MonthWidget::class.java).setAction(a).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                rv.setOnClickPendingIntent(R.id.mwRoot, open)
                if (mode != MODE_MONTH) rv.setOnClickPendingIntent(R.id.mwPanel, open)
                if (mode != MODE_DAY) {
                    rv.setOnClickPendingIntent(R.id.mwGrid, open)
                    rv.setOnClickPendingIntent(R.id.mwPrev, act(ACT_PREV, 1))
                    rv.setOnClickPendingIntent(R.id.mwNext, act(ACT_NEXT, 2))
                    rv.setOnClickPendingIntent(R.id.mwTitle, act(ACT_TODAY, 3))
                }
            }
            return rv
        }

        private fun fillDay(rv: RemoteViews, cal: Calendar, compact: Boolean) {
            val dd = cal.get(Calendar.DAY_OF_MONTH); val mm = cal.get(Calendar.MONTH) + 1; val yy = cal.get(Calendar.YEAR)
            val l = LunarCalendar.convert(dd, mm, yy)
            rv.setTextViewText(R.id.mwDow, DOW[cal.get(Calendar.DAY_OF_WEEK) - 1])
            rv.setTextViewText(R.id.mwDay, "$dd")
            rv.setTextViewText(R.id.mwMonth, "Tháng $mm · $yy")
            rv.setTextViewText(R.id.mwYear, "Năm ${LunarCalendar.canChi(l.year)}")
            if (compact) {
                rv.setTextViewText(R.id.mwLunar, "Âm lịch: ${l.day}/${l.month}")
            } else {
                rv.setTextViewText(R.id.mwLunarLbl, "ÂM LỊCH")
                rv.setTextViewText(R.id.mwLunar, "${l.day}/${l.month}" + if (l.leap) "N" else "")
                rv.setTextViewText(R.id.mwDayCc, "Ngày ${DayInfo.of(dd, mm, yy, l).dayCanChi}")
            }
        }

        private val DIDS = IntArray(42)
        private val LIDS = IntArray(42)
        private val CIDS = IntArray(42)
        private val ROWS = intArrayOf(R.id.mwRow0, R.id.mwRow1, R.id.mwRow2, R.id.mwRow3, R.id.mwRow4, R.id.mwRow5)

        private fun ids(ctx: Context) {
            if (DIDS[0] != 0) return
            val r = ctx.resources
            for (i in 0 until 42) {
                DIDS[i] = r.getIdentifier("mwD$i", "id", ctx.packageName)
                LIDS[i] = r.getIdentifier("mwL$i", "id", ctx.packageName)
                CIDS[i] = r.getIdentifier("mwCell$i", "id", ctx.packageName)
            }
        }

        private fun fillMonth(ctx: Context, rv: RemoteViews, today: Calendar, offset: Int) {
            ids(ctx)
            val view = (today.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, offset) }
            val vy = view.get(Calendar.YEAR); val vm = view.get(Calendar.MONTH)
            rv.setTextViewText(R.id.mwTitle, "Tháng ${vm + 1} · $vy")
            val first = (view.get(Calendar.DAY_OF_WEEK) + 5) % 7
            val days = view.getActualMaximum(Calendar.DAY_OF_MONTH)
            val rows = (first + days + 6) / 7
            for (r in 0 until 6) rv.setViewVisibility(ROWS[r], if (r < rows) View.VISIBLE else View.GONE)
            val prev = (view.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
            val next = (view.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
            val prevDays = prev.getActualMaximum(Calendar.DAY_OF_MONTH)
            val mine = try { MyEvents.byDay(ctx, vy, vm) } catch (e: Throwable) { emptyMap() }
            val isThisMonth = today.get(Calendar.YEAR) == vy && today.get(Calendar.MONTH) == vm
            val td = today.get(Calendar.DAY_OF_MONTH)

            for (cell in 0 until rows * 7) {
                val col = cell % 7
                val inMonth = cell >= first && cell < first + days
                val (dd, mm, yy) = when {
                    inMonth -> Triple(cell - first + 1, vm + 1, vy)
                    cell < first -> Triple(prevDays - (first - cell - 1), prev.get(Calendar.MONTH) + 1, prev.get(Calendar.YEAR))
                    else -> Triple(cell - first - days + 1, next.get(Calendar.MONTH) + 1, next.get(Calendar.YEAR))
                }
                val l = LunarCalendar.convert(dd, mm, yy)
                val isToday = inMonth && isThisMonth && dd == td
                rv.setInt(CIDS[cell], "setBackgroundResource", if (isToday) R.drawable.mw_today else 0)

                val dayCol = when { !inMonth -> 0x59FFFFFF; isToday -> Color.WHITE; col == 6 -> RED; else -> Color.WHITE }
                val mark = inMonth && !isToday && ((mine[dd]?.isNotEmpty() == true) || Holidays.list(dd, mm, yy, l).isNotEmpty())
                if (mark) {
                    // chấm vàng nhỏ cạnh số ngày: ngày lễ / sự kiện của bạn
                    val s = SpannableString("$dd•")
                    s.setSpan(ForegroundColorSpan(YEL), s.length - 1, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    s.setSpan(RelativeSizeSpan(0.7f), s.length - 1, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    s.setSpan(SuperscriptSpan(), s.length - 1, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    rv.setTextViewText(DIDS[cell], s)
                } else rv.setTextViewText(DIDS[cell], "$dd")
                rv.setTextColor(DIDS[cell], dayCol)

                val special = l.day == 1 || l.day == 15
                rv.setTextViewText(LIDS[cell], if (l.day == 1) "${l.day}/${l.month}" else "${l.day}")
                rv.setTextColor(LIDS[cell], when { !inMonth -> 0x40FFFFFF; isToday -> 0xE6FFFFFF.toInt(); special -> YEL; else -> 0x99FFFFFF.toInt() })
            }
        }
    }
}
