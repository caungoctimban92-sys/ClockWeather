package com.example.clockweather

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.widget.RemoteViews

/**
 * Widget vẽ bằng ảnh nền + chữ đặt theo tỷ lệ (Sơn Thủy, Lịch Tổng Hợp, Đồng hồ Thời Tiết) bị kéo méo
 * khi ô widget trên máy khác tỷ lệ thiết kế (vd lưới 5 cột của vivo X200 Pro làm widget hẹp hơn).
 * Giải pháp: giữ đúng tỷ lệ thiết kế, căn giữa, phần dư để trống bằng padding (ảnh nền và các lớp chữ cùng padding).
 * Lệch dưới 10% thì giữ nguyên như cũ để không thay đổi trên máy đang dùng tốt.
 */
object WidgetFit {
    /** Kích thước thật (dp) của widget theo hướng màn hình hiện tại. */
    fun sizeDp(ctx: Context, mgr: AppWidgetManager, id: Int): Pair<Int, Int> {
        val o = try { mgr.getAppWidgetOptions(id) } catch (e: Throwable) { null } ?: return Pair(0, 0)
        val land = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val w = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val h = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        return Pair(w, h)
    }

    /** Padding (px: trái, trên, phải, dưới) để nội dung tỷ lệ dw:dh nằm giữa ô wDp x hDp; null nếu không cần. */
    fun pads(ctx: Context, wDp: Int, hDp: Int, dw: Float, dh: Float): IntArray? {
        if (wDp <= 0 || hDp <= 0) return null
        val r = (wDp.toFloat() / hDp) / (dw / dh)
        if (r in 0.90f..1.10f) return null
        val d = ctx.resources.displayMetrics.density
        val wpx = wDp * d; val hpx = hDp * d
        return if (r < 1f) {   // ô hẹp hơn thiết kế: thừa chiều cao -> để trống trên/dưới
            val ch = wpx * dh / dw; val p = ((hpx - ch) / 2f).toInt().coerceAtLeast(0)
            intArrayOf(0, p, 0, p)
        } else {               // ô rộng hơn: để trống hai bên
            val cw = hpx * dw / dh; val p = ((wpx - cw) / 2f).toInt().coerceAtLeast(0)
            intArrayOf(p, 0, p, 0)
        }
    }

    fun apply(v: RemoteViews, p: IntArray?, vararg ids: Int) {
        val q = p ?: intArrayOf(0, 0, 0, 0)
        for (id in ids) try { v.setViewPadding(id, q[0], q[1], q[2], q[3]) } catch (e: Throwable) { }
    }
}
