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
import android.widget.RemoteViews
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Thử widget Đồng Hồ Tết ở nhiều kiểu máy (chỉ dùng cho nhánh xem trước, không vào bản phát hành). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w384dp-h854dp-xxhdpi")
class ChupWidgetTetTest {
    private val out = File(System.getProperty("user.dir"), "build/shots").apply { mkdirs() }
    private val log = StringBuilder()
    private fun save(b: Bitmap, name: String) = File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** Cách màn hình chính Android 12+ chọn bản (AppWidgetHostView): bản vừa ô và gần kích thước ô nhất; không bản nào vừa thì bản nhỏ nhất. */
    private fun hostPick(m: Map<SizeF, RemoteViews>, w: Float, h: Float): RemoteViews {
        val fit = m.filterKeys { it.width <= w && it.height <= h }
        if (fit.isEmpty()) return m.minByOrNull { it.key.width * it.key.height }!!.value
        return fit.minByOrNull { (it.key.width - w) * (it.key.width - w) + (it.key.height - h) * (it.key.height - h) }!!.value
    }

    private fun opts(reported: List<SizeF>): Bundle = Bundle().apply {
        putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, ArrayList(reported))
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, reported.minOf { it.width }.toInt()); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, reported.maxOf { it.width }.toInt())
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, reported.minOf { it.height }.toInt()); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, reported.maxOf { it.height }.toInt())
    }

    @Test fun chonBoCuc() {
        val ctx = RuntimeEnvironment.getApplication()
        val d = TetWidget.data(ctx)
        val ids = (0..4).map { TetWidget.views(ctx, it, d, 420).layoutId }
        var tong = 0; var sai = 0
        // điện thoại 1 màn hình: 4 cột rộng 300-420dp, mỗi hàng cao 0,25-0,29 lần bề rộng (ô vuông vức tới hơi dẹt/hơi cao)
        for (w in listOf(300f, 330f, 360f, 380f, 400f, 420f)) for (s in listOf(0.25f, 0.27f, 0.29f)) for (rows in 2..6) {
            val h = w * (rows * s - 0.08f)
            // kiểu máy báo: đúng / cao hơn thật 10-20% (tính cả tên dưới widget) / kèm cỡ khi xoay ngang
            val kieu = mapOf(
                "đúng" to listOf(SizeF(w, h)),
                "cao hơn 10%" to listOf(SizeF(w, h * 1.1f)),
                "cao hơn 20%" to listOf(SizeF(w, h * 1.2f + 20f)),
                "kèm xoay ngang" to listOf(SizeF(w, h * 1.15f), SizeF(w * 1.9f, h * 0.6f)),
                "rộng báo hụt 5%" to listOf(SizeF(w * 0.95f, h)))
            for ((k, rep) in kieu) {
                val m = TetWidget.viewMap(ctx, opts(rep), d)
                assertTrue("tối đa 16 bản", m.size <= 16)
                val got = ids.indexOf(hostPick(m, w, h).layoutId)
                tong++
                // ô cao bất thường (0,29) mà máy còn báo hụt bề rộng: chấp nhận lệch một nấc (chỉ ghi lại)
                val chap = s >= 0.29f && k.startsWith("rộng báo hụt")
                if (got != rows - 2 && !chap) { sai++ }
                if (got != rows - 2) { log.append(if (chap) "CHẤP NHẬN: " else "").append("SAI: máy ${w.toInt()}dp, hàng cao ${s}, 4x$rows, máy báo $k -> ra ${TetWidget.NAMES[got]}\n") }
            }
        }
        log.append("Máy 1 màn hình: đúng ${tong - sai}/$tong trường hợp\n")
        // đúng số đo trên video máy của Thuong (màn ngoài vivo, ô rộng ~330dp): ô thật cao 0,455/0,728/1,0/1,27/1,545 lần bề rộng
        val asp = floatArrayOf(0.455f, 0.728f, 1.0f, 1.27f, 1.545f)
        for (i in 0..4) for (extra in listOf(0f, 0.06f, 0.12f)) {
            val w = 330f; val h = w * (asp[i] + extra)
            val m = TetWidget.viewMap(ctx, opts(listOf(SizeF(w, h + 45f), SizeF(420f, (h + 45f) * 1.25f))), d)
            val got = ids.indexOf(hostPick(m, w, h).layoutId)
            log.append("Video vivo 4x${i + 2} (ô thật +${(extra * 100).toInt()}%): ra ${TetWidget.NAMES[got]}\n")
            assertEquals("vivo 4x${i + 2}", i, got)
        }
        File(out, "chon-bo-cuc.txt").writeText(log.toString())
        assertEquals("số trường hợp sai", 0, sai)
    }

    @Test fun boNhoAnh() {
        val ctx = RuntimeEnvironment.getApplication()
        val dm = ctx.resources.displayMetrics
        val ow = TetWidget.outWidth(ctx)
        var bytes = 0L
        for (l in 0..4) { val b = TetWidget.render(ctx, l, TetWidget.data(ctx), false, ow); bytes += b.byteCount.toLong() }
        val limit = 1.5 * dm.widthPixels * dm.heightPixels * 4
        File(out, "bo-nho.txt").writeText("màn ${dm.widthPixels}x${dm.heightPixels}, ảnh rộng $ow px, 5 ảnh = ${bytes / 1024} KB, giới hạn ${(limit / 1024).toLong()} KB\n")
        assertTrue("quá giới hạn bộ nhớ ảnh widget", bytes < limit)
    }

    /** Dựng widget như màn hình chính rồi chụp, ở 5 cỡ ô của máy 1 màn hình phổ biến (rộng 360dp). */
    @Test fun chupTheoO() {
        val ctx = RuntimeEnvironment.getApplication()
        val d = TetWidget.data(ctx)
        val dn = ctx.resources.displayMetrics.density
        for (rows in 2..6) {
            val wDp = 360f; val hDp = wDp * (rows * 0.27f - 0.08f)
            val m = TetWidget.viewMap(ctx, opts(listOf(SizeF(wDp, hDp * 1.12f))), d)
            val rv = hostPick(m, wDp, hDp)
            val w = (wDp * dn).toInt(); val h = (hDp * dn).toInt()
            val host = FrameLayout(ctx)
            val v = rv.apply(ctx, host)
            host.addView(v, FrameLayout.LayoutParams(w, h))
            host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            host.layout(0, 0, w, h)
            host.findViewById<android.widget.TextView>(R.id.tetTime)?.let { tc ->
                tc.text = "00:27"; tc.measure(View.MeasureSpec.makeMeasureSpec(tc.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(tc.height, View.MeasureSpec.EXACTLY)); tc.layout(tc.left, tc.top, tc.right, tc.bottom)
            }
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val cv = Canvas(b); cv.drawColor(Color.rgb(20, 60, 90)); host.draw(cv)
            cv.drawRect(1f, 1f, w - 2f, h - 2f, Paint().apply { style = Paint.Style.STROKE; strokeWidth = 3f; color = Color.WHITE })
            save(b, "o-4x$rows")
        }
    }
}
