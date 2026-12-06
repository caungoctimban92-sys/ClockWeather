package com.example.clockweather

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.Bundle
import android.widget.RemoteViews
import java.util.Calendar

/**
 * Widget "Lịch Tháng Kính": thẻ kính lỏng trong suốt, tự đổi bố cục theo kích thước:
 *  - rộng (≥ 250dp): ô ngày hôm nay bên trái + lịch tháng bên phải
 *  - vừa (≥ 160dp):   chỉ lịch tháng
 *  - nhỏ:             chỉ ô ngày hôm nay
 * Mũi tên ‹ › chuyển tháng, chạm tiêu đề tháng để về tháng hiện tại, chạm chỗ khác mở app.
 */
class MonthWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) push(ctx, mgr, id)
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle) = push(ctx, mgr, id)

    override fun onDeleted(ctx: Context, ids: IntArray) {
        val e = Prefs.sp(ctx).edit(); for (id in ids) e.remove("mw_off_$id"); e.apply()
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        when (intent.action) {
            ACT_PREV, ACT_NEXT, ACT_TODAY -> if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val k = "mw_off_$id"
                val off = when (intent.action) { ACT_PREV -> Prefs.i(ctx, k, 0) - 1; ACT_NEXT -> Prefs.i(ctx, k, 0) + 1; else -> 0 }
                Prefs.sp(ctx).edit().putInt(k, off).apply()
                push(ctx, AppWidgetManager.getInstance(ctx), id)
            }
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_BOOT_COMPLETED -> {
                // sang ngày mới: các widget đang xem tháng khác tự quay về tháng hiện tại
                val mgr = AppWidgetManager.getInstance(ctx)
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, MonthWidget::class.java))
                val e = Prefs.sp(ctx).edit(); for (i in ids) e.remove("mw_off_$i"); e.apply()
                updateAll(ctx)
            }
        }
    }

    companion object {
        private const val ACT_PREV = "com.example.clockweather.MW_PREV"
        private const val ACT_NEXT = "com.example.clockweather.MW_NEXT"
        private const val ACT_TODAY = "com.example.clockweather.MW_TODAY"

        const val MODE_FULL = 0
        const val MODE_MONTH = 1
        const val MODE_DAY = 2

        // tỷ lệ bố cục — phải khớp với layout widget_month_*.xml
        const val LEFT_FRAC = 0.36f     // phần ô ngày ở chế độ rộng (layout_weight 36/64)
        const val HEAD_FRAC = 0.17f     // dải tiêu đề tháng (layout_weight 17/83)

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            for (id in mgr.getAppWidgetIds(ComponentName(ctx, MonthWidget::class.java))) push(ctx, mgr, id)
        }

        private fun push(ctx: Context, mgr: AppWidgetManager, id: Int) {
            try { mgr.updateAppWidget(id, build(ctx, mgr, id)); return } catch (e: Throwable) { }
            // dự phòng: nếu gói ảnh quá lớn với máy này thì gửi một ảnh duy nhất theo kích thước báo về
            try {
                val o = mgr.getAppWidgetOptions(id)
                val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320).coerceAtLeast(100)
                val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 170).coerceAtLeast(90)
                mgr.updateAppWidget(id, views(ctx, w, h, Prefs.i(ctx, "mw_off_$id", 0), id))
            } catch (e: Throwable) { }
        }

        fun modeFor(wDp: Int, hDp: Int) = when {
            // ngưỡng theo ô lưới màn hình chính: 4 cột ≈ 250–330dp, 3 cột ≈ 180–250dp, 2 cột < 180dp; 2 hàng ≈ 100–150dp
            wDp >= 250 && hDp >= 100 -> MODE_FULL
            wDp >= 180 && hDp >= 100 -> MODE_MONTH
            else -> MODE_DAY
        }

        fun build(ctx: Context, mgr: AppWidgetManager, id: Int): RemoteViews {
            val o = mgr.getAppWidgetOptions(id)
            val off = Prefs.i(ctx, "mw_off_$id", 0)
            // Android 12+: launcher báo đúng từng kích thước thật (dọc/ngang) → mỗi kích thước một ảnh đúng tỷ lệ,
            // hệ thống tự chọn bản khớp khung widget. Tránh lỗi ảnh bị phóng/cắt khi launcher báo kích thước lệch.
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                val sizes = try {
                    @Suppress("DEPRECATION") o.getParcelableArrayList<android.util.SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                } catch (e: Throwable) { null }
                if (!sizes.isNullOrEmpty()) {
                    val map = LinkedHashMap<android.util.SizeF, RemoteViews>()
                    for (sz in sizes.distinctBy { it.width.toInt() / 4 to it.height.toInt() / 4 }.take(2)) {
                        val w = sz.width.toInt().coerceAtLeast(100); val h = sz.height.toInt().coerceAtLeast(90)
                        map[sz] = views(ctx, w, h, off, id)
                    }
                    return RemoteViews(map)
                }
            }
            val land = ctx.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            val w = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320).coerceAtLeast(100)
            val h = o.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 170).coerceAtLeast(90)
            return views(ctx, w, h, off, id)
        }

        /** RemoteViews cho kích thước (dp) và độ lệch tháng; id < 0 = bản xem trước trong app (không gắn nút). */
        fun views(ctx: Context, wDp: Int, hDp: Int, offset: Int, id: Int = -1): RemoteViews {
            val mode = modeFor(wDp, hDp)
            val layout = when (mode) { MODE_FULL -> R.layout.widget_month_full; MODE_MONTH -> R.layout.widget_month_grid; else -> R.layout.widget_month_day }
            val rv = RemoteViews(ctx.packageName, layout)
            rv.setImageViewBitmap(R.id.mwImg, render(ctx, wDp, hDp, offset, mode))
            if (id >= 0) {
                val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                fun act(a: String, rq: Int) = PendingIntent.getBroadcast(ctx, id * 10 + rq,
                    Intent(ctx, MonthWidget::class.java).setAction(a).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                rv.setOnClickPendingIntent(R.id.mwOpen, open)
                if (mode != MODE_DAY) {
                    rv.setOnClickPendingIntent(R.id.mwGrid, open)
                    rv.setOnClickPendingIntent(R.id.mwPrev, act(ACT_PREV, 1))
                    rv.setOnClickPendingIntent(R.id.mwNext, act(ACT_NEXT, 2))
                    rv.setOnClickPendingIntent(R.id.mwTitle, act(ACT_TODAY, 3))
                }
            }
            return rv
        }

        // ---------------- vẽ ----------------
        private val WD = arrayOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")
        private val DOW = arrayOf("CHỦ NHẬT", "THỨ HAI", "THỨ BA", "THỨ TƯ", "THỨ NĂM", "THỨ SÁU", "THỨ BẢY")
        private val RED = Color.rgb(255, 107, 107)
        private val YEL = Color.rgb(255, 213, 79)
        private val CYAN = Color.rgb(79, 195, 247)

        /** Ảnh widget (px) — giới hạn kích thước ảnh để không vượt bộ nhớ cho phép của widget. */
        fun render(ctx: Context, wDp: Int, hDp: Int, offset: Int, mode: Int = modeFor(wDp, hDp)): Bitmap {
            var dens = ctx.resources.displayMetrics.density
            val maxPx = 340_000f
            if (wDp * hDp * dens * dens > maxPx) dens = kotlin.math.sqrt(maxPx / (wDp * hDp))
            val W = (wDp * dens).toInt().coerceAtLeast(1); val H = (hDp * dens).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val d = dens
            val pad = 10f * d
            val outer = RectF(pad * 0.25f, pad * 0.25f, W - pad * 0.25f, H - pad * 0.25f)
            glass(c, outer, 22f * d, d, strong = true, frosted = mode == MODE_DAY)

            val today = Calendar.getInstance()
            when (mode) {
                MODE_DAY -> dayPanel(c, RectF(outer.left + pad * 0.6f, outer.top + pad * 0.6f, outer.right - pad * 0.6f, outer.bottom - pad * 0.6f), today, d, compact = true)
                MODE_MONTH -> month(ctx, c, RectF(outer.left + pad * 0.5f, outer.top, outer.right - pad * 0.5f, outer.bottom - pad * 0.4f), H.toFloat(), today, offset, d)
                else -> {
                    val lx = W * LEFT_FRAC
                    dayPanel(c, RectF(outer.left + pad, outer.top + pad, lx - pad * 0.3f, outer.bottom - pad), today, d, compact = false)
                    month(ctx, c, RectF(lx + pad * 0.2f, outer.top, outer.right - pad * 0.5f, outer.bottom - pad * 0.4f), H.toFloat(), today, offset, d)
                }
            }
            return bmp
        }

        private fun lin(x0: Float, y0: Float, x1: Float, y1: Float, cols: IntArray, pos: FloatArray) =
            LinearGradient(x0, y0, x1, y1, cols, pos, Shader.TileMode.CLAMP)

        /** Tấm kính lỏng trong suốt: thân mờ nhẹ, vệt sáng trên, dải dày kính quanh mép, viền sáng cong (sáng trên-trái). */
        private fun glass(c: Canvas, r: RectF, rad: Float, d: Float, strong: Boolean, frosted: Boolean = !strong) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val path = Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }
            if (frosted) {
                // kính mờ (ô ngày hôm nay): thân mờ nhẹ + vệt sáng mặt trên
                p.shader = lin(0f, r.top, 0f, r.bottom, intArrayOf(0x30FFFFFF, 0x18FFFFFF, 0x1CFFFFFF), floatArrayOf(0f, .5f, 1f))
                c.drawPath(path, p)
            }
            // khung ngoài: thân kính trong suốt 100%, chỉ giữ cạnh kính
            c.save(); c.clipPath(path)
            if (frosted) {
                p.shader = lin(0f, r.top, 0f, r.top + r.height() * 0.4f, intArrayOf(0x26FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 1f))
                c.drawRect(r.left, r.top, r.right, r.top + r.height() * 0.4f, p)
            }
            // độ dày kính
            p.style = Paint.Style.STROKE; p.strokeWidth = (if (strong) 8f else 5f) * d
            p.shader = lin(r.left, r.top, r.right, r.bottom, intArrayOf(0x40FFFFFF, 0x0AFFFFFF, 0x00FFFFFF, 0x1FFFFFFF), floatArrayOf(0f, .4f, .65f, 1f))
            c.drawRoundRect(r, rad, rad, p)
            c.restore()
            // viền sáng mảnh
            p.strokeWidth = (if (strong) 1.4f else 1.1f) * d
            p.shader = lin(r.left, r.top, r.right, r.bottom, intArrayOf(0xF2FFFFFF.toInt(), 0x66FFFFFF, 0x40FFFFFF, 0xB3FFFFFF.toInt()), floatArrayOf(0f, .4f, .65f, 1f))
            c.drawRoundRect(RectF(r.left + 0.7f, r.top + 0.7f, r.right - 0.7f, r.bottom - 0.7f), rad, rad, p)
            // điểm loá góc trên-trái
            p.shader = null; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = 2f * d; p.color = 0xE6FFFFFF.toInt()
            c.drawArc(RectF(r.left + d, r.top + d, r.left + d + rad * 2, r.top + d + rad * 2), 195f, 60f, false, p)
        }

        private fun tp(size: Float, color: Int, bold: Boolean, d: Float, align: Paint.Align = Paint.Align.CENTER) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color; textAlign = align
            typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
            setShadowLayer(2.5f * d, 0f, 1f * d, 0x99000000.toInt())
        }

        /** Vẽ chữ căn giữa dọc tại y, tự thu nhỏ nếu rộng quá maxW. */
        private fun txt(c: Canvas, s: String, x: Float, y: Float, p: Paint, maxW: Float) {
            while (p.measureText(s) > maxW && p.textSize > 6f) p.textSize -= 0.5f
            val fm = p.fontMetrics
            c.drawText(s, x, y - (fm.ascent + fm.descent) / 2f, p)
        }

        /** Ô ngày hôm nay (thứ, số ngày, tháng năm, âm lịch, năm, ngày can chi). */
        private fun dayPanel(c: Canvas, r: RectF, cal: Calendar, d: Float, compact: Boolean) {
            if (!compact) glass(c, r, 18f * d, d, strong = false)
            val dd = cal.get(Calendar.DAY_OF_MONTH); val mm = cal.get(Calendar.MONTH) + 1; val yy = cal.get(Calendar.YEAR)
            val l = LunarCalendar.convert(dd, mm, yy)
            val info = DayInfo.of(dd, mm, yy, l)
            val cx = r.centerX(); val w = r.width() - 12f * d
            val u = minOf(r.height() / 160f, r.width() / 100f) * 1f  // đơn vị co giãn theo ô
            val lines = if (compact) floatArrayOf(.14f, .40f, .66f, .80f, .92f) else floatArrayOf(.17f, .38f, .555f, .695f, .77f)

            // nhãn thứ dạng viên thuốc xanh
            val dow = DOW[cal.get(Calendar.DAY_OF_WEEK) - 1]
            val pp = tp(10.5f * u, Color.WHITE, true, d)
            while (pp.measureText(dow) > w * 0.8f && pp.textSize > 6f) pp.textSize -= 0.5f
            val pw = pp.measureText(dow) + 18f * u; val ph = pp.textSize * 1.9f
            val py = r.top + r.height() * lines[0]
            val pill = RectF(cx - pw / 2, py - ph / 2, cx + pw / 2, py + ph / 2)
            val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = lin(0f, pill.top, 0f, pill.bottom, intArrayOf(0xF0508CFF.toInt(), 0xF02F5FE0.toInt()), floatArrayOf(0f, 1f)) }
            c.drawRoundRect(pill, ph / 2, ph / 2, bp)
            bp.shader = null; bp.style = Paint.Style.STROKE; bp.strokeWidth = 1.2f * d; bp.color = 0xCCBFD8FF.toInt()
            c.drawRoundRect(pill, ph / 2, ph / 2, bp)
            txt(c, dow, cx, py, pp, w)

            // số ngày lớn
            txt(c, "$dd", cx, r.top + r.height() * lines[1], tp(if (compact) 46f * u else 50f * u, Color.WHITE, true, d), w)
            txt(c, "Tháng $mm · $yy", cx, r.top + r.height() * lines[2], tp(10.5f * u, 0xF2FFFFFF.toInt(), true, d), w)

            if (compact) {
                txt(c, "Âm lịch: ${l.day}/${l.month}", cx, r.top + r.height() * lines[3], tp(10f * u, CYAN, true, d), w)
                txt(c, "Năm ${LunarCalendar.canChi(l.year)}", cx, r.top + r.height() * lines[4], tp(9.5f * u, 0xCCFFFFFF.toInt(), false, d), w)
                return
            }
            // vạch chia
            val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x40FFFFFF; strokeWidth = 1f * d }
            val ly = r.top + r.height() * 0.625f
            c.drawLine(cx - w * 0.35f, ly, cx + w * 0.35f, ly, lp)
            txt(c, "ÂM LỊCH", cx, r.top + r.height() * lines[3], tp(8.5f * u, 0xB3FFFFFF.toInt(), false, d), w)
            txt(c, "${l.day}/${l.month}" + if (l.leap) "N" else "", cx, r.top + r.height() * 0.785f, tp(19f * u, CYAN, true, d), w)
            txt(c, "Năm ${LunarCalendar.canChi(l.year)}", cx, r.top + r.height() * 0.875f, tp(9f * u, 0xF2FFFFFF.toInt(), false, d), w)
            txt(c, "Ngày ${info.dayCanChi}", cx, r.top + r.height() * 0.94f, tp(8.5f * u, 0xB3FFFFFF.toInt(), false, d), w)
        }

        /** Lịch tháng: tiêu đề + nút ‹ ›, hàng thứ, lưới ngày (số ngày + âm lịch nhỏ, hôm nay viên xanh, ngày lễ chấm vàng). */
        private fun month(ctx: Context, c: Canvas, r: RectF, H: Float, today: Calendar, offset: Int, d: Float) {
            val view = (today.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, offset) }
            val vy = view.get(Calendar.YEAR); val vm = view.get(Calendar.MONTH)
            val headB = H * HEAD_FRAC
            val u = minOf(r.width() / 250f, H / 170f)

            // tiêu đề + nút tròn kính
            val hy = (r.top + headB) / 2f + 2f * d
            val br = minOf(headB * 0.36f, 13f * u)
            val bx1 = r.left + br + 4f * d; val bx2 = r.right - br - 4f * d
            val bp = Paint(Paint.ANTI_ALIAS_FLAG)
            for (bx in floatArrayOf(bx1, bx2)) {
                bp.style = Paint.Style.FILL; bp.shader = lin(0f, hy - br, 0f, hy + br, intArrayOf(0x40FFFFFF, 0x1AFFFFFF), floatArrayOf(0f, 1f))
                c.drawCircle(bx, hy, br, bp)
                bp.shader = null; bp.style = Paint.Style.STROKE; bp.strokeWidth = 1f * d; bp.color = 0x80FFFFFF.toInt()
                c.drawCircle(bx, hy, br, bp)
            }
            val ap = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f * d; color = Color.WHITE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
            val a = br * 0.35f
            c.drawPath(Path().apply { moveTo(bx1 + a * 0.5f, hy - a); lineTo(bx1 - a * 0.5f, hy); lineTo(bx1 + a * 0.5f, hy + a) }, ap)
            c.drawPath(Path().apply { moveTo(bx2 - a * 0.5f, hy - a); lineTo(bx2 + a * 0.5f, hy); lineTo(bx2 - a * 0.5f, hy + a) }, ap)
            txt(c, "Tháng ${vm + 1} · $vy", r.centerX(), hy, tp(15f * u, Color.WHITE, true, d), r.width() - br * 4.6f)

            // hàng thứ
            val gTop = headB + 2f * d
            val wdH = (r.bottom - gTop) * 0.11f
            val colW = r.width() / 7f
            for (i in 0 until 7) txt(c, WD[i], r.left + colW * (i + 0.5f), gTop + wdH / 2f, tp(8.5f * u, if (i == 6) RED else 0xB3FFFFFF.toInt(), true, d), colW)

            // lưới
            val first = (view.get(Calendar.DAY_OF_WEEK) + 5) % 7   // T2 = 0
            val days = view.getActualMaximum(Calendar.DAY_OF_MONTH)
            val rows = (first + days + 6) / 7
            val gridT = gTop + wdH; val rowH = (r.bottom - gridT) / rows
            val prev = (view.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
            val prevDays = prev.getActualMaximum(Calendar.DAY_OF_MONTH)
            val mine = try { MyEvents.byDay(ctx, vy, vm) } catch (e: Throwable) { emptyMap() }
            val numSize = minOf(rowH * 0.40f, colW * 0.42f, 15f * u)
            val subSize = numSize * 0.55f
            val isThisMonth = today.get(Calendar.YEAR) == vy && today.get(Calendar.MONTH) == vm
            val td = today.get(Calendar.DAY_OF_MONTH)

            for (cell in 0 until rows * 7) {
                val col = cell % 7; val row = cell / 7
                val cx = r.left + colW * (col + 0.5f); val cy = gridT + rowH * (row + 0.5f)
                val inMonth = cell >= first && cell < first + days
                val (dd, mm, yy) = when {
                    inMonth -> Triple(cell - first + 1, vm + 1, vy)
                    cell < first -> Triple(prevDays - (first - cell - 1), prev.get(Calendar.MONTH) + 1, prev.get(Calendar.YEAR))
                    else -> { val n = (view.clone() as Calendar).apply { add(Calendar.MONTH, 1) }; Triple(cell - first - days + 1, n.get(Calendar.MONTH) + 1, n.get(Calendar.YEAR)) }
                }
                val l = LunarCalendar.convert(dd, mm, yy)
                val isToday = inMonth && isThisMonth && dd == td
                if (isToday) {
                    val pw = minOf(colW * 0.78f, numSize * 2.3f); val ph = rowH * 0.92f
                    val pr = RectF(cx - pw / 2, cy - ph / 2, cx + pw / 2, cy + ph / 2)
                    val pp = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = lin(0f, pr.top, 0f, pr.bottom, intArrayOf(0xF0508CFF.toInt(), 0xF02F5FE0.toInt()), floatArrayOf(0f, 1f)) }
                    c.drawRoundRect(pr, pw * 0.42f, pw * 0.42f, pp)
                    pp.shader = null; pp.style = Paint.Style.STROKE; pp.strokeWidth = 1.4f * d; pp.color = 0xDDBFD8FF.toInt()
                    c.drawRoundRect(pr, pw * 0.42f, pw * 0.42f, pp)
                }
                val col0 = when {
                    !inMonth -> 0x59FFFFFF
                    isToday -> Color.WHITE
                    col == 6 -> RED
                    else -> Color.WHITE
                }
                txt(c, "$dd", cx, cy - rowH * 0.11f, tp(numSize, col0, true, d), colW)
                val special = l.day == 1 || l.day == 15
                val sub = if (l.day == 1) "${l.day}/${l.month}" else "${l.day}"
                val subCol = when { !inMonth -> 0x40FFFFFF; isToday -> 0xE6FFFFFF.toInt(); special -> YEL; else -> 0x99FFFFFF.toInt() }
                txt(c, sub, cx, cy + rowH * 0.24f, tp(subSize, subCol, special && inMonth, d), colW)
                // chấm vàng: ngày lễ hoặc sự kiện của bạn
                if (inMonth) {
                    val hasMark = (mine[dd]?.isNotEmpty() == true) || Holidays.list(dd, mm, yy, l).isNotEmpty()
                    if (hasMark && !isToday) {
                        val dp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = YEL }
                        val tw = tp(numSize, Color.WHITE, true, d).measureText("$dd")
                        c.drawCircle(cx + tw / 2f + 2.5f * d, cy - rowH * 0.11f - numSize * 0.42f, 2.3f * d, dp)
                    }
                }
            }
        }
    }
}
