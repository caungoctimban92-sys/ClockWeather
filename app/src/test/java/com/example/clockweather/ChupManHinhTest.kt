package com.example.clockweather

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.ScrollView
import com.google.android.material.tabs.TabLayout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** Chụp ảnh màn hình các tab để xem trước giao diện (chỉ dùng cho nhánh xem trước, không vào bản phát hành). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-420dpi")
class ChupManHinhTest {
    private val out = File(System.getProperty("user.dir"), "build/shots").apply { mkdirs() }

    private fun idle(ms: Long = 300) {
        // cho đồng hồ giả chạy tới để các hiệu ứng (màn hình chào mờ dần) kết thúc
        repeat(6) { ShadowLooper.idleMainLooper(ms / 6, java.util.concurrent.TimeUnit.MILLISECONDS); Thread.sleep(ms / 6) }
        ShadowLooper.idleMainLooper()
    }

    private fun shot(root: View, name: String) {
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun run(prefix: String, style: Int?) {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        if (style != null) Prefs.sp(ctx).edit().putInt("glass_style", style).putBoolean("tet2027_macdinh", true).commit()
        val ctl = Robolectric.buildActivity(MainActivity::class.java).setup()
        idle(1500); Thread.sleep(2500); idle(1500); idle(1500)
        val a = ctl.get()
        // bỏ màn hình chào (hiệu ứng mờ dần không chạy hết trong môi trường thử)
        try {
            var v: View? = a.findViewById(R.id.splashBg)
            while (v != null && v.parent !== a.window.decorView) v = v.parent as? View
            if (v != null) (a.window.decorView as android.view.ViewGroup).removeView(v)
        } catch (e: Throwable) { }
        idle(300)
        val tabs = a.findViewById<TabLayout>(R.id.tabMain)
        val panes = listOf(R.id.paneClock, R.id.paneCal, R.id.paneWeather, R.id.paneWidget, R.id.paneSettings)
        val names = listOf("1-dong-ho", "2-lich", "3-thoi-tiet", "4-widget", "5-cai-dat")
        for (i in 0 until 5) {
            try {
                tabs.getTabAt(i)?.select(); idle(800)
                if (i == 1) { try { a.findViewById<View>(R.id.tvModeMonth).performClick(); idle(500) } catch (e: Throwable) { } }
                val root = a.window.decorView
                root.measure(View.MeasureSpec.makeMeasureSpec(root.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(root.height, View.MeasureSpec.EXACTLY))
                shot(root, "$prefix-${names[i]}")
                val sv = a.findViewById<View>(panes[i])
                val scroll = (sv as? ScrollView) ?: (if (i == 1) a.findViewById<ScrollView>(R.id.scrollMonth) else if (i == 2) a.findViewById<ScrollView>(R.id.scrollWeather) else null)
                if (scroll != null) { scroll.scrollTo(0, (scroll.height * 0.8).toInt()); idle(300); shot(root, "$prefix-${names[i]}-b") }
                if (i == 1) {   // tháng Tết: bấm tháng sau 2 lần (12/2026 -> 2/2027)
                    scroll?.scrollTo(0, 0)
                    repeat(2) { a.findViewById<View>(R.id.btnNext).performClick(); idle(300) }
                    shot(root, "$prefix-${names[i]}-tet")
                }
            } catch (e: Throwable) { File(out, "$prefix-${names[i]}-loi.txt").writeText(e.stackTraceToString()) }
        }
        ctl.pause().stop().destroy()
    }

    @Test fun chup() {
        val style = System.getenv("KIEU_KINH")?.toIntOrNull()
        run("kieu-" + (style ?: "macdinh"), style)
    }
}
