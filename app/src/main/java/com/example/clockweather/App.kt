package com.example.clockweather

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import kotlin.concurrent.thread

/** Khi người dùng bật màn hình / mở khóa máy thì làm mới thời tiết (nếu dữ liệu cũ hơn 15 phút: đỡ tải mạng mỗi lần mở khoá). */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) {
                val t = Prefs.sp(ctx).getLong("w_time", 0L)
                if (System.currentTimeMillis() - t < 15 * 60 * 1000L) return
                thread {
                    try { WeatherRepo.refreshLocation(ctx); WeatherRepo.fetch(ctx); ClockWidget.updateAll(ctx) } catch (e: Exception) { }
                }
            }
        }
        val f = IntentFilter().apply { addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_SCREEN_ON) }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED) else registerReceiver(r, f)

        // Widget Pin thiết bị: pin máy đổi → vẽ lại (chỉ khi % hoặc trạng thái sạc đổi)
        val bat = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) { try { BatteryWidget.onBatteryTick(ctx) } catch (e: Exception) { }; try { SystemWidget.onBatteryTick(ctx) } catch (e: Exception) { } }
        }
        val fb = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(bat, fb, Context.RECEIVER_NOT_EXPORTED) else registerReceiver(bat, fb)
        // pin tai nghe/đồng hồ đổi, thiết bị Bluetooth kết nối/ngắt (do ứng dụng Bluetooth của máy gửi nên cần EXPORTED)
        val bt = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) { try { BatteryWidget.updateAll(ctx) } catch (e: Exception) { } }
        }
        val fbt = IntentFilter().apply {
            addAction(BatteryWidget.BT_BATTERY_CHANGED)
            addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(android.bluetooth.BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        try { if (Build.VERSION.SDK_INT >= 33) registerReceiver(bt, fbt, Context.RECEIVER_EXPORTED) else registerReceiver(bt, fbt) } catch (e: Exception) { }
    }
}
