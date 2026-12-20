package com.example.clockweather

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Bundle
import android.widget.RemoteViews
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Widget "Đồng Hồ Tết": khung đỏ viền vàng theo 5 ảnh mẫu của Thuong, kéo giãn 4x2 → 4x6 thì thêm/bớt nội dung.
 *  4x2, 4x3: vị trí, giờ, thứ ngày, âm lịch, thời tiết, mưa, AQI (khung kem viền đôi)
 *  4x4: thêm dải 7 ngày trong tuần + ngày lễ sắp tới; 4x5: thêm dự báo 4 ngày (dải ngày liền một tấm); 4x6: đầy đủ, rộng rãi.
 * Ảnh nền vẽ bằng Canvas (toạ độ đo trên ảnh mẫu 640 px ngang), giờ:phút chạy bằng TextClock đặt đúng chỗ trong layout.
 * Ảnh co vừa ô thật mà không méo (WidgetFit), nên launcher báo kích thước sai cũng không bị cắt.
 */
class TetWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) push(ctx, mgr, id)
        kick(ctx)
    }

    override fun onEnabled(ctx: Context) { kick(ctx) }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, o: Bundle) {
        // dùng đúng bộ kích thước mới launcher vừa gửi (đọc lại từ hệ thống có máy còn trả số cũ)
        try { mgr.updateAppWidget(id, viewsFor(ctx, o, data(ctx))) } catch (e: Throwable) { }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_BOOT_COMPLETED -> updateAll(ctx)
        }
    }

    /** Nhờ ClockWidget hẹn giờ làm mới thời tiết 30 phút một lần (nó tự cập nhật lại mọi widget, kể cả widget này). */
    private fun kick(ctx: Context) {
        try { ctx.sendBroadcast(Intent(ctx, ClockWidget::class.java).setAction(ClockWidget.ACTION_REFRESH)) } catch (e: Throwable) { }
    }

    /** Số liệu đã chuẩn bị sẵn để vẽ. */
    class Data(
        val time: String, val date: String, val lunar: String, val ward: String, val prov: String,
        val temp: String, val icon: Int, val desc: String, val hilo: String, val rain: String, val aqi: String?,
        val days: List<Array<String>>, val today: Int, val hol: List<Pair<String, String>>,
        val fc: List<Fc>
    )
    class Fc(val label: String, val icon: Int, val t: String, val pr: String)

    companion object {
        // ---------------- bố cục: khung (toạ độ ảnh mẫu) và tỷ lệ ----------------
        val NAMES = arrayOf("4x2", "4x3", "4x4", "4x5", "4x6")
        const val L42 = 0; const val L43 = 1; const val L44 = 2; const val L45 = 3; const val L46 = 4
        private val FRAMES = arrayOf(
            floatArrayOf(45f, 150f, 598f, 385f), floatArrayOf(40f, 144f, 600f, 528f), floatArrayOf(50f, 143f, 588f, 676f),
            floatArrayOf(47f, 144f, 591f, 821f), floatArrayOf(47f, 145f, 591f, 966f))
        private val LAYOUTS = intArrayOf(R.layout.widget_tet_42, R.layout.widget_tet_43, R.layout.widget_tet_44, R.layout.widget_tet_45, R.layout.widget_tet_46)
        private const val FW = 544f
        private const val M = 34f
        private const val OUT_W = 960

        /** Tỷ lệ cao/rộng của cả ảnh widget (khung đỏ + lề cho hoa tràn ra) ở từng cỡ. */
        fun imageAspect(l: Int): Float { val f = FRAMES[l]; return ((f[3] - f[1]) * FW / (f[2] - f[0]) + 2 * M) / (FW + 2 * M) }

        /**
         * Ngưỡng tỷ lệ cao/rộng của ô để chuyển bố cục 4x2 → 4x3 → 4x4 → 4x5 → 4x6. Ô 4 cột trên điện thoại thường:
         * mỗi hàng thêm khoảng 0,27 lần bề rộng (2 hàng ≈ 0,46, 3 ≈ 0,73, 4 ≈ 1,0, 5 ≈ 1,27, 6 ≈ 1,55); ngưỡng đặt giữa các nấc.
         */
        val STEPS = floatArrayOf(0f, 0.595f, 0.865f, 1.135f, 1.41f)

        fun layoutFor(wDp: Float, hDp: Float): Int {
            if (wDp <= 0f || hDp <= 0f) return L44
            val r = hDp / wDp
            var l = 0
            for (i in 1..4) if (r >= STEPS[i]) l = i
            return l
        }
        fun layoutFor(wDp: Int, hDp: Int): Int = layoutFor(wDp.toFloat(), hDp.toFloat())

        /**
         * Các kích thước ô (dp) launcher báo về cho widget này. Android 12+: danh sách kích thước thật trên từng màn hình
         * (máy gập có 2: màn ngoài và màn trong). Nếu không có danh sách thì dùng 2 cách hiểu dọc / ngang của MIN/MAX.
         * Lỗi bản 2.26: lấy MIN_WIDTH × MAX_HEIGHT trộn kích thước của 2 màn hình máy gập (rộng màn ngoài, cao màn trong)
         * nên tỷ lệ bị cao hơn thật, widget luôn hiện bố cục to hơn một nấc và bị thu nhỏ, hở hai bên.
         */
        fun sizes(o: Bundle?): List<Pair<Float, Float>> {
            val out = ArrayList<Pair<Float, Float>>()
            if (o == null) return out
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                try {
                    @Suppress("DEPRECATION")
                    val l = o.getParcelableArrayList<android.util.SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                    if (l != null) for (z in l) if (z.width > 0f && z.height > 0f) out.add(z.width to z.height)
                } catch (e: Throwable) { }
            }
            if (out.isEmpty()) {
                val minW = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0); val maxW = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
                val minH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0); val maxH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
                if (minW > 0 && maxH > 0) out.add(minW.toFloat() to maxH.toFloat())      // máy để dọc
                if (maxW > 0 && minH > 0) out.add(maxW.toFloat() to minH.toFloat())      // máy để ngang
            }
            return out.distinct()
        }

        /**
         * Android 12+: đủ 5 bố cục, mỗi bố cục gắn một kích thước "ngưỡng" (rộng ~ bề rộng ô máy báo, cao = rộng × ngưỡng).
         * Màn hình chính tự lấy kích thước THẬT của ô, chọn bản vừa ô và gần nhất, tức bố cục cao nhất mà ô cao đủ.
         * Chỉ tin bề rộng máy báo; chiều cao máy báo có máy (vivo) tính cả phần tên dưới widget nên cao hơn thật,
         * làm bản 2.26 và 2.27 hiện bố cục to hơn một nấc.
         */
        fun viewMap(ctx: Context, o: Bundle?, d: Data): Map<android.util.SizeF, RemoteViews> {
            val widths = sizes(o).map { it.first }.filter { it > 0f }.distinctBy { (it / 8).roundToInt() }.sorted().take(3)
            val ws = if (widths.isEmpty()) listOf(320f) else widths
            val outW = outWidth(ctx)
            val byLayout = HashMap<Int, RemoteViews>()
            val map = LinkedHashMap<android.util.SizeF, RemoteViews>()
            for (w in ws) for (l in 0..4) {
                val key = android.util.SizeF(w * 0.9f, max(1f, w * STEPS[l]))
                map[key] = byLayout.getOrPut(l) { views(ctx, l, d, outW) }
            }
            return map
        }

        /** Bề rộng ảnh (px) sao cho đủ 5 bố cục vẫn nằm trong giới hạn bộ nhớ ảnh widget của máy (≈1,5 màn hình). */
        fun outWidth(ctx: Context): Int {
            val dm = ctx.resources.displayMetrics
            val screen = dm.widthPixels.toLong() * dm.heightPixels
            var sumAspect = 0f; for (l in 0..4) sumAspect += imageAspect(l)
            val fit = kotlin.math.sqrt(1.5 * screen / sumAspect).toFloat() * 0.8f
            return fit.roundToInt().coerceIn(420, 900)
        }

        /** Máy cũ (dưới Android 12) chỉ nhận 1 bố cục: lấy kích thước ô đầu tiên (dọc). */
        fun layoutForOptions(o: Bundle?): Int = sizes(o).firstOrNull()?.let { layoutFor(it.first, it.second) } ?: L44

        fun ids(ctx: Context): IntArray = try {
            AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, TetWidget::class.java))
        } catch (e: Throwable) { IntArray(0) }

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = ids(ctx)
            if (ids.isEmpty()) return
            val d = data(ctx)
            for (id in ids) push(ctx, mgr, id, d)
        }

        private fun push(ctx: Context, mgr: AppWidgetManager, id: Int, d: Data? = null) {
            try { mgr.updateAppWidget(id, viewsFor(ctx, mgr.getAppWidgetOptions(id), d ?: data(ctx))) } catch (e: Throwable) { }
        }

        /**
         * Android 12+: gửi kèm bố cục cho từng kích thước ô launcher báo về; chính launcher chọn bản khớp với ô thật
         * của màn hình đang hiện (máy gập: màn ngoài, màn trong). Máy cũ: một bố cục.
         */
        fun viewsFor(ctx: Context, o: Bundle?, d: Data): RemoteViews {
            val ss = sizes(o)
            // ghi lại kích thước máy báo để hiện trong app (giúp dò lỗi trên từng máy)
            try {
                val txt = ss.joinToString("  ·  ") { (w, h) -> "${w.roundToInt()}×${h.roundToInt()} dp → ${NAMES[layoutFor(w, h)]}" }
                if (txt.isNotEmpty()) Prefs.sp(ctx).edit().putString("tet_sizes", txt).apply()
            } catch (e: Throwable) { }
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                try { return RemoteViews(viewMap(ctx, o, d)) } catch (e: Throwable) { }
            }
            return views(ctx, layoutForOptions(o), d)
        }

        fun views(ctx: Context, layout: Int, d: Data = data(ctx), outW: Int = OUT_W): RemoteViews {
            val rv = RemoteViews(ctx.packageName, LAYOUTS[layout])
            rv.setImageViewBitmap(R.id.tetBg, WidgetFit.big(render(ctx, layout, d, withTime = false, outW = outW)))
            val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            rv.setOnClickPendingIntent(R.id.tetRoot, open)
            ClockWidget.bindClock(ctx, rv, R.id.tetTime)
            val refresh = PendingIntent.getBroadcast(ctx, 78, Intent(ctx, ClockWidget::class.java).setAction(ClockWidget.ACTION_REFRESH),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            rv.setOnClickPendingIntent(R.id.tetRefresh, refresh)
            return rv
        }

        // ---------------- số liệu ----------------
        private val THU = arrayOf("CN", "T2", "T3", "T4", "T5", "T6", "T7")

        private fun stripPrefix(s: String, pre: List<String>): String {
            var t = s.trim()
            for (p in pre) if (t.startsWith(p, ignoreCase = true) && t.length > p.length + 1) { t = t.substring(p.length).trim(); break }
            return t
        }

        fun data(ctx: Context, now: Calendar = Calendar.getInstance()): Data {
            val d = now.get(Calendar.DAY_OF_MONTH); val m = now.get(Calendar.MONTH) + 1; val y = now.get(Calendar.YEAR)
            val dow = now.get(Calendar.DAY_OF_WEEK) - 1
            val lu = LunarCalendar.convert(d, m, y)
            val time = String.format("%02d:%02d", now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE))
            val date = "${THU[dow]}, $d tháng $m"
            val lunar = "${lu.day}/${lu.month} ÂL"

            // vị trí: "phường/xã, tỉnh/thành" (bỏ chữ Phường/Xã/Tỉnh/Thành phố cho gọn)
            val wardPre = listOf("Phường", "Xã", "Thị trấn", "Đặc khu", "Thị xã", "Quận", "Huyện")
            val provPre = listOf("Thành phố", "Tỉnh", "TP.", "TP")
            val gps = Prefs.b(ctx, "gps_coords", false)
            val prov0 = try { WeatherRepo.provinceName(ctx) } catch (e: Throwable) { "" }
            val name0 = try { WeatherRepo.city(ctx).name } catch (e: Throwable) { "" }
            val prov = stripPrefix(prov0, provPre)
            val ward = if (gps && name0.isNotBlank() && stripPrefix(name0, provPre) != prov) stripPrefix(name0, wardPre) else ""

            val w = try { WeatherRepo.cached(ctx) } catch (e: Throwable) { null }
            val temp: String; val icon: Int; val desc: String; val hilo: String
            if (w != null) {
                val (ds, ic) = WeatherRepo.desc(w.code, w.isDay, w.wind)
                temp = WeatherRepo.fmt(ctx, w.temp); icon = ic; desc = ds
                hilo = "Thấp ${WeatherRepo.fmt(ctx, w.min)} · Cao ${WeatherRepo.fmt(ctx, w.max)}"
            } else { temp = "--°"; icon = R.drawable.ic_w_partly; desc = "Chưa có dữ liệu"; hilo = "Mở app để cập nhật" }
            val fcList = try { WeatherRepo.forecast(ctx) } catch (e: Throwable) { emptyList() }
            val pop = (try { WeatherRepo.hourly(ctx).firstOrNull()?.pop } catch (e: Throwable) { null })?.takeIf { it >= 0 }
                ?: fcList.firstOrNull()?.pop?.takeIf { it >= 0 }
            val rain = if (pop != null) "$pop%" else "--%"
            val aqi = (try { WeatherRepo.aqi(ctx) } catch (e: Throwable) { null })?.let { "AQI $it" }

            // tuần hiện tại, thứ Hai → Chủ Nhật
            val start = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -((get(Calendar.DAY_OF_WEEK) + 5) % 7)) }
            val days = ArrayList<Array<String>>(); var today = 0
            for (i in 0 until 7) {
                val c = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, i) }
                val cd = c.get(Calendar.DAY_OF_MONTH); val cm = c.get(Calendar.MONTH) + 1; val cy = c.get(Calendar.YEAR)
                val l = LunarCalendar.convert(cd, cm, cy)
                days.add(arrayOf(THU[c.get(Calendar.DAY_OF_WEEK) - 1], "$cd", if (l.day == 1) "1/${l.month}" else "${l.day}"))
                if (cd == d && cm == m && cy == y) today = i
            }

            // ngày lễ sắp tới (kể cả hôm nay), tối đa 4
            val hol = ArrayList<Pair<String, String>>()
            val c = (now.clone() as Calendar)
            var k = 0
            while (hol.size < 4 && k < 400) {
                val cd = c.get(Calendar.DAY_OF_MONTH); val cm = c.get(Calendar.MONTH) + 1; val cy = c.get(Calendar.YEAR)
                for (n in Holidays.list(cd, cm, cy, LunarCalendar.convert(cd, cm, cy))) if (hol.size < 4)
                    hol.add(n to "${THU[c.get(Calendar.DAY_OF_WEEK) - 1]} $cd/$cm")
                c.add(Calendar.DAY_OF_MONTH, 1); k++
            }

            // dự báo 4 ngày: Nay, rồi các thứ tiếp theo
            val fc = ArrayList<Fc>()
            for (i in 0 until 4) {
                val dd = fcList.getOrNull(i)
                val lbl = if (i == 0) "Nay" else THU[(dow + i) % 7]
                if (dd != null) {
                    val ic = WeatherRepo.desc(dd.code, true).second
                    val lo = WeatherRepo.fmt(ctx, dd.min).removeSuffix("°"); val hi = WeatherRepo.fmt(ctx, dd.max)
                    fc.add(Fc(lbl, ic, "$lo–$hi", if (dd.pop >= 0) "${dd.pop}%" else "--%"))
                } else fc.add(Fc(lbl, R.drawable.ic_w_partly, "--", "--%"))
            }
            return Data(time, date, lunar, ward, prov, temp, icon, desc, hilo, rain, aqi, days, today, hol, fc)
        }

        // ---------------- vẽ ----------------
        private val bmpCache = HashMap<Int, Bitmap>()
        private fun art(ctx: Context, res: Int): Bitmap = synchronized(bmpCache) {
            bmpCache.getOrPut(res) {
                val b = BitmapFactory.decodeResource(ctx.resources, res, BitmapFactory.Options().apply { inScaled = false })
                trim(b)
            }
        }

        /** Cắt bỏ phần trong suốt quanh hình (icon thời tiết có lề rộng). */
        private fun trim(b: Bitmap): Bitmap {
            val w = b.width; val h = b.height
            val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
            var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
            for (y in 0 until h) for (x in 0 until w) if ((px[y * w + x] ushr 24) > 10) {
                if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
            }
            if (x1 < 0) return b
            return Bitmap.createBitmap(b, x0, y0, x1 - x0 + 1, y1 - y0 + 1)
        }

        private fun c(hex: String, a: Int = 255): Int { val v = Color.parseColor("#$hex"); return Color.argb(a, Color.red(v), Color.green(v), Color.blue(v)) }
        private fun argb(a: Int, r: Int, g: Int, b: Int) = Color.argb(a, r, g, b)

        private val CREAM_TXT = c("FCEEDA"); private val CREAM_SOFT = c("F7E0CB")
        private val DARK = c("6E1A12"); private val DARK2 = c("7C2A1D"); private val BROWN = c("8B5E4A")
        private val RED_CARD = intArrayOf(c("D83A30"), c("C9271F"), c("C4231B")); private val RED_POS = floatArrayOf(0f, 0.45f, 1f)
        private val GOLD_ROD = intArrayOf(c("B47A35"), c("E2A955"), c("FBE3A4"), c("F4C877"), c("C38A40"))
        private val CREAM_ROD = intArrayOf(c("C9965A"), c("F1DAB0"), c("FFF6E4"), c("F6E3BF"), c("D3A86C"))
        private val TILE = intArrayOf(c("FFF8EA"), c("FBEDD3"), c("F3DDB7")); private val TILE_POS = floatArrayOf(0f, 0.7f, 1f)
        private val TXT_SH = floatArrayOf(0f, 1.1f, 1.3f); private val TXT_SH_C = argb(120, 110, 12, 8)

        private fun lerp(a: Int, b: Int, t: Float): Int = Color.argb(
            (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t).roundToInt(), (Color.red(a) + (Color.red(b) - Color.red(a)) * t).roundToInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * t).roundToInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).roundToInt())

        /** Bút vẽ theo toạ độ ảnh mẫu của một cỡ. */
        private class Pen(val ctx: Context, frame: FloatArray, outW: Int = OUT_W) {
            val fx0 = frame[0]; val fy0 = frame[1]; val fx1 = frame[2]; val fy1 = frame[3]
            val sc = FW / (fx1 - fx0)
            val S = outW / (FW + 2 * M)
            val W = outW; val H = ((((fy1 - fy0) * sc) + 2 * M) * S).roundToInt()
            val bmp: Bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val cv = Canvas(bmp)
            val bold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
            val med: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            val reg: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)

            fun X(x: Float) = ((x - fx0) * sc + M) * S
            fun Y(y: Float) = ((y - fy0) * sc + M) * S
            fun L(d: Float) = d * sc * S
            fun box(x0: Float, y0: Float, x1: Float, y1: Float) = RectF(X(x0), Y(y0), X(x1), Y(y1))

            fun rr(r: RectF, rad: Float) = Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }

            fun shadow(path: Path, dx: Float, dy: Float, blur: Float, col: Int) {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; if (blur > 0.3f) maskFilter = BlurMaskFilter(L(blur) * 2f, BlurMaskFilter.Blur.NORMAL) }
                cv.save(); cv.translate(L(dx), L(dy)); cv.drawPath(path, p); cv.restore()
            }

            fun grad(r: RectF, cols: IntArray, pos: FloatArray?) = LinearGradient(0f, r.top, 0f, r.bottom, cols, pos, Shader.TileMode.CLAMP)

            /** Ô bo góc: đổ bóng, tô dải màu dọc, viền, vệt sáng mép trên. */
            fun rrect(x0: Float, y0: Float, x1: Float, y1: Float, rad: Float, cols: IntArray, pos: FloatArray? = null,
                      border: Int = 0, bw: Float = 0f, sh: FloatArray? = null, shC: Int = 0, hl: Float = 0f, hlC: Int = 0) {
                val r = box(x0, y0, x1, y1); val rd = L(rad); val path = rr(r, rd)
                if (sh != null) shadow(path, sh[0], sh[1], sh[2], shC)
                cv.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = grad(r, if (cols.size == 1) intArrayOf(cols[0], cols[0]) else cols, pos) })
                if (hl > 0f) {
                    val down = rr(RectF(r.left, r.top + L(hl), r.right, r.bottom + L(hl)), rd)
                    val band = Path(path).apply { op(down, Path.Op.DIFFERENCE) }
                    cv.drawPath(band, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = hlC })
                }
                if (border != 0) cv.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = max(1f, L(bw)); color = border })
            }

            /** Khung ống tròn: các nét đồng tâm đổi màu theo mặt cắt (ngoài → trong). */
            fun ring(x0: Float, y0: Float, x1: Float, y1: Float, rad: Float, thick: Float, cols: IntArray, sh: Boolean = false) {
                val r = box(x0, y0, x1, y1); val rd = L(rad); val t = L(thick)
                if (sh) {
                    val outer = rr(r, rd); val inner = rr(RectF(r.left + t, r.top + t, r.right - t, r.bottom - t), max(1f, rd - t))
                    outer.op(inner, Path.Op.DIFFERENCE); shadow(outer, 0f, 1.2f, 1.5f, argb(90, 90, 20, 5))
                }
                val n = max(3, t.roundToInt())
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = t / n * 1.6f }
                for (i in 0 until n) {
                    val tt = i / (n - 1f); val seg = tt * (cols.size - 1); val j = min(seg.toInt(), cols.size - 2)
                    p.color = lerp(cols[j], cols[j + 1], seg - j)
                    val o = (i + 0.5f) * t / n
                    cv.drawRoundRect(RectF(r.left + o, r.top + o, r.right - o, r.bottom - o), max(1f, rd - o), max(1f, rd - o), p)
                }
            }

            fun tpaint(w: Typeface, size: Float, col: Int, align: Paint.Align = Paint.Align.LEFT, sh: FloatArray? = TXT_SH, shC: Int = TXT_SH_C) =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = w; textSize = L(size); color = col; textAlign = align
                    if (sh != null) setShadowLayer(max(0.5f, L(sh[2]) * 2f), L(sh[0]), L(sh[1]), shC)
                }

            fun width(w: Typeface, size: Float, s: String): Float = Paint().apply { typeface = w; textSize = L(size) }.measureText(s) / (sc * S)

            /** Viết chữ; maxw (đơn vị ảnh mẫu) thì cắt bớt bằng "...". Trả về bề rộng theo đơn vị ảnh mẫu. */
            fun text(x: Float, y: Float, s: String, w: Typeface, size: Float, col: Int, align: Paint.Align = Paint.Align.LEFT,
                     maxw: Float = -1f, sh: FloatArray? = TXT_SH, shC: Int = TXT_SH_C, gradCols: IntArray? = null): Float {
                val p = tpaint(w, size, col, align, sh, shC)
                var t = s
                if (maxw > 0 && p.measureText(t) > L(maxw)) {
                    while (t.isNotEmpty() && p.measureText("$t...") > L(maxw)) t = t.dropLast(1)
                    t = t.trimEnd() + "..."
                }
                if (gradCols != null) {
                    val fm = p.fontMetrics; val by = Y(y)
                    p.shader = LinearGradient(0f, by + fm.ascent * 0.75f, 0f, by, gradCols, null, Shader.TileMode.CLAMP)
                }
                cv.drawText(t, X(x), Y(y), p)
                return p.measureText(t) / (sc * S)
            }

            /** Dán hình (hoa, lì xì, icon) theo tâm, bề rộng tính theo ảnh mẫu; có bóng đổ mềm. */
            fun paste(b: Bitmap, cx: Float, cy: Float, w: Float, flipV: Boolean = false, rot: Float = 0f, shadow: Boolean = true) {
                val pw = L(w); val ph = b.height * pw / b.width
                val m = Matrix()
                m.postScale(pw / b.width, ph / b.height)
                if (flipV) { m.postScale(1f, -1f); m.postTranslate(0f, ph) }
                m.postTranslate(-pw / 2, -ph / 2)
                if (rot != 0f) m.postRotate(-rot)   // như ảnh xem trước (PIL quay ngược chiều kim đồng hồ)
                m.postTranslate(X(cx), Y(cy))
                val pf = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                if (shadow) {
                    val off = IntArray(2)
                    val a = b.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(max(1f, 4.8f * b.width / w), BlurMaskFilter.Blur.NORMAL) }, off)
                    val ms = Matrix(m); ms.preTranslate(off[0].toFloat(), off[1].toFloat()); ms.postTranslate(L(0.6f), L(2.2f))
                    cv.drawBitmap(a, ms, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { color = argb(110, 70, 10, 5) })
                }
                cv.drawBitmap(b, m, pf)
            }

            fun fillPath(path: Path, b: RectF, c1: Int, c2: Int) {
                cv.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, b.top, 0f, b.bottom, c1, c2, Shader.TileMode.CLAMP) })
            }
        }

        // ---- hình nhỏ vẽ tay ----
        private fun moon(p: Pen, cx: Float, cy: Float, r: Float) {
            val X = p.X(cx); val Y = p.Y(cy); val R = p.L(r)
            val a = Path().apply { addOval(RectF(X - R, Y - R, X + R, Y + R), Path.Direction.CW) }
            val b = Path().apply { addOval(RectF(X - R * 0.35f, Y - R * 1.25f, X + R * 1.55f, Y + R * 0.55f), Path.Direction.CW) }
            a.op(b, Path.Op.DIFFERENCE)
            p.fillPath(a, RectF(X - R, Y - R, X + R, Y + R), c("FFD86A"), c("F2A92A"))
        }

        private fun drop(p: Pen, cx: Float, cy: Float, h: Float) {
            val X = p.X(cx); val Y = p.Y(cy); val H = p.L(h); val r = H * 0.33f
            val a = Path().apply { addOval(RectF(X - r, Y + H * 0.5f - 2 * r, X + r, Y + H * 0.5f), Path.Direction.CW) }
            val t = Path().apply {
                moveTo(X, Y - H * 0.5f); lineTo(X - r * 0.93f, Y + H * 0.5f - r * 1.25f); lineTo(X + r * 0.93f, Y + H * 0.5f - r * 1.25f); close()
            }
            a.op(t, Path.Op.UNION)
            p.fillPath(a, RectF(X - r, Y - H / 2, X + r, Y + H / 2), c("7CCBF2"), c("2F86C9"))
        }

        private fun pin(p: Pen, cx: Float, cy: Float, h: Float) {
            val X = p.X(cx); val Y = p.Y(cy); val H = p.L(h); val r = H * 0.36f
            val a = Path().apply { addOval(RectF(X - r, Y - H / 2, X + r, Y - H / 2 + 2 * r), Path.Direction.CW) }
            val t = Path().apply { moveTo(X - r * 0.92f, Y - H / 2 + r * 1.35f); lineTo(X + r * 0.92f, Y - H / 2 + r * 1.35f); lineTo(X, Y + H / 2); close() }
            a.op(t, Path.Op.UNION)
            val rr = r * 0.38f
            a.op(Path().apply { addOval(RectF(X - rr, Y - H / 2 + r - rr, X + rr, Y - H / 2 + r + rr), Path.Direction.CW) }, Path.Op.DIFFERENCE)
            p.fillPath(a, RectF(X - r, Y - H / 2, X + r, Y + H / 2), c("5CCB6A"), c("2F9A43"))
        }

        private fun refresh(p: Pen, cx: Float, cy: Float, r: Float) {
            p.rrect(cx - r, cy - r, cx + r, cy + r, r, intArrayOf(argb(52, 255, 235, 225), argb(30, 255, 225, 215)), border = argb(120, 255, 214, 200), bw = 0.9f)
            val X = p.X(cx); val Y = p.Y(cy); val R = p.L(r * 0.45f)
            val pa = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = max(2f, p.L(1.7f)); color = CREAM_TXT; strokeCap = Paint.Cap.BUTT }
            p.cv.drawArc(RectF(X - R, Y - R, X + R, Y + R), 20f, 270f, false, pa)
            val th = Math.toRadians(290.0); val px = X + R * cos(th).toFloat(); val py = Y + R * sin(th).toFloat()
            val dx = -sin(th).toFloat(); val dy = cos(th).toFloat(); val nx = -dy; val ny = dx; val t = p.L(2.9f)
            val tri = Path().apply {
                moveTo(px + dx * t * 1.1f, py + dy * t * 1.1f); lineTo(px - dx * t * 0.5f + nx * t, py - dy * t * 0.5f + ny * t)
                lineTo(px - dx * t * 0.5f - nx * t, py - dy * t * 0.5f - ny * t); close()
            }
            p.cv.drawPath(tri, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CREAM_TXT })
        }

        private fun sparkle(p: Pen, cx: Float, cy: Float, r: Float) {
            val X = p.X(cx); val Y = p.Y(cy); val R = p.L(r); val q = R * 0.22f
            val s = Path().apply {
                moveTo(X, Y - R); lineTo(X + q, Y - q); lineTo(X + R, Y); lineTo(X + q, Y + q); lineTo(X, Y + R)
                lineTo(X - q, Y + q); lineTo(X - R, Y); lineTo(X - q, Y - q); close()
            }
            p.fillPath(s, RectF(X - R, Y - R, X + R, Y + R), c("FFE9A6", 230), c("E8AE45", 230))
        }

        private fun pill(p: Pen, x0: Float, y0: Float, x1: Float, y1: Float, aqi: Boolean = false) {
            val r = (y1 - y0) / 2
            if (aqi) p.rrect(x0, y0, x1, y1, r, intArrayOf(argb(170, 238, 116, 50), argb(170, 214, 84, 30)), border = c("F4B24E", 230), bw = 1f,
                sh = floatArrayOf(0f, 1f, 1.5f), shC = argb(60, 90, 10, 5))
            else p.rrect(x0, y0, x1, y1, r, intArrayOf(argb(62, 255, 236, 226), argb(38, 255, 220, 210)), border = argb(150, 255, 214, 200), bw = 0.9f,
                sh = floatArrayOf(0f, 1f, 1.5f), shC = argb(50, 90, 10, 5), hl = 1.2f, hlC = argb(70, 255, 245, 240))
        }

        // ---- khối lớn ----
        private fun cardGlow(p: Pen, rad: Float, top: Float, bottom: Float) {
            val r = p.box(p.fx0, p.fy0, p.fx1, p.fy1)
            p.cv.save(); p.cv.clipPath(p.rr(r, p.L(rad)))
            val w = r.width(); val h = r.height()
            p.cv.drawOval(RectF(r.left + w * .1f, r.top - h * top, r.right - w * .1f, r.top + h * bottom),
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb(40, 255, 120, 90); maskFilter = BlurMaskFilter(p.L(40f) * 2f, BlurMaskFilter.Blur.NORMAL) })
            p.cv.restore()
        }

        private fun frameRod(p: Pen) {
            val r = 15f
            p.rrect(p.fx0, p.fy0, p.fx1, p.fy1, r, RED_CARD, RED_POS, sh = floatArrayOf(0f, 3f, 6f), shC = argb(110, 80, 10, 5))
            cardGlow(p, r, .05f, .55f)
            // tối nhẹ sát viền trong
            val rect = p.box(p.fx0, p.fy0, p.fx1, p.fy1)
            p.cv.save(); p.cv.clipPath(p.rr(rect, p.L(r)))
            val ins = p.L(3f)
            p.cv.drawRoundRect(RectF(rect.left + ins, rect.top + ins, rect.right - ins, rect.bottom - ins), p.L(r - 2), p.L(r - 2),
                Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = p.L(6f); color = argb(70, 110, 10, 6); maskFilter = BlurMaskFilter(p.L(5f) * 2f, BlurMaskFilter.Blur.NORMAL) })
            p.cv.restore()
            p.ring(p.fx0, p.fy0, p.fx1, p.fy1, r, 5.2f, GOLD_ROD, sh = true)
        }

        private fun frameDouble(p: Pen, inset: Float) {
            val r = 14f
            p.rrect(p.fx0, p.fy0, p.fx1, p.fy1, r, RED_CARD, RED_POS, sh = floatArrayOf(0f, 3f, 6f), shC = argb(110, 80, 10, 5))
            cardGlow(p, r, .1f, .6f)
            p.ring(p.fx0, p.fy0, p.fx1, p.fy1, r, 10.5f, CREAM_ROD, sh = true)
            p.ring(p.fx0 + inset, p.fy0 + inset, p.fx1 - inset, p.fy1 - inset, max(3f, r - inset + 2), 2.6f, GOLD_ROD)
        }

        /** Thông số phần đầu (giờ, ngày, vị trí, thời tiết) theo ảnh mẫu của từng cỡ. */
        private class Hdr(
            val tx: Float, val tb: Float, val ts: Float, val db: Float, val ds: Float, val lp: FloatArray, val ps: Float,
            val rf: FloatArray, val lb: Float, val ls: Float, val R: Float, val wb: Float, val ws: Float, val wi: Float,
            val cb: Float, val cs: Float, val hb: Float, val hs: Float, val py: FloatArray, val dy: Float = 26f
        ) {
            val timeSize get() = ts * 1.12f
            val timeBase get() = tb + dy
        }

        private val HDR = arrayOf(
            Hdr(72f, 238f, 60f, 277f, 17f, floatArrayOf(70f, 291f, 172f, 315f), 16.5f, floatArrayOf(552f, 196f, 11f), 202f, 16.5f, 569f, 259f, 47f, 62f, 290f, 17.5f, 313f, 16f, floatArrayOf(326f, 350f), dy = 22f),
            Hdr(72f, 300f, 76f, 352f, 21f, floatArrayOf(72f, 377f, 183f, 403f), 18.5f, floatArrayOf(549f, 246f, 12.5f), 253f, 18f, 568f, 327f, 57f, 72f, 372f, 20.5f, 396f, 18.5f, floatArrayOf(420f, 447f)),
            Hdr(74f, 240f, 72f, 284f, 19.5f, floatArrayOf(72f, 305f, 190f, 331f), 18f, floatArrayOf(545f, 187f, 12f), 194f, 17.5f, 565f, 264f, 55f, 70f, 305f, 20f, 329f, 18f, floatArrayOf(347f, 373f)),
            Hdr(75f, 248f, 75f, 303f, 20.5f, floatArrayOf(72f, 331f, 192f, 359f), 18.5f, floatArrayOf(545f, 193f, 12.5f), 200f, 18f, 567f, 278f, 57f, 74f, 326f, 20.5f, 351f, 18.5f, floatArrayOf(375f, 404f)),
            Hdr(75f, 253f, 75f, 310f, 20.5f, floatArrayOf(72f, 338f, 192f, 366f), 18.5f, floatArrayOf(545f, 198f, 12.5f), 205f, 18f, 567f, 286f, 57f, 74f, 333f, 20.5f, 358f, 18.5f, floatArrayOf(384f, 413f)))

        private fun header(p: Pen, g: Hdr, d: Data, withTime: Boolean) {
            val dy = g.dy
            if (withTime) p.text(g.tx, g.timeBase, d.time, p.bold, g.timeSize, CREAM_TXT, sh = floatArrayOf(0.4f, 1.6f, 1.4f), shC = argb(150, 105, 10, 6),
                gradCols = intArrayOf(c("FFF9EC"), c("FBEAD0"), c("EFD3A2")))
            p.text(g.tx - 1, g.db + dy, d.date, p.bold, g.ds, CREAM_TXT)
            val l0 = g.lp[0]; val l1 = g.lp[1] + dy; val l2 = g.lp[2]; val l3 = g.lp[3] + dy
            pill(p, l0, l1, l2, l3)
            val h = l3 - l1
            moon(p, l0 + h * 0.55f, (l1 + l3) / 2, h * 0.27f)
            p.text(l0 + h * 1.05f, (l1 + l3) / 2 + h * 0.215f, d.lunar, p.bold, g.ps, CREAM_TXT)
            // nút làm mới góc trên phải
            val rx = g.rf[0]; val rr = g.rf[2]
            refresh(p, rx, g.rf[1], rr)
            // vị trí góc trên trái: dài quá thì rút gọn phần phường/xã, luôn giữ tỉnh/thành
            val px = g.tx + g.ls * 0.32f; val x0 = g.tx + g.ls * 0.88f
            val mw = (rx - rr - 10) - x0
            var ward = d.ward
            var loc = if (ward.isNotEmpty()) "$ward, ${d.prov}" else d.prov
            while (ward.length > 1 && p.width(p.med, g.ls, loc) > mw) { ward = ward.dropLast(1).trimEnd(); loc = "$ward..., ${d.prov}" }
            if (loc.isNotEmpty()) {
                pin(p, px, g.lb - g.ls * 0.36f, g.ls * 0.95f)
                p.text(x0, g.lb, loc, p.med, g.ls, CREAM_TXT, maxw = mw)
            }
            // cụm thời tiết bên phải: hàng mưa/AQI ngang ô âm lịch, nhiệt độ ngang đỉnh giờ
            val rs = g.py[1] - l3
            val wb = g.wb - rs; val cb = g.cb - rs; val hb = g.hb - rs; val y0 = g.py[0] - rs; val y1 = g.py[1] - rs
            val R = g.R
            val wsz = g.ws * 0.78f
            p.paste(art(p.ctx, d.icon), R - g.wi / 2, wb - wsz * 0.36f, g.wi)
            p.text(R - g.wi - wsz * 0.12f, wb, d.temp, p.bold, wsz, CREAM_TXT, Paint.Align.RIGHT, sh = floatArrayOf(0.3f, 1.4f, 1.3f), shC = argb(140, 105, 10, 6),
                gradCols = intArrayOf(c("FFF9EC"), c("F2DBB2")))
            p.text(R, cb, d.desc, p.bold, g.cs, CREAM_TXT, Paint.Align.RIGHT, maxw = (R - g.tx) * 0.5f)
            p.text(R, hb, d.hilo, p.reg, g.hs, CREAM_SOFT, Paint.Align.RIGHT, maxw = (R - g.tx) * 0.5f)
            val ph = y1 - y0; val fa = g.ps
            var right = R
            if (d.aqi != null) {
                val aw = p.width(p.bold, fa, d.aqi) + ph * 1.0f
                val a0 = R - aw; pill(p, a0, y0, R, y1, aqi = true)
                p.text((a0 + R) / 2, (y0 + y1) / 2 + ph * 0.215f, d.aqi, p.bold, fa, c("FFD88A"), Paint.Align.CENTER)
                right = a0 - ph * 0.32f
            }
            val rw = p.width(p.bold, fa, d.rain) + ph * 1.55f
            val r0 = right - rw
            pill(p, r0, y0, right, y1)
            drop(p, r0 + ph * 0.58f, (y0 + y1) / 2, ph * 0.52f)
            p.text(r0 + ph * 0.98f, (y0 + y1) / 2 + ph * 0.215f, d.rain, p.bold, fa, Color.WHITE)
        }

        private fun stripTiles(p: Pen, b: FloatArray, d: Data, fs: FloatArray = floatArrayOf(17f, 28f, 15f)) {
            val r = (b[3] - b[1]) * 0.2f
            p.rrect(b[0], b[1], b[2], b[3], r, intArrayOf(c("F8DFB0"), c("EDC98E")), sh = floatArrayOf(0f, 2f, 3f), shC = argb(110, 90, 15, 5))
            p.ring(b[0], b[1], b[2], b[3], r, 2.2f, intArrayOf(c("C99246"), c("F6D69A"), c("E5B565")))
            val pp = 4.5f; val i0 = b[0] + pp; val i1 = b[1] + pp; val i2 = b[2] - pp; val i3 = b[3] - pp
            p.rrect(i0, i1, i2, i3, r - 3, intArrayOf(c("F6DDB0"), c("F9E7C6")))
            val pad = 7f; val gap = 8.6f; val n = 7
            val tw = (i2 - i0 - 2 * pad - gap * (n - 1)) / n
            val ty0 = i1 + 6.5f; val ty1 = i3 - 6.5f; val th = ty1 - ty0
            for (i in 0 until 7) {
                val x0 = i0 + pad + i * (tw + gap); val x1 = x0 + tw
                val cols: IntArray
                if (i == d.today) {
                    p.rrect(x0 - 1.5f, ty0 - 1.5f, x1 + 1.5f, ty1 + 1.5f, 11f, intArrayOf(c("D63A2F"), c("B61B14")), sh = floatArrayOf(0f, 1.6f, 2f), shC = argb(120, 90, 20, 5))
                    p.ring(x0 - 1.5f, ty0 - 1.5f, x1 + 1.5f, ty1 + 1.5f, 11f, 2.4f, intArrayOf(c("C98E42"), c("FBE0A0"), c("D9A456")))
                    cols = intArrayOf(CREAM_TXT, CREAM_TXT, CREAM_SOFT)
                } else {
                    p.rrect(x0, ty0, x1, ty1, 10f, TILE, TILE_POS, sh = floatArrayOf(0f, 1.8f, 2.2f), shC = argb(120, 120, 70, 20), hl = 1f, hlC = argb(140, 255, 255, 255))
                    cols = intArrayOf(DARK2, DARK, BROWN)
                }
                val cx = (x0 + x1) / 2; val sh: FloatArray? = null
                val dd = d.days[i]
                p.text(cx, ty0 + th * 0.30f, dd[0], p.bold, fs[0], cols[0], Paint.Align.CENTER, sh = sh)
                p.text(cx, ty0 + th * 0.665f, dd[1], p.bold, fs[1], cols[1], Paint.Align.CENTER, sh = sh)
                p.text(cx, ty0 + th * 0.905f, dd[2], p.reg, fs[2], cols[2], Paint.Align.CENTER, sh = sh, maxw = tw)
            }
        }

        private fun stripPanel(p: Pen, b: FloatArray, d: Data, fs: FloatArray = floatArrayOf(17f, 28f, 15f)) {
            val r = (b[3] - b[1]) * 0.24f
            p.rrect(b[0], b[1], b[2], b[3], r, intArrayOf(c("F6D79F"), c("E9C281")), sh = floatArrayOf(0f, 2f, 3f), shC = argb(110, 90, 15, 5))
            p.ring(b[0], b[1], b[2], b[3], r, 2.4f, intArrayOf(c("C99246"), c("F6D69A"), c("E5B565")))
            val pp = 4.2f; val i0 = b[0] + pp; val i1 = b[1] + pp; val i2 = b[2] - pp; val i3 = b[3] - pp
            p.rrect(i0, i1, i2, i3, r - 3, intArrayOf(c("FFF8EB"), c("FCEFD8"), c("F6E2C0")), floatArrayOf(0f, 0.75f, 1f), hl = 1.2f, hlC = argb(150, 255, 255, 255))
            val pad = 8f; val tw = (i2 - i0 - 2 * pad) / 7; val th = i3 - i1
            for (i in 0 until 7) {
                val x0 = i0 + pad + i * tw; val x1 = x0 + tw; val cx = (x0 + x1) / 2
                val cols: IntArray
                if (i == d.today) {
                    p.rrect(x0 + 1, i1 + 3, x1 + 1, i3 - 3, 19f, intArrayOf(c("D63A2F"), c("B61B14")), sh = floatArrayOf(0f, 1.4f, 2f), shC = argb(110, 90, 20, 5))
                    p.ring(x0 + 1, i1 + 3, x1 + 1, i3 - 3, 19f, 3f, intArrayOf(c("C98E42"), c("FBE0A0"), c("D9A456")))
                    cols = intArrayOf(CREAM_TXT, CREAM_TXT, CREAM_SOFT)
                } else cols = intArrayOf(DARK2, DARK, BROWN)
                val sh: FloatArray? = null
                val dd = d.days[i]
                p.text(cx, i1 + th * 0.30f, dd[0], p.bold, fs[0], cols[0], Paint.Align.CENTER, sh = sh)
                p.text(cx, i1 + th * 0.645f, dd[1], p.bold, fs[1], cols[1], Paint.Align.CENTER, sh = sh)
                p.text(cx, i1 + th * 0.88f, dd[2], p.reg, fs[2], cols[2], Paint.Align.CENTER, sh = sh, maxw = tw)
            }
        }

        private fun holidays(p: Pen, x0: Float, x1: Float, bases: FloatArray, fs: Float, barH: Float, d: Data) {
            for ((i, yb) in bases.withIndex()) {
                val (n, dt) = d.hol.getOrNull(i) ?: break
                p.rrect(x0, yb - fs * 0.72f - (barH - fs * 0.72f) / 2, x0 + 3.6f, yb + (barH - fs * 0.72f) / 2, 1.8f, intArrayOf(c("FDBB45"), c("F29A1E")))
                val dw = p.text(x1, yb, dt, p.reg, fs * 0.96f, CREAM_SOFT, Paint.Align.RIGHT)
                p.text(x0 + fs * 0.62f, yb, n, p.bold, fs, CREAM_TXT, maxw = (x1 - dw - fs * 0.9f) - (x0 + fs * 0.62f))
            }
        }

        private fun forecast(p: Pen, x0: Float, x1: Float, y0: Float, y1: Float, d: Data, gap: Float = 10.5f) {
            val w = (x1 - x0 - gap * 3) / 4; val h = y1 - y0
            for ((i, f) in d.fc.withIndex()) {
                val a = x0 + i * (w + gap); val b = a + w
                p.rrect(a, y0, b, y1, 14f, TILE, TILE_POS, sh = floatArrayOf(0f, 2.2f, 3f), shC = argb(120, 90, 20, 5), hl = 1.2f, hlC = argb(150, 255, 255, 255))
                val cx = (a + b) / 2
                p.text(cx, y0 + h * 0.29f, f.label, p.bold, h * 0.195f, DARK, Paint.Align.CENTER, sh = null)
                p.paste(art(p.ctx, f.icon), a + w * 0.19f, y0 + h * 0.55f, w * 0.26f, shadow = false)
                var ts = h * 0.215f
                while (ts > h * 0.14f && p.width(p.bold, ts, f.t) > w * 0.58f) ts -= 0.25f
                p.text(b - w * 0.05f, y0 + h * 0.635f, f.t, p.bold, ts, DARK, Paint.Align.RIGHT, sh = null)
                val dw = p.width(p.reg, h * 0.17f, f.pr)
                drop(p, cx - dw / 2 - 3.5f, y0 + h * 0.82f, h * 0.165f)
                p.text(cx - dw / 2 + 3.5f, y0 + h * 0.875f, f.pr, p.reg, h * 0.17f, c("6E4A3A"), sh = null)
            }
        }

        private fun lixiPair(p: Pen, cx: Float, cy: Float, w: Float) {
            val b = art(p.ctx, R.drawable.tetw_lixi)
            p.paste(b, cx + w * 0.22f, cy - w * 0.12f, w * 0.62f, rot = -14f)
            p.paste(b, cx - w * 0.18f, cy + w * 0.08f, w * 0.62f, rot = 12f)
        }

        /** Vẽ cả widget ở một cỡ. withTime = vẽ luôn giờ (bản xem trước trong app); widget thật thì giờ chạy bằng TextClock. */
        fun render(ctx: Context, layout: Int, d: Data, withTime: Boolean, outW: Int = OUT_W): Bitmap {
            val p = Pen(ctx, FRAMES[layout], outW)
            val dao = art(ctx, R.drawable.tetw_dao); val mai = art(ctx, R.drawable.tetw_mai); val lixi = art(ctx, R.drawable.tetw_lixi)
            val ong = art(ctx, R.drawable.tetw_ongbut)
            when (layout) {
                L46 -> {
                    frameRod(p); header(p, HDR[L46], d, withTime)
                    stripTiles(p, floatArrayOf(72f, 425f, 568f, 538f), d)
                    holidays(p, 72f, 567f, floatArrayOf(639f, 677f, 715f, 753f), 22.5f, 26f, d)
                    forecast(p, 72f, 567f, 842f, 938f, d)
                    p.paste(dao, 62f, 172f, 112f, flipV = true); p.paste(mai, 574f, 170f, 108f, flipV = true)
                    p.paste(dao, 66f, 935f, 112f); p.paste(mai, 570f, 935f, 108f)
                }
                L45 -> {
                    frameRod(p); header(p, HDR[L45], d, withTime)
                    stripPanel(p, floatArrayOf(72f, 415f, 568f, 527f), d)
                    holidays(p, 135f, 503f, floatArrayOf(574f, 603f, 632f, 661f), 17.5f, 20f, d)
                    lixiPair(p, 90f, 630f, 100f); p.paste(ong, 546f, 630f, 64f)
                    sparkle(p, 78f, 567f, 8f); sparkle(p, 565f, 562f, 8f)
                    forecast(p, 72f, 567f, 698f, 793f, d)
                    p.paste(dao, 62f, 170f, 112f, flipV = true); p.paste(mai, 574f, 168f, 108f, flipV = true)
                    p.paste(dao, 66f, 792f, 108f); p.paste(mai, 570f, 792f, 104f)
                }
                L44 -> {
                    frameRod(p); header(p, HDR[L44], d, withTime)
                    stripTiles(p, floatArrayOf(72f, 382f, 566f, 493f), d, floatArrayOf(16.5f, 27f, 14.5f))
                    holidays(p, 104f, 535f, floatArrayOf(538f, 571f, 604f, 637f), 19f, 22f, d)
                    p.paste(art(ctx, R.drawable.tetw_denlong), 207f, 349f, 30f)
                    p.paste(dao, 64f, 160f, 128f, flipV = true)
                    p.paste(dao, 58f, 532f, 92f, rot = -15f); p.paste(mai, 76f, 580f, 58f)
                    p.paste(lixi, 64f, 645f, 80f, rot = 16f); p.paste(dao, 120f, 672f, 58f, rot = 8f)
                    p.paste(lixi, 576f, 545f, 78f, rot = -20f); p.paste(ong, 572f, 636f, 84f)
                }
                L43 -> {
                    frameDouble(p, 17f); header(p, HDR[L43], d, withTime)
                    p.paste(dao, 78f, 180f, 132f, flipV = true)
                    lixiPair(p, 490f, 176f, 132f); p.paste(mai, 565f, 188f, 124f, flipV = true)
                    p.paste(dao, 80f, 492f, 124f); p.paste(lixi, 142f, 490f, 64f, rot = -12f)
                    p.paste(mai, 530f, 503f, 98f); p.paste(ong, 578f, 488f, 64f)
                    sparkle(p, 177f, 175f, 4.5f); sparkle(p, 437f, 196f, 4f)
                }
                else -> {
                    frameDouble(p, 13f); header(p, HDR[L42], d, withTime)
                    p.paste(dao, 80f, 172f, 118f, flipV = true)
                    p.paste(mai, 565f, 166f, 104f, flipV = true); p.paste(lixi, 600f, 206f, 58f, rot = -14f)
                    p.paste(lixi, 40f, 316f, 50f, rot = 14f); p.paste(dao, 74f, 362f, 98f)
                    p.paste(mai, 545f, 370f, 84f); p.paste(ong, 591f, 350f, 60f)
                }
            }
            return p.bmp
        }

        /** Hộp TextClock (px trên ảnh nền) của từng cỡ: trái, trên, rộng, cao, tổng rộng, tổng cao — dùng để kiểm layout. */
        fun timeBox(layout: Int): IntArray {
            val f = FRAMES[layout]; val g = HDR[layout]
            val sc = FW / (f[2] - f[0]); val S = OUT_W / (FW + 2 * M)
            fun X(x: Float) = ((x - f[0]) * sc + M) * S
            fun Y(y: Float) = ((y - f[1]) * sc + M) * S
            val size = g.timeSize * sc * S
            val H = ((((f[3] - f[1]) * sc) + 2 * M) * S).roundToInt()
            return intArrayOf(X(g.tx).roundToInt(), (Y(g.timeBase) - size * 0.928f).roundToInt(), (size * 3.1f).roundToInt(), (size * 1.172f).roundToInt(), OUT_W, H)
        }
    }
}
