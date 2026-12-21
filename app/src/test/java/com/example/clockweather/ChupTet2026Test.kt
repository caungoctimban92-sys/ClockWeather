package com.example.clockweather

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import com.example.clockweather.tet.TetContent
import com.example.clockweather.tet.TetLevel
import com.example.clockweather.tet.TetMock
import com.example.clockweather.tet.TetUiState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Thử widget Đồng Hồ Tết bản Glance (chỉ dùng cho nhánh xem trước, không vào bản phát hành). */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w384dp-h854dp-xxhdpi")
class ChupTet2026Test {
    private val out = File(System.getProperty("user.dir"), "build/shots").apply { mkdirs() }
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val dn get() = ctx.resources.displayMetrics.density
    private fun save(b: Bitmap, name: String) = File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** Dựng mức `level` của widget vào ô thật w x h dp, như màn hình chính làm. */
    private fun build(s: TetUiState, level: TetLevel, wDp: Float, hDp: Float): FrameLayout = runBlocking {
        val res = GlanceRemoteViews().compose(ctx, DpSize(Dp(wDp), Dp(maxOf(level.minHeightDp, 1f)))) { TetContent(s, level) }
        val w = (wDp * dn).toInt(); val h = (hDp * dn).toInt()
        val host = FrameLayout(ctx)
        val v = res.remoteViews.apply(ctx, host)
        host.addView(v, FrameLayout.LayoutParams(w, h))
        walk(v) { if (it is TextView && it.javaClass.simpleName == "TextClock") it.text = "18:57" }
        host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        host.layout(0, 0, w, h)
        host
    }

    private fun shot(host: FrameLayout, name: String) {
        val b = Bitmap.createBitmap(host.width, host.height, Bitmap.Config.ARGB_8888)
        host.draw(Canvas(b)); save(b, name)
    }

