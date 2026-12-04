package com.example.clockweather

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Màn hình báo thức: hiện trên màn hình khóa, có nút Tắt / Báo lại. */
class AlarmRingActivity : Activity() {
    companion object { const val ACT_CLOSE = "com.example.clockweather.CLOSE_RING" }
    private val closer = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { finish() } }

    @Suppress("DEPRECATION")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val label = intent.getStringExtra("label") ?: "Báo thức"
        val snooze = intent.getBooleanExtra("snooze", true)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF0B1F4D.toInt(), 0xFF2B2F6B.toInt(), 0xFF6A3C7A.toInt()))
        }
        root.addView(TextView(this).apply { text = "⏰"; textSize = 56f; gravity = Gravity.CENTER })
        root.addView(TextView(this).apply {
            text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()); textSize = 84f; setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.create("sans-serif-thin", android.graphics.Typeface.NORMAL); gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply { text = label; textSize = 22f; setTextColor(0xFFB2EBF2.toInt()); gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(48)) })

        fun btn(t: String, fill: Int, act: String): TextView = TextView(this).apply {
            text = t; textSize = 18f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; typeface = android.graphics.Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply { cornerRadius = dp(40).toFloat(); setColor(fill); setStroke(dp(1), 0x66FFFFFF) }
            layoutParams = LinearLayout.LayoutParams(-1, dp(60)).apply { setMargins(0, dp(8), 0, dp(8)) }
            setOnClickListener {
                startService(Intent(this@AlarmRingActivity, AlarmService::class.java).setAction(act))
                finish()
            }
        }
        if (snooze) root.addView(btn("Báo lại ${AlarmStore.snoozeMin(this)} phút", 0x33FFFFFF, AlarmService.ACT_SNOOZE))
        root.addView(btn("Tắt", 0xCC2E93AA.toInt(), AlarmService.ACT_STOP))
        setContentView(root)

        val f = IntentFilter(ACT_CLOSE)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(closer, f, Context.RECEIVER_NOT_EXPORTED) else registerReceiver(closer, f)
    }

    override fun onDestroy() { try { unregisterReceiver(closer) } catch (e: Exception) { }; super.onDestroy() }
}
