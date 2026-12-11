package com.example.clockweather

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.AlarmClock

/**
 * Bấm vào giờ trên widget: activity trong suốt, mở ứng dụng Đồng hồ của máy rồi đóng ngay.
 * Không mở thẳng từ widget vì một số máy (vivo…) chặn lặng lẽ lệnh SHOW_ALARMS gửi qua PendingIntent.
 * Thử lần lượt: lệnh chuẩn SHOW_ALARMS → mở app Đồng hồ theo tên gói của từng hãng → mở app mình.
 */
class OpenClockActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ok = tryStart(Intent(AlarmClock.ACTION_SHOW_ALARMS)) ||
            CLOCK_PACKAGES.any { p -> packageManager.getLaunchIntentForPackage(p)?.let { tryStart(it) } == true } ||
            tryStart(Intent(this, MainActivity::class.java))
        finish()
        overridePendingTransition(0, 0)
    }

    private fun tryStart(i: Intent): Boolean = try {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (i.resolveActivity(packageManager) == null) false else { startActivity(i); true }
    } catch (e: Throwable) { false }

    companion object {
        /** Gói ứng dụng Đồng hồ của các hãng (vivo, Google, Samsung, Xiaomi, OPPO/realme, OnePlus, Huawei, Asus, Sony…). */
        val CLOCK_PACKAGES = listOf(
            "com.android.BBKClock", "com.vivo.clock",
            "com.google.android.deskclock", "com.android.deskclock",
            "com.sec.android.app.clockpackage", "com.coloros.alarmclock", "com.oplus.alarmclock",
            "com.oneplus.deskclock", "com.huawei.deskclock", "com.hihonor.deskclock",
            "com.asus.deskclock", "com.sonyericsson.organizer", "com.lenovo.deskclock", "com.transsion.deskclock"
        )
    }
}
