package com.example.clockweather

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationManagerCompat

/** Mục "Quyền ứng dụng" trong Cài đặt: hiện trạng thái từng quyền và nút cấp quyền. */
class PermPane(private val act: MainActivity) {
    private val dp = act.resources.displayMetrics.density
    private fun px(v: Int) = (v * dp).toInt()

    private fun granted(p: String) = ContextCompat.checkSelfPermission(act, p) == PackageManager.PERMISSION_GRANTED
    fun locOk() = granted(Manifest.permission.ACCESS_FINE_LOCATION) || granted(Manifest.permission.ACCESS_COARSE_LOCATION)
    private fun bgLocOk() = Build.VERSION.SDK_INT < 29 || granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    fun notifOk() = NotificationManagerCompat.from(act).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || granted(Manifest.permission.POST_NOTIFICATIONS))
    fun batteryOk() = (act.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(act.packageName)

    fun appSettings() = try {
        act.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + act.packageName)))
    } catch (e: Exception) { }

    fun refresh() {
        val box = act.findViewById<LinearLayout>(R.id.llPerms) ?: return
        box.removeAllViews()
        row(box, "Vị trí", "Thời tiết tự động theo vị trí hiện tại của bạn", locOk(), "Đã cấp", "Chưa cấp", "Cấp quyền") { act.requestLocation() }
        row(box, "Vị trí chạy nền", "Chọn “Luôn cho phép” để widget cập nhật vị trí khi đóng app", bgLocOk(), "Đã cấp", "Chưa cấp", "Cấp quyền") {
            if (Build.VERSION.SDK_INT in 29..29 && locOk()) {
                act.askLocation.launch(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
            } else {
                android.widget.Toast.makeText(act, "Vào Quyền → Vị trí → chọn “Luôn cho phép”", android.widget.Toast.LENGTH_LONG).show()
                appSettings()
            }
        }
        row(box, "Thông báo", "Nhắc sự kiện lịch và thông báo của app", notifOk(), "Đã cấp", "Chưa cấp", "Cấp quyền") {
            if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) act.askNotifications()
            else try {
                act.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, act.packageName))
            } catch (e: Exception) { appSettings() }
        }
        row(box, "Không giới hạn pin", "Tránh hệ thống dừng widget ở chế độ nền", batteryOk(), "Đã tắt giới hạn", "Đang giới hạn", "🔋 Mở cài đặt tối ưu pin") {
            try {
                act.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + act.packageName)))
            } catch (e: Exception) {
                try { act.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (e2: Exception) { appSettings() }
            }
        }
        button(box, "🚀 Tự khởi chạy / chạy nền (theo hãng)") { openAutostart() }
        button(box, "⚙️ Cài đặt ứng dụng hệ thống") { appSettings() }
    }

    private fun row(box: LinearLayout, title: String, desc: String, ok: Boolean, okTxt: String, noTxt: String, btnTxt: String, onClick: () -> Unit) {
        val head = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, px(if (box.childCount == 0) 0 else 14), 0, 0) }
        val left = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        left.addView(TextView(act).apply { text = title; textSize = 16f; setTextColor(Color.WHITE); setTypeface(null, android.graphics.Typeface.BOLD) })
        left.addView(TextView(act).apply { text = desc; textSize = 12.5f; setTextColor(0xCCFFFFFF.toInt()) })
        head.addView(left)
        head.addView(TextView(act).apply {
            text = (if (ok) "✅ " else "⚠️ ") + (if (ok) okTxt else noTxt)
            textSize = 13f; setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(if (ok) 0xFF69F0AE.toInt() else 0xFFFFD54F.toInt()); setPadding(px(8), 0, 0, 0)
            if (Tet.on) {
                // giao diện Tết: trạng thái là nút kem chữ nâu (pin đã tắt giới hạn: nút vàng), theo ảnh mẫu
                background = TetDrawable(act.resources.displayMetrics.density, 18f, if (ok && okTxt.contains("giới hạn")) Tet.SURF_YELLOW else Tet.SURF_CREAM)
                setTextColor(if (ok) Tet.BROWN else Tet.RED_TXT); textSize = 14.5f
                setPadding(px(14), px(8), px(14), px(10))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = px(8) }
            }
        })
        box.addView(head)
        if (!ok) button(box, btnTxt, onClick)
    }

    private fun button(box: LinearLayout, text: String, onClick: () -> Unit) {
        box.addView(AppCompatButton(act).apply {
            this.text = text; isAllCaps = false; textSize = 13.5f; setTextColor(Color.WHITE); setTypeface(null, android.graphics.Typeface.BOLD)
            minHeight = 0; minimumHeight = 0; setPadding(px(14), px(10), px(14), px(10))
            also { Themes.applyGlass(it, true) }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = px(8) }
            setOnClickListener { onClick() }
        })
    }

    /** Mở trang "Tự khởi chạy" của từng hãng (vivo, iQOO, Xiaomi, OPPO, Huawei, Samsung...). Không có thì mở cài đặt ứng dụng. */
    fun openAutostart() {
        val list = listOf(
            "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
            "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager",
            "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.PurviewTabActivity",
            "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
            "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
            "com.oppo.safe" to "com.oppo.safe.permission.startup.StartupAppListActivity",
            "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            "com.samsung.android.lool" to "com.samsung.android.sm.ui.battery.BatteryActivity",
            "com.transsion.phonemaster" to "com.cyin.himgr.autostart.AutoStartActivity"
        )
        for ((pkg, cls) in list) {
            try {
                act.startActivity(Intent().setComponent(ComponentName(pkg, cls)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: Exception) { }
        }
        android.widget.Toast.makeText(act, "Máy không có trang riêng. Vào Pin / Tự khởi chạy trong cài đặt ứng dụng.", android.widget.Toast.LENGTH_LONG).show()
        appSettings()
    }
}
