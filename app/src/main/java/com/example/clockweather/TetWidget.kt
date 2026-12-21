package com.example.clockweather

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import com.example.clockweather.tet.TetGlanceWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Bộ nhận của widget "Đồng Hồ Tết" (giao diện viết bằng Jetpack Glance, xem gói tet/).
 * Giữ tên lớp cũ để manifest, nút "Thêm widget" trong app và ClockWidget.updateAll không phải đổi.
 */
class TetWidget : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TetGlanceWidget()

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        super.onUpdate(ctx, mgr, ids)
        kick(ctx)
    }

    override fun onEnabled(ctx: Context) { super.onEnabled(ctx); kick(ctx) }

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

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        fun ids(ctx: Context): IntArray = try {
            AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, TetWidget::class.java))
        } catch (e: Throwable) { IntArray(0) }

        /** Dựng lại mọi widget Đồng Hồ Tết đang đặt (sau khi có thời tiết mới, đổi ngày...). */
        fun updateAll(ctx: Context) {
            if (ids(ctx).isEmpty()) return
            val app = ctx.applicationContext
            scope.launch { try { TetGlanceWidget().updateAll(app) } catch (e: Throwable) { } }
        }
    }
}
