package com.example.clockweather

import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Thử widget Đồng Hồ Tết ở nhiều kích thước ô (chỉ dùng cho nhánh xem trước, không vào bản phát hành). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w330dp-h900dp-xxhdpi")
class ChupWidgetTetTest {
    private val out = File(System.getProperty("user.dir"), "build/shots").apply { mkdirs() }
    private val log = StringBuilder()
    private val rvMap = HashMap<android.widget.RemoteViews, Map<SizeF, android.widget.RemoteViews>>()
    private fun build(ctx: android.content.Context, o: Bundle, d: TetWidget.Data): android.widget.RemoteViews {
        val m = TetWidget.viewMap(ctx, o, d); val rv = TetWidget.viewsFor(ctx, o, d); rvMap[rv] = m; return rv
    }
    private fun save(b: Bitmap, name: String) = File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    // Ô thật đo trên video máy vivo X Fold3 (màn ngoài, 4 cột): rộng ~330dp, cao 150/240/330/419/509 dp cho 2..6 hàng
    private val coverW = 330f
    private val coverH = floatArrayOf(150f, 240f, 330f, 419f, 509f)
    // màn trong (giả định): ô rộng hơn, hàng cao hơn
    private val innerW = 420f
    private val innerH = floatArrayOf(190f, 300f, 410f, 520f, 630f)

