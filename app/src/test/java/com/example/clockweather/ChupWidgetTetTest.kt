package com.example.clockweather

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.widget.FrameLayout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Chụp widget Đồng Hồ Tết ở 5 cỡ (chỉ dùng cho nhánh xem trước, không vào bản phát hành). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-420dpi")
class ChupWidgetTetTest {
    private val out = File(System.getProperty("user.dir"), "build/shots").apply { mkdirs() }
    private fun save(b: Bitmap, name: String) = File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun mau(ctx: android.content.Context, dai: Boolean) = if (!dai) TetWidget.Data(
        "21:17", "CN, 20 tháng 12", "12/11 ÂL", "Nam Sơn", "Hà Nội", "12°", R.drawable.ic_w_partly, "Có mây", "Thấp 11° · Cao 13°", "5%", "AQI 153",
        listOf(arrayOf("T2", "14", "6"), arrayOf("T3", "15", "7"), arrayOf("T4", "16", "8"), arrayOf("T5", "17", "9"), arrayOf("T6", "18", "10"), arrayOf("T7", "19", "11"), arrayOf("CN", "20", "12")), 6,
        listOf("Ngày thành lập QĐND Việt Nam" to "T3 22/12", "Đêm Giáng sinh" to "T5 24/12", "Giáng sinh" to "T6 25/12", "Tết Dương lịch" to "T6 1/1"),
        listOf(TetWidget.Fc("Nay", R.drawable.ic_w_partly, "11–13°", "5%"), TetWidget.Fc("T2", R.drawable.ic_w_partly, "9–17°", "5%"),
            TetWidget.Fc("T3", R.drawable.ic_w_rain, "9–20°", "5%"), TetWidget.Fc("T4", R.drawable.ic_w_rain, "14–22°", "5%")))
    else TetWidget.Data(
        "23:59", "T7, 28 tháng 11", "29/12 ÂL", "Tân Thuận Đông", "Hồ Chí Minh", "38°", R.drawable.ic_w_rain_heavy, "Mưa rào to", "Thấp 26° · Cao 38°", "100%", "AQI 312",
        listOf(arrayOf("T2", "25", "27"), arrayOf("T3", "26", "28"), arrayOf("T4", "27", "29"), arrayOf("T5", "28", "30"), arrayOf("T6", "29", "1/12"), arrayOf("T7", "30", "2"), arrayOf("CN", "31", "3")), 3,
        listOf("Giỗ Tổ Hùng Vương (10/3 Âm lịch)" to "CN 26/4", "Ngày Giải phóng miền Nam, thống nhất đất nước" to "T5 30/4", "Ngày Quốc tế Lao động" to "T6 1/5", "Ngày sinh Chủ tịch Hồ Chí Minh" to "T3 19/5"),
        List(4) { TetWidget.Fc(if (it == 0) "Nay" else "T${it + 1}", R.drawable.ic_w_rain, "28–38°", "100%") })

    @Test fun chup() {
        val ctx = RuntimeEnvironment.getApplication()
        val ten = arrayOf("4x2", "4x3", "4x4", "4x5", "4x6")
        for (l in 0..4) {
            try {
                save(TetWidget.render(ctx, l, mau(ctx, false), true), "anh-${ten[l]}")
                save(TetWidget.render(ctx, l, mau(ctx, true), true), "chu-dai-${ten[l]}")
                save(TetWidget.render(ctx, l, TetWidget.data(ctx), true), "that-${ten[l]}")
            } catch (e: Throwable) { File(out, "loi-${ten[l]}.txt").writeText(e.stackTraceToString()) }
            // widget thật: dựng RemoteViews trong ô 4 cột (rộng 380dp) cao theo số hàng, nền tối để thấy giờ TextClock
            try {
                val rows = l + 2
                val d = ctx.resources.displayMetrics.density
                val w = (380 * d).toInt(); val h = (rows * 100 * d).toInt()
                val host = FrameLayout(ctx)
                val v = TetWidget.views(ctx, l).apply(ctx, host)
                host.addView(v, FrameLayout.LayoutParams(w, h))
                host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                host.layout(0, 0, w, h)
                val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val cv = Canvas(b); cv.drawColor(Color.rgb(246, 228, 205)); host.draw(cv)
                save(b, "widget-${ten[l]}")
                val tc = host.findViewById<android.widget.TextView>(R.id.tetTime)
                val bg = host.findViewById<View>(R.id.tetBg)
                File(out, "gio-${ten[l]}.txt").writeText("text='${tc.text}' size=${tc.textSize} box=${tc.left},${tc.top},${tc.width}x${tc.height} vis=${tc.visibility} bg=${bg.width}x${bg.height}")
                tc.text = "21:17"; tc.measure(View.MeasureSpec.makeMeasureSpec(tc.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(tc.height, View.MeasureSpec.EXACTLY)); tc.layout(tc.left, tc.top, tc.right, tc.bottom)
                val b2 = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val cv2 = Canvas(b2); cv2.drawColor(Color.rgb(246, 228, 205)); host.draw(cv2)
                save(b2, "widget-gio-${ten[l]}")
            } catch (e: Throwable) { File(out, "loi-widget-${ten[l]}.txt").writeText(e.stackTraceToString()) }
        }
        File(out, "chon-bo-cuc.txt").writeText((2..6).joinToString("\n") { r -> "4x$r (380x${r * 100}dp) -> ${ten[TetWidget.layoutFor(380, r * 100)]}" })
    }
}
