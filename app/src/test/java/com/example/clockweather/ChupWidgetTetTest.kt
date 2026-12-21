package com.example.clockweather

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Thử widget Đồng Hồ Tết (chỉ dùng cho nhánh xem trước, không vào bản phát hành). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w384dp-h854dp-xxhdpi")
class ChupWidgetTetTest {
    private val out = File(System.getProperty("user.dir"), "build/shots").apply { mkdirs() }
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val dn get() = ctx.resources.displayMetrics.density
    private fun save(b: Bitmap, name: String) = File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun sample(long: Boolean): TetWidget.Data {
        val days = listOf(arrayOf("T2", "14", "6"), arrayOf("T3", "15", "7"), arrayOf("T4", "16", "8"), arrayOf("T5", "17", "9"),
            arrayOf("T6", "18", "10"), arrayOf("T7", "19", "11"), arrayOf("CN", "20", "1/11"))
        val hol = listOf("Ngày thành lập Quân đội nhân dân Việt Nam" to "T3 22/12", "Đêm Giáng sinh" to "T5 24/12",
            "Lễ Giáng sinh" to "T6 25/12", "Tết Dương lịch" to "T6 1/1")
        val fc = listOf(TetWidget.Fc("Nay", R.drawable.ic_w_partly, "11–17°", "5%"), TetWidget.Fc("T2", R.drawable.ic_w_sun, "9–17°", "5%"),
            TetWidget.Fc("T3", R.drawable.ic_w_cloud, "9–20°", "5%"), TetWidget.Fc("T4", R.drawable.ic_w_rain, "14–20°", "56%"))
        return if (!long) TetWidget.Data("18:57", "CN, 20 tháng 12", "CN, 20/12", "1/11 ÂL", "Nam Sơn", "Hà Nội", "13°", R.drawable.ic_w_partly,
            "Ít mây", "Thấp 11° · Cao 17°", "11–17°", "5%", "AQI 98", days, 6, hol, fc)
        else TetWidget.Data("18:57", "T4, 28 tháng 12", "T4, 28/12", "29/11 ÂL", "Hoàng Văn Thụ", "Thừa Thiên Huế", "-10°", R.drawable.ic_w_thunder,
            "Mưa rào kèm giông rất to", "Thấp -12° · Cao -10°", "-12–-10°", "100%", "AQI 312", days, 2, hol,
            fc.map { TetWidget.Fc(it.label, it.icon, "-12–-10°", "100%") })
    }

    /** Cách màn hình chính Android 12+ chọn bản: bản vừa ô và gần kích thước ô nhất; không bản nào vừa thì bản nhỏ nhất. */
    private fun hostPick(m: Map<SizeF, RemoteViews>, w: Float, h: Float): Pair<Int, RemoteViews> {
        val keys = m.keys.toList()
        val fit = keys.filter { it.width <= w && it.height <= h }
        val k = if (fit.isEmpty()) keys.minByOrNull { it.width * it.height }!!
        else fit.minByOrNull { (it.width - w) * (it.width - w) + (it.height - h) * (it.height - h) }!!
        return keys.indexOf(k) to m.getValue(k)
    }

    private fun build(rv: RemoteViews, wDp: Float, hDp: Float): FrameLayout {
        val w = (wDp * dn).toInt(); val h = (hDp * dn).toInt()
        val host = FrameLayout(ctx)
        val v = rv.apply(ctx, host)
        host.addView(v, FrameLayout.LayoutParams(w, h))
        v.findViewById<TextView>(R.id.tetTime)?.text = "18:57"
        host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        host.layout(0, 0, w, h)
        return host
    }

    private fun shot(host: FrameLayout, name: String, frame: Boolean = true) {
        val b = Bitmap.createBitmap(host.width, host.height, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b); host.draw(cv) // nền trong suốt: góc bo tròn để lộ hình nền khi ghép
        save(b, name)
    }

    private fun rectOf(root: View, v: View): Rect {
        var x = 0; var y = 0; var c: View? = v
        while (c != null && c !== root) { x += c.left; y += c.top; c = c.parent as? View }
        return Rect(x, y, x + v.width, y + v.height)
    }