    private fun opts(rows: Int, withList: Boolean): Bundle = Bundle().apply {
        val cw = coverW; val ch = coverH[rows - 2]; val iw = innerW; val ih = innerH[rows - 2]
        // kiểu báo của máy gập: MIN lấy nhỏ nhất, MAX lấy lớn nhất trên 2 màn hình
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, minOf(cw, iw).toInt()); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, maxOf(cw, iw).toInt())
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, minOf(ch, ih).toInt()); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, maxOf(ch, ih).toInt())
        if (withList) putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(cw, ch), SizeF(iw, ih)))
    }

    /** Dựng widget như launcher: cho RemoteViews tự chọn bản theo ô thật rồi vẽ ra ảnh. */
    private fun shotAt(ctx: android.content.Context, rv: android.widget.RemoteViews, wDp: Float, hDp: Float, name: String): Bitmap {
        val dn = ctx.resources.displayMetrics.density
        val w = (wDp * dn).toInt(); val h = (hDp * dn).toInt()
        val host = FrameLayout(ctx)
        // launcher chọn bản theo ô thật: bản lớn nhất vừa ô; không bản nào vừa thì bản nhỏ nhất (giống RemoteViews của Android)
        val m = mapOf<SizeF, android.widget.RemoteViews>() + (rvMap[rv] ?: emptyMap())
        val pick = if (m.isEmpty()) rv else (m.filterKeys { it.width <= wDp && it.height <= hDp }.maxByOrNull { it.key.width * it.key.height }
            ?: m.minByOrNull { it.key.width * it.key.height }!!).value
        val v = pick.apply(ctx, host)
        host.addView(v, FrameLayout.LayoutParams(w, h))
        host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        host.layout(0, 0, w, h)
        host.findViewById<android.widget.TextView>(R.id.tetTime)?.let { tc ->
            tc.text = "00:03"; tc.measure(View.MeasureSpec.makeMeasureSpec(tc.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(tc.height, View.MeasureSpec.EXACTLY)); tc.layout(tc.left, tc.top, tc.right, tc.bottom)
        }
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b); cv.drawColor(Color.rgb(20, 60, 90)); host.draw(cv)
        // khung ô launcher (viền trắng) để thấy widget lấp đầy ô tới đâu
        cv.drawRect(1f, 1f, w - 2f, h - 2f, Paint().apply { style = Paint.Style.STROKE; strokeWidth = 3f; color = Color.WHITE })
        save(b, name)
        // đo khung đỏ chiếm bao nhiêu bề ngang ô
        var x0 = w; var x1 = -1
        val y = h / 2
        for (x in 0 until w) { val p = b.getPixel(x, y); if (Color.red(p) > 170 && Color.green(p) < 90 && Color.blue(p) < 90) { if (x < x0) x0 = x; x1 = x } }
        val red = if (x1 > x0) (x1 - x0) * 100 / w else 0
        log.append("$name: ô ${wDp.toInt()}x${hDp.toInt()}dp, khung đỏ rộng $red% ô\n")
        return b
    }

    @Test fun chonBoCuc() {
        val ctx = RuntimeEnvironment.getApplication()
        val n = TetWidget.NAMES
        for (rows in 2..6) {
            val want = rows - 2
            // màn ngoài và màn trong, có danh sách kích thước (Android 12+)
            val o = opts(rows, true)
            val ss = TetWidget.sizes(o)
            log.append("4x$rows: máy báo $ss -> ${ss.map { n[TetWidget.layoutFor(it.first, it.second)] }}")
            // cách cũ của bản 2.26 (MIN_WIDTH x MAX_HEIGHT)
            val old = TetWidget.layoutFor(o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT))
            log.append("   | cách cũ 2.26: ${n[old]}\n")
            assertEquals("màn ngoài 4x$rows", want, TetWidget.layoutFor(coverW, coverH[rows - 2]))
            assertEquals("màn trong 4x$rows", want, TetWidget.layoutFor(innerW, innerH[rows - 2]))
        }
        // máy thường (không gập), ô vuông vức hơn / dẹt hơn
        for ((w, hs) in listOf(360f to floatArrayOf(170f, 260f, 350f, 450f, 540f), 300f to floatArrayOf(120f, 200f, 280f, 360f, 440f), 400f to floatArrayOf(190f, 300f, 400f, 500f, 600f))) {
            log.append("máy rộng ${w.toInt()}dp: " + hs.joinToString { "${it.toInt()}->${n[TetWidget.layoutFor(w, it)]}" } + "\n")
            for (i in 0..4) assertEquals("máy ${w}dp hàng ${i + 2}", i, TetWidget.layoutFor(w, hs[i]))
        }
        // máy 1 màn hình thường: launcher báo kích thước dọc + ngang (Android 12+), hoặc chỉ MIN/MAX (máy cũ)
        val ctx2 = ctx
        val d = TetWidget.data(ctx2)
        val phones = listOf("Samsung/Pixel ~360dp" to (360f to floatArrayOf(170f, 260f, 350f, 450f, 540f)),
            "máy nhỏ ~300dp" to (300f to floatArrayOf(120f, 200f, 280f, 360f, 440f)),
            "máy to ~400dp" to (400f to floatArrayOf(190f, 300f, 400f, 500f, 600f)),
            "Xiaomi/Oppo ô dẹt ~380dp" to (380f to floatArrayOf(150f, 235f, 320f, 405f, 490f)))
        for ((name, ph) in phones) {
            val (w, hs) = ph
            for (i in 0..4) {
                val h = hs[i]; val lw = w * 1.9f; val lh = h * 0.62f     // khi xoay ngang: ô rộng hơn, thấp hơn
                val o = Bundle().apply {
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w.toInt()); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h.toInt())
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, lw.toInt()); putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, lh.toInt())
                }
                // máy cũ dưới Android 12: một bố cục theo MIN_WIDTH x MAX_HEIGHT
                val old = TetWidget.layoutForOptions(o)
                // ô dẹt khác thường: chấp nhận bố cục có hình gần nhất, miễn khung lấp ô ít nhất ~83% mỗi chiều
                val lech = kotlin.math.abs(kotlin.math.ln(TetWidget.imageAspect(old) / (h / w)))
                log.append("$name ${w.toInt()}x${h.toInt()}dp -> ${n[old]} (lệch hình ${(kotlin.math.exp(lech) * 100 - 100).toInt()}%)\n")
                // ô thấp hơn cả bố cục 4x2 (hoặc cao hơn cả 4x6) thì không có bố cục nào khớp hơn, chỉ ghi lại
                val ngoai = (old == 0 && h / w < TetWidget.imageAspect(0)) || (old == 4 && h / w > TetWidget.imageAspect(4))
                if (!ngoai) org.junit.Assert.assertTrue("$name hàng ${i + 2} lệch quá", lech < kotlin.math.ln(1.2))
                if (!name.contains("dẹt")) assertEquals("$name cũ hàng ${i + 2}", i, old)
                // Android 12+: có danh sách kích thước; launcher chọn bản theo ô thật lúc máy dọc
                o.putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(w, h), SizeF(lw, lh)))
                val m = TetWidget.viewMap(ctx2, o, d)
                val pick = (m.filterKeys { it.width <= w && it.height <= h }.maxByOrNull { it.key.width * it.key.height }
                    ?: m.minByOrNull { it.key.width * it.key.height }!!).value
                val want = TetWidget.views(ctx2, old, d).layoutId
                assertEquals("$name mới hàng ${i + 2}", want, pick.layoutId)
            }
            log.append("$name: 5 cỡ đều đúng (máy cũ và Android 12+)\n")
        }
        File(out, "chon-bo-cuc.txt").writeText(log.toString())
    }

    @Test fun chupTheoO() {
        val ctx = RuntimeEnvironment.getApplication()
        val d = TetWidget.data(ctx)
        for (rows in 2..6) {
            val rv = build(ctx, opts(rows, true), d)
            shotAt(ctx, rv, coverW, coverH[rows - 2], "ngoai-4x$rows")
            shotAt(ctx, rv, innerW, innerH[rows - 2], "trong-4x$rows")
            // không có danh sách kích thước (launcher cũ): vẫn phải chọn đúng nhờ 2 cách hiểu dọc / ngang
            val rv2 = build(ctx, Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, coverW.toInt()); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, coverH[rows - 2].toInt())
                putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, (coverH[rows - 2] * 1.9f).toInt()); putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, (coverW * 0.5f).toInt())
            }, d)
            shotAt(ctx, rv2, coverW, coverH[rows - 2], "khong-ds-4x$rows")
        }
        File(out, "lap-day.txt").writeText(log.toString())
    }
}
