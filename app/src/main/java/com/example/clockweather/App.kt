package com.example.clockweather

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import kotlin.concurrent.thread

/** Khi người dùng bật màn hình / mở khóa máy thì làm mới thời tiết (nếu dữ liệu cũ hơn 3 phút). */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) {
                val t = Prefs.sp(ctx).getLong("w_time", 0L)
                if (System.currentTimeMillis() - t < 3 * 60 * 1000L) return
                thread {
                    try { WeatherRepo.refreshLocation(ctx); WeatherRepo.fetch(ctx); ClockWidget.updateAll(ctx) } catch (e: Exception) { }
                }
            }
        }
        val f = IntentFilter().apply { addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_SCREEN_ON) }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED) else registerReceiver(r, f)
    }
}
