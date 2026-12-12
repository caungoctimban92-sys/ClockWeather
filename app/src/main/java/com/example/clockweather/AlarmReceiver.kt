package com.example.clockweather

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> AlarmStore.scheduleAll(ctx)
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                AlarmStore.scheduleAll(ctx)
                try { Reminders.scheduleNext(ctx) } catch (e: Throwable) { }   // thông báo ngày lễ / mùng 1 / rằm
                // Vừa cập nhật app: vẽ lại mọi widget đang đặt theo giao diện mới (không cần xoá thêm lại hay khởi động lại máy)
                refreshAllWidgets(ctx)
            }
            AlarmStore.ACT_ALARM -> {
                val a = AlarmStore.find(ctx, intent.getIntExtra("id", 0)) ?: return
                if (a.days == 0) {
                    a.on = false
                    val l = AlarmStore.list(ctx); l.firstOrNull { it.id == a.id }?.on = false; AlarmStore.save(ctx, l)
                } else AlarmStore.schedule(ctx, a)     // đặt lần kêu kế tiếp
                Prefs.sp(ctx).edit().putInt("snooze_min", a.snoozeMin).putInt("snooze_left", a.snoozeCount).apply()
                ring(ctx, a.label.ifEmpty { "Báo thức" }, a.vibrate, a.snooze && a.snoozeCount > 0)
            }
            AlarmStore.ACT_SNOOZE -> {
                Prefs.sp(ctx).edit().putLong("snooze_end", 0L).apply()
                ring(ctx, Prefs.s(ctx, "snooze_label", "Báo thức"), true, AlarmStore.snoozeLeft(ctx) > 0)
            }
            AlarmStore.ACT_TIMER -> {
                Prefs.sp(ctx).edit().putLong("timer_end", 0L).apply()
                ring(ctx, "Hết giờ hẹn", true, false)
            }
        }
    }

    private fun ring(ctx: Context, label: String, vibrate: Boolean, snooze: Boolean) {
        val i = Intent(ctx, AlarmService::class.java).putExtra("label", label).putExtra("vib", vibrate).putExtra("snooze", snooze)
        try { ContextCompat.startForegroundService(ctx, i) } catch (e: Exception) {
            try { ctx.startActivity(Intent(ctx, AlarmRingActivity::class.java).putExtra("label", label).putExtra("snooze", snooze).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e2: Exception) { }
        }
    }

    private fun refreshAllWidgets(ctx: Context) {
        if (android.os.Build.VERSION.SDK_INT < 26) return
        try {
            val mgr = android.appwidget.AppWidgetManager.getInstance(ctx)
            for (p in mgr.getInstalledProvidersForPackage(ctx.packageName, null)) {
                val ids = mgr.getAppWidgetIds(p.provider)
                if (ids.isEmpty()) continue
                ctx.sendBroadcast(Intent(android.appwidget.AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .setComponent(p.provider).putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
            }
        } catch (e: Throwable) { }
    }
}