    private fun rectOf(root: View, v: View): Rect {
        var x = 0; var y = 0; var c: View? = v
        while (c != null && c !== root) { x += c.left; y += c.top; c = c.parent as? View }
        return Rect(x, y, x + v.width, y + v.height)
    }
    private fun shown(v: View): Boolean { var c: View? = v; while (c != null) { if (c.visibility != View.VISIBLE) return false; c = c.parent as? View }; return true }
    private fun walk(v: View, f: (View) -> Unit) { f(v); if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), f) }

    /** Kiểm tra: chữ không bị cắt, không tràn khỏi thẻ, không chồng nhau, ảnh trang trí không đè chữ. Trả về đáy nội dung (dp). */
    private fun check(host: FrameLayout, tag: String, errs: MutableList<String>): Int {
        val root = host.getChildAt(0)
        val inner = Rect(0, 0, root.width, root.height)
        val texts = ArrayList<Pair<TextView, Rect>>(); val decos = ArrayList<Rect>()
        var bottom = 0
        walk(root) { v ->
            if (!shown(v)) return@walk
            // nội dung bị đẩy ra ngoài (cột tràn) thì có kích thước 0: coi là bị cắt
            if (v is TextView && !v.text.isNullOrEmpty() && (v.width <= 0 || v.height <= 0)) { errs.add("$tag: \"${v.text}\" không còn chỗ (bị đẩy ra ngoài)"); return@walk }
            if (v is ImageView && v.contentDescription != null && v.contentDescription.isNotEmpty() && (v.width <= 0 || v.height <= 0)) { errs.add("$tag: ảnh \"${v.contentDescription}\" không còn chỗ"); return@walk }
            if (v.width <= 0 || v.height <= 0) return@walk
            if (v is TextView && !v.text.isNullOrEmpty()) { val r = rectOf(root, v); texts.add(v to r); bottom = maxOf(bottom, r.bottom) }
            if (v is ImageView) {
                val r = rectOf(root, v)
                if (v.contentDescription != null && v.contentDescription.isEmpty()) decos.add(r) else bottom = maxOf(bottom, r.bottom)
            }
        }
        val evNames = (TetMock.sample().events + TetMock.longest().events).flatMap { listOf(it.name) }
        for ((tv, r) in texts) {
            val name = "\"" + tv.text + "\""
            if (!inner.contains(r)) errs.add("$tag: $name tràn ra ngoài thẻ $r")
            // chữ bị cha cắt mất một phần (cha nhỏ hơn chữ)
            var p = tv.parent as? View
            while (p != null && p !== root) { val pr = rectOf(root, p); if (!pr.contains(r) && Rect.intersects(pr, r) && (p as? ViewGroup)?.clipChildren != false) { errs.add("$tag: $name bị khung cha cắt"); break }; p = p.parent as? View }
            val lay = tv.layout
            if (lay == null) { errs.add("$tag: $name không có chỗ"); continue }
            val needH = lay.height + tv.compoundPaddingTop + tv.compoundPaddingBottom
            if (tv.height + 1 < needH) errs.add("$tag: $name bị cắt chiều cao (${tv.height} < $needH)")
            // chỉ tên dài (sự kiện, mô tả thời tiết) được rút gọn bằng "…"; nhãn ngắn thì không
            val canEllipsize = tv.text.length >= 14
            val ell = lay.lineCount > 0 && lay.getEllipsisCount(0) > 0
            val wide = (0 until lay.lineCount).maxOf { lay.getLineWidth(it) } > tv.width - tv.compoundPaddingLeft - tv.compoundPaddingRight + 1
            if (!canEllipsize && (ell || wide || lay.lineCount > 1)) errs.add("$tag: $name bị cắt bề ngang")
        }
        for (i in texts.indices) for (j in i + 1 until texts.size) {
            val a = texts[i].second; val b = texts[j].second
            if (Rect.intersects(a, b) && !a.contains(b) && !b.contains(a)) errs.add("$tag: chữ chồng nhau ${texts[i].first.text} / ${texts[j].first.text}")
        }
        for (d in decos) for ((tv, r) in texts) if (Rect.intersects(d, r)) errs.add("$tag: hình trang trí đè chữ \"${tv.text}\"")
        // hình vẽ sẵn trong ảnh nền (cành đào, đèn lồng, cụm 2027, lì xì...): chữ không được nằm lên
        val lv = TetLevel.entries.firstOrNull { tag.startsWith(it.label) }
        if (lv != null) for (z in KEEP_OUT[lv].orEmpty()) {
            val zr = Rect((z[0] / 100f * root.width).toInt(), (z[1] / 100f * root.height).toInt(), (z[2] / 100f * root.width).toInt(), (z[3] / 100f * root.height).toInt())
            for ((tv, r) in texts) if (Rect.intersects(zr, r)) errs.add("$tag: chữ \"${tv.text}\" đè hình vẽ trên nền (vùng ${z.joinToString(",")})")
        }
        return (bottom / dn).toInt()
    }

    /** Vùng có hình vẽ sẵn trên từng ảnh nền (% bề rộng/cao thẻ), đo trên ảnh Thuong gửi. */
    private val KEEP_OUT: Map<TetLevel, List<FloatArray>> = mapOf(
        TetLevel.L42 to listOf(floatArrayOf(66f, 0f, 100f, 21f), floatArrayOf(91.5f, 0f, 100f, 38f)),
        TetLevel.L43 to listOf(floatArrayOf(64f, 0f, 100f, 13f), floatArrayOf(91.5f, 0f, 100f, 22f), floatArrayOf(92f, 88f, 100f, 100f)),
        TetLevel.L44 to listOf(floatArrayOf(62f, 0f, 100f, 11f), floatArrayOf(91.5f, 0f, 100f, 12.8f), floatArrayOf(0f, 57f, 46f, 100f), floatArrayOf(84.5f, 80f, 100f, 100f)),
        TetLevel.L45 to listOf(floatArrayOf(64f, 0f, 100f, 10.5f), floatArrayOf(91.5f, 0f, 100f, 12.8f), floatArrayOf(0f, 49f, 46f, 100f), floatArrayOf(76f, 88f, 100f, 100f)),
        TetLevel.L46 to listOf(floatArrayOf(65f, 0f, 100f, 9.6f), floatArrayOf(91.5f, 0f, 100f, 12.6f), floatArrayOf(5f, 36f, 95f, 64f), floatArrayOf(93f, 93f, 100f, 100f)))

    /** Mỗi mức ở đúng chiều cao tối thiểu của nó, nhiều bề rộng máy, chữ thường và chữ dài nhất. */
    @Test fun khongCatChu() {
        val errs = ArrayList<String>(); val log = StringBuilder()
        for (long in listOf(false, true)) for (wDp in listOf(280f, 300f, 330f, 360f, 412f)) for (lv in TetLevel.entries) {
            val hDp = if (lv == TetLevel.L42) 140f else lv.minHeightDp
            val host = build(if (long) TetMock.longest() else TetMock.sample(), lv, wDp, hDp)
            val tag = "${lv.label} ${wDp.toInt()}x${hDp.toInt()}dp${if (long) " chữ dài" else ""}"
            val before = errs.size
            val used = check(host, tag, errs)
            if (wDp == 330f) log.append("$tag: nội dung tới ${used} dp (+12 lề) trên ${hDp.toInt()} dp\n")
            if (errs.size > before || wDp == 280f) shot(host, "kiem-tra-${if (long) "dai-" else ""}${lv.label}-${wDp.toInt()}")
        }
        File(out, "kiem-tra.txt").writeText(log.toString() + "\nLỖI (${errs.size}):\n" + errs.joinToString("\n"))
        assertEquals(errs.joinToString("\n"), 0, errs.size)
    }

    /** Tìm chiều cao nhỏ nhất mỗi mức chứa trọn nội dung (mọi bề rộng, chữ thường và chữ dài) -> căn cứ đặt ngưỡng. */
    @Test fun timNguong() {
        val log = StringBuilder()
        for (lv in TetLevel.entries) {
            var found = -1
            var h = 100f
            while (h <= 700f && found < 0) {
                val errs = ArrayList<String>()
                for (long in listOf(false, true)) for (wDp in listOf(280f, 330f, 412f)) check(build(if (long) TetMock.longest() else TetMock.sample(), lv, wDp, h), "", errs)
                if (errs.isEmpty()) found = h.toInt() else h += 4f
            }
            log.append("${lv.label}: cần tối thiểu $found dp (ngưỡng hiện tại ${lv.minHeightDp.toInt()})\n")
            shot(build(TetMock.sample(), lv, 330f, 700f), "cao-${lv.label}")
        }
        File(out, "nguong.txt").writeText(log.toString())
    }

    /** Máy của Thuong (ô rộng ~330dp, cao 0,455/0,728/1,0/1,27/1,545 lần bề rộng): ra đúng 5 mức; chụp ảnh từng mức. */
    @Test fun chonMuc() {
        val asp = floatArrayOf(0.455f, 0.728f, 1.0f, 1.27f, 1.545f)
        val log = StringBuilder()
        for (i in 0..4) {
            val w = 330f; val h = w * asp[i]
            val lv = TetLevel.forHeight(h)
            log.append("vivo 4x${i + 2} (${w.toInt()}x${h.toInt()} dp) -> ${lv.label}\n")
            shot(build(TetMock.sample(), lv, w, h), "vivo-4x${i + 2}")
            assertEquals("vivo 4x${i + 2}", TetLevel.entries[i], lv)
        }
        for (rowH in listOf(80f, 95f, 110f, 120f)) for (rows in 2..6) {
            val h = rows * rowH - 8f
            log.append("máy hàng cao ${rowH.toInt()}dp, $rows hàng (${h.toInt()} dp) -> ${TetLevel.forHeight(h).label}\n")
        }
        File(out, "chon-muc.txt").writeText(log.toString())
    }

    /** Kéo giãn từ thấp lên cao từng bước 30dp, như video: tầng hiện/ẩn theo ngưỡng. */
    @Test fun keoGian() {
        val frames = ArrayList<Bitmap>()
        var h = 140f
        while (h <= 520f) {
            val host = build(TetMock.sample(), TetLevel.forHeight(h), 330f, h)
            val b = Bitmap.createBitmap(host.width, host.height, Bitmap.Config.ARGB_8888); host.draw(Canvas(b)); frames.add(b); h += 30f
        }
        val W = frames.sumOf { it.width / 2 + 10 }; val H = frames.maxOf { it.height } / 2 + 10
        val sheet = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val cv = Canvas(sheet); cv.drawColor(Color.rgb(30, 40, 60)); var x = 0
        for (f in frames) { cv.drawBitmap(Bitmap.createScaledBitmap(f, f.width / 2, f.height / 2, true), x.toFloat(), 5f, null); x += f.width / 2 + 10 }
        save(sheet, "keo-gian-330")
    }

    /** Ô xem trước trong tab Widget: dựng bằng context của Activity (cách cũ) và của app (cách mới), ghi lỗi nếu có. */
    @Test fun xemTruocTrongApp() {
        val log = StringBuilder()
        val st = TetMock.sample()
        val d = dn
        fun tryApply(name: String, c: android.content.Context) {
            try {
                val box = FrameLayout(c)
                val v = com.example.clockweather.tet.TetViews.build(ctx, st, TetLevel.L44).apply(c, box)
                box.addView(v, FrameLayout.LayoutParams(-1, -1))
                val w = (330 * d).toInt()
                box.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY))
                box.layout(0, 0, w, w)
                val b = Bitmap.createBitmap(w, w, Bitmap.Config.ARGB_8888); box.draw(Canvas(b)); save(b, "trong-app-$name")
                log.append("$name: OK\n")
            } catch (e: Throwable) { log.append("$name: LỖI ${e.javaClass.name}: ${e.message}\n${e.stackTrace.take(8).joinToString("\n")}\n") }
        }
        tryApply("context-app", ctx)
        try {
            val act = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).create().get()
            tryApply("context-activity", act)
        } catch (e: Throwable) { log.append("không mở được MainActivity: ${e.javaClass.name}: ${e.message}\n") }
        File(out, "trong-app.txt").writeText(log.toString())
    }
}