    private fun shown(v: View): Boolean { var c: View? = v; while (c != null) { if (c.visibility != View.VISIBLE) return false; c = c.parent as? View }; return true }

    private fun walk(v: View, f: (View) -> Unit) { f(v); if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), f) }

    /** Kiểm tra một bản ở một kích thước: chữ không bị cắt, không tràn khỏi thẻ, hoa/lì xì không đè chữ. */
    private fun check(host: FrameLayout, tag: String, errs: MutableList<String>) {
        val root = host.getChildAt(0)
        // chữ phải nằm trong vùng nội dung (trong lề), không lấn ra lề trang trí hay mép thẻ
        val inner = root.findViewById<View>(R.id.tetContent)?.let { Rect(it.paddingLeft - 1, it.paddingTop - 1, root.width - it.paddingRight + 1, root.height - it.paddingBottom + 1) }
            ?: Rect(0, 0, root.width, root.height)
        val texts = ArrayList<Pair<TextView, Rect>>(); val decos = ArrayList<Rect>()
        val decoIds = setOf(R.id.tetDeco1, R.id.tetDecoTL, R.id.tetDecoFret, R.id.tetDecoScroll, R.id.tetDecoBL, R.id.tetDecoQue, R.id.tetDecoQueMai)
        walk(root) { v ->
            if (!shown(v)) return@walk
            if (v is TextView && !v.text.isNullOrEmpty()) texts.add(v to rectOf(root, v))
            if (v is ImageView && v.id in decoIds && v.width > 0 && v.height > 0) decos.add(rectOf(root, v))
        }
        for ((tv, r) in texts) {
            val name = try { ctx.resources.getResourceEntryName(tv.id) } catch (e: Throwable) { "?" } + " \"" + tv.text + "\""
            if (!inner.contains(r)) errs.add("$tag: $name tràn ra ngoài thẻ $r")
            val lay = tv.layout
            if (lay == null || tv.height <= 0) { errs.add("$tag: $name không có chỗ"); continue }
            val needH = lay.height + tv.compoundPaddingTop + tv.compoundPaddingBottom
            if (tv.height + 1 < needH) errs.add("$tag: $name bị cắt chiều cao (${tv.height} < $needH)")
            val canEllipsize = tv.id in setOf(R.id.tetPlace, R.id.tetDesc, R.id.tetE0a, R.id.tetE1a, R.id.tetE2a, R.id.tetE3a)
            val ell = lay.lineCount > 0 && lay.getEllipsisCount(0) > 0
            val wide = (0 until lay.lineCount).maxOf { lay.getLineWidth(it) } > tv.width - tv.compoundPaddingLeft - tv.compoundPaddingRight + 1
            if (!canEllipsize && (ell || wide || lay.lineCount > 1)) errs.add("$tag: $name bị cắt bề ngang")
        }
        for (i in texts.indices) for (j in i + 1 until texts.size) {
            val a = texts[i].second; val b = texts[j].second
            if (Rect.intersects(a, b) && !a.contains(b) && !b.contains(a)) errs.add("$tag: chữ chồng nhau ${texts[i].first.text} / ${texts[j].first.text}")
        }
        for (d in decos) for ((tv, r) in texts) if (Rect.intersects(d, r)) errs.add("$tag: hình trang trí đè chữ \"${tv.text}\"")
    }

    /** Mỗi nấc, ở đúng chiều cao tối thiểu của nó, với nhiều bề rộng máy và chữ dài nhất: không cắt chữ, không đè. */
    @Test fun khongCatChu() {
        val errs = ArrayList<String>(); val log = StringBuilder()
        for (long in listOf(false, true)) for (wDp in listOf(280f, 300f, 330f, 360f, 412f)) for (t in 0..5) {
            val hDp = if (t == 0) 56f else TetWidget.TIER_H[t]
            val host = build(TetWidget.views(ctx, t, sample(long)), wDp, hDp)
            val tag = "${TetWidget.NAMES[t]} ${wDp.toInt()}x${hDp.toInt()}dp${if (long) " chữ dài" else ""}"
            val before = errs.size
            check(host, tag, errs)
            if (errs.size > before || (wDp == 280f || wDp == 330f)) shot(host, "kiem-tra-${if (long) "dai-" else ""}${TetWidget.NAMES[t].replace(' ', '-')}-${wDp.toInt()}")
            // chiều cao nội dung thật của nấc (để biết còn dư bao nhiêu)
            val root = host.getChildAt(0) as ViewGroup
            val col = (root.findViewById<View>(R.id.tetContent) ?: root.getChildAt(root.childCount - 1)) as ViewGroup
            var used = col.paddingTop + col.paddingBottom
            for (i in 0 until col.childCount) { val c = col.getChildAt(i); if (c.visibility == View.VISIBLE && (c.layoutParams as android.widget.LinearLayout.LayoutParams).weight == 0f) used += c.height + (c.layoutParams as ViewGroup.MarginLayoutParams).topMargin }
            if (wDp == 330f && t > 0) log.append("$tag: nội dung cao ${(used / dn).toInt()} dp trên ${hDp.toInt()} dp\n")
        }
        File(out, "kiem-tra.txt").writeText(log.toString() + "\nLỖI (${errs.size}):\n" + errs.joinToString("\n"))
        assertEquals(errs.joinToString("\n"), 0, errs.size)
    }

    /** Đúng số đo trên video máy của Thuong (ô rộng ~330dp, cao 0,455/0,728/1,0/1,27/1,545 lần bề rộng) + máy phổ biến. */
    @Test fun chonNac() {
        val m = TetWidget.viewMap(ctx, sample(false))
        assertTrue("tối đa 16 bản", m.size <= 16)
        val asp = floatArrayOf(0.455f, 0.728f, 1.0f, 1.27f, 1.545f)
        val log = StringBuilder()
        for (i in 0..4) {
            val w = 330f; val h = w * asp[i]
            val (t, rv) = hostPick(m, w, h)
            log.append("vivo 4x${i + 2} (${w.toInt()}x${h.toInt()} dp) -> ${TetWidget.NAMES[t]}\n")
            assertEquals("vivo 4x${i + 2}", i + 1, t)
            shot(build(rv, w, h), "vivo-4x${i + 2}")
        }
        val (t1, rv1) = hostPick(m, 330f, 72f)
        log.append("1 hàng (330x72 dp) -> ${TetWidget.NAMES[t1]}\n"); assertEquals(0, t1)
        shot(build(rv1, 330f, 72f), "vivo-1-hang")
        // máy 1 màn hình phổ biến: rộng 360dp, hàng cao 80-120dp
        for (rowH in listOf(80f, 95f, 110f, 120f)) for (rows in 1..6) {
            val h = rows * rowH - 8f
            log.append("máy hàng cao ${rowH.toInt()}dp, $rows hàng (${h.toInt()} dp) -> ${TetWidget.NAMES[hostPick(m, 360f, h).first]}\n")
        }
        File(out, "chon-nac.txt").writeText(log.toString())
    }

    /** Kéo giãn liên tục từ thấp lên cao như trên video: chụp từng bước 10dp để xem tầng hiện/ẩn. */
    @Test fun keoGian() {
        val m = TetWidget.viewMap(ctx, sample(false))
        val frames = ArrayList<Bitmap>()
        var h = 60f
        while (h <= 520f) {
            val host = build(hostPick(m, 330f, h).second, 330f, h)
            val b = Bitmap.createBitmap(host.width, host.height, Bitmap.Config.ARGB_8888)
            Canvas(b).apply { host.draw(this) }
            frames.add(b); h += 40f
        }
        // ghép thành một tấm
        val W = frames.sumOf { it.width / 2 + 10 }; val H = frames.maxOf { it.height } / 2 + 10
        val sheet = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val cv = Canvas(sheet); cv.drawColor(Color.WHITE); var x = 0
        for (f in frames) { cv.drawBitmap(Bitmap.createScaledBitmap(f, f.width / 2, f.height / 2, true), x.toFloat(), 5f, null); x += f.width / 2 + 10 }
        save(sheet, "keo-gian-330")
    }
}
