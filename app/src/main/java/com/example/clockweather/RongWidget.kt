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
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.widget.RemoteViews
import androidx.core.content.res.ResourcesCompat
import java.util.Calendar
import java.util.Locale

/**
 * Widget "Đồng hồ Rồng Pha Lê" (4x3, kéo giãn được, giữ tỷ lệ):
 * khung kính xanh có rồng vàng · đồng hồ kim số La Mã (AnalogClock, kim do hệ thống quay, không chạy ngầm) ·
 * thời tiết · nơi ở + ảnh danh thắng · dương lịch · âm lịch · kinh độ / vĩ độ · "Chào ngày mới".
 * Nền là ảnh vẽ sẵn rp_bg (1200 x 792, cắt từ khung thiết kế 1448 x 1086 tại 12,74 → 1430,1010).
 * Mọi toạ độ trong file này tính theo khung thiết kế 1448 x 1086 để khớp ảnh gốc.
 */
class RongWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) try { mgr.updateAppWidget(id, render(ctx)) } catch (e: Throwable) { }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> updateAll(ctx)
        }
    }

    companion object {
        private const val W = 1200; private const val H = 792
        private const val OX = 12f; private const val OY = 74f; private const val S = W / 1418f
        const val K_COORD = "rp_coord"

        private const val WHITE = 0xFFFFFFFF.toInt(); private const val SOFT = 0xFFEAF2FF.toInt()
        private val THU = arrayOf("Chủ Nhật", "Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy")

        /** Ảnh danh thắng theo tỉnh/thành (34 tỉnh sau sắp xếp 2025); không khớp thì dùng Tháp Rùa. */
        private val LANDMARKS = mapOf(
            "Hà Nội" to R.drawable.rp_lm_ha_noi,
            "Tuyên Quang" to R.drawable.rp_lm_tuyen_quang,
            "Cao Bằng" to R.drawable.rp_lm_cao_bang,
            "Lào Cai" to R.drawable.rp_lm_lao_cai,
            "Lai Châu" to R.drawable.rp_lm_lai_chau,
            "Điện Biên" to R.drawable.rp_lm_dien_bien,
            "Sơn La" to R.drawable.rp_lm_son_la,
            "Lạng Sơn" to R.drawable.rp_lm_lang_son,
            "Thái Nguyên" to R.drawable.rp_lm_thai_nguyen,
            "Phú Thọ" to R.drawable.rp_lm_phu_tho,
            "Bắc Ninh" to R.drawable.rp_lm_bac_ninh,
            "Quảng Ninh" to R.drawable.rp_lm_quang_ninh,
            "Hải Phòng" to R.drawable.rp_lm_hai_phong,
            "Hưng Yên" to R.drawable.rp_lm_hung_yen,
            "Ninh Bình" to R.drawable.rp_lm_ninh_binh,
            "Thanh Hóa" to R.drawable.rp_lm_thanh_hoa,
            "Nghệ An" to R.drawable.rp_lm_nghe_an,
            "Hà Tĩnh" to R.drawable.rp_lm_ha_tinh,
            "Quảng Trị" to R.drawable.rp_lm_quang_tri,
            "Huế" to R.drawable.rp_lm_hue,
            "Đà Nẵng" to R.drawable.rp_lm_da_nang,
            "Quảng Ngãi" to R.drawable.rp_lm_quang_ngai,
            "Gia Lai" to R.drawable.rp_lm_gia_lai,
            "Đắk Lắk" to R.drawable.rp_lm_dak_lak,
            "Khánh Hòa" to R.drawable.rp_lm_khanh_hoa,
            "Lâm Đồng" to R.drawable.rp_lm_lam_dong,
            "TP. Hồ Chí Minh" to R.drawable.rp_lm_tp_ho_chi_minh,
            "Đồng Nai" to R.drawable.rp_lm_dong_nai,
            "Tây Ninh" to R.drawable.rp_lm_tay_ninh,
            "Cần Thơ" to R.drawable.rp_lm_can_tho,
            "Vĩnh Long" to R.drawable.rp_lm_vinh_long,
            "Đồng Tháp" to R.drawable.rp_lm_dong_thap,
            "An Giang" to R.drawable.rp_lm_an_giang,
            "Cà Mau" to R.drawable.rp_lm_ca_mau
        )

        fun ids(ctx: Context): IntArray = try {
            AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, RongWidget::class.java))
        } catch (e: Throwable) { IntArray(0) }

        fun updateAll(ctx: Context) {
            val ids = ids(ctx); if (ids.isEmpty()) return
            val mgr = AppWidgetManager.getInstance(ctx); val v = render(ctx)
            for (id in ids) try { mgr.updateAppWidget(id, v) } catch (e: Throwable) { }
        }

        fun render(ctx: Context): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_rong)
            try { v.setImageViewBitmap(R.id.rpBg, WidgetFit.big(background(ctx))) } catch (e: Throwable) { }
            v.setOnClickPendingIntent(R.id.rpRoot, PendingIntent.getActivity(ctx, 84,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            return v
        }

        private fun font(ctx: Context, id: Int): Typeface =
            try { ResourcesCompat.getFont(ctx, id) ?: Typeface.DEFAULT_BOLD } catch (e: Throwable) { Typeface.DEFAULT_BOLD }

        /** Toạ độ thiết kế → điểm ảnh của bitmap. */
        private fun Canvas.design() { scale(S, S); translate(-OX, -OY) }

        fun background(ctx: Context): Bitmap {
            val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val oc = Canvas(out)
            try {
                val bg = BitmapFactory.decodeResource(ctx.resources, R.drawable.rp_bg, BitmapFactory.Options().apply { inScaled = false })
                oc.drawBitmap(bg, null, Rect(0, 0, W, H), Paint(Paint.FILTER_BITMAP_FLAG)); bg.recycle()
            } catch (e: Throwable) { }
            oc.save(); oc.design()

            val now = Calendar.getInstance()
            val dd = now.get(Calendar.DAY_OF_MONTH); val mm = now.get(Calendar.MONTH) + 1; val yy = now.get(Calendar.YEAR)
            val fBold = font(ctx, R.font.cb_inter_bold); val fSemi = font(ctx, R.font.cb_inter_semibold); val fMed = font(ctx, R.font.cb_inter_medium)
            val fBig = font(ctx, R.font.cb_montserrat_xb)

            // chữ trắng vẽ vào lớp riêng để làm quầng xanh + bóng đổ; chữ vàng (ngày âm) có lớp riêng quầng cam
            val wl = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val wc = Canvas(wl).apply { design() }
            val gl = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val gc = Canvas(gl).apply { design() }
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
            /** Vẽ 1 dòng, căn giữa theo chiều dọc tại cy; dài quá maxW thì thu nhỏ cho vừa (không bao giờ tràn). */
            fun text(c: Canvas, s: String, x: Float, cy: Float, size: Float, tf: Typeface, color: Int, align: Paint.Align, maxW: Float) {
                p.shader = null; p.typeface = tf; p.textSize = size; p.color = color; p.textAlign = align
                val w = p.measureText(s); if (w > maxW) p.textSize = size * maxW / w
                val fm = p.fontMetrics; c.drawText(s, x, cy - (fm.ascent + fm.descent) / 2f, p)
            }

            // ===== thời tiết (khung trên phải)
            val w = try { WeatherRepo.cached(ctx) } catch (e: Throwable) { null }
            if (w != null) {
                val (desc, icon) = try { WeatherRepo.desc(w.code, w.isDay, w.wind) } catch (e: Throwable) { Pair("", R.drawable.ic_w_partly) }
                try {
                    val ib = BitmapFactory.decodeResource(ctx.resources, icon, BitmapFactory.Options().apply { inScaled = false })
                    val sz = 236f; val cx = 880f; val cy = 236f
                    val k = minOf(sz / ib.width, sz / ib.height)
                    val r = RectF(cx - ib.width * k / 2, cy - ib.height * k / 2, cx + ib.width * k / 2, cy + ib.height * k / 2)
                    oc.drawBitmap(ib, null, r, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)); ib.recycle()
                } catch (e: Throwable) { }
                val unit = if (Prefs.b(ctx, "unitF", false)) "F" else "C"
                text(wc, WeatherRepo.fmt(ctx, w.temp) + unit, 1300f, 212f, 112f, fBig, 0xFFF0F6FF.toInt(), Paint.Align.RIGHT, 285f)
                text(wc, desc, 1172f, 300f, 36f, fSemi, WHITE, Paint.Align.CENTER, 290f)
                val tri = Paint(Paint.ANTI_ALIAS_FLAG)
                tri.color = 0xFFEB2828.toInt(); oc.drawPath(Path().apply { moveTo(1035f, 362f); lineTo(1061f, 362f); lineTo(1048f, 340f); close() }, tri)
                tri.color = 0xFF32AAF0.toInt(); oc.drawPath(Path().apply { moveTo(1197f, 340f); lineTo(1223f, 340f); lineTo(1210f, 362f); close() }, tri)
                text(wc, WeatherRepo.fmt(ctx, w.max) + unit, 1070f, 351f, 32f, fSemi, WHITE, Paint.Align.LEFT, 115f)
                text(wc, WeatherRepo.fmt(ctx, w.min) + unit, 1232f, 351f, 32f, fSemi, WHITE, Paint.Align.LEFT, 100f)
            } else {
                text(wc, "Đang tải thời tiết…", 1040f, 240f, 38f, fSemi, SOFT, Paint.Align.CENTER, 560f)
            }

            // ===== ảnh danh thắng của tỉnh đang ở: góc phải thanh nơi ở, nhô nhẹ lên trên như thiết kế
            try {
                val prov = WeatherRepo.cities[Prefs.i(ctx, "city", 0).coerceIn(WeatherRepo.cities.indices)].name
                val lm = BitmapFactory.decodeResource(ctx.resources, LANDMARKS[prov] ?: R.drawable.rp_lm_ha_noi, BitmapFactory.Options().apply { inScaled = false })
                val k = minOf(230f / lm.width, 124f / lm.height)
                val lw = lm.width * k; val lh = lm.height * k
                oc.drawBitmap(lm, null, RectF(1268f - lw / 2, 497f - lh, 1268f + lw / 2, 497f), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)); lm.recycle()
            } catch (e: Throwable) { }

            // ===== nơi ở (thanh giữa phải; chừa chỗ cho biểu tượng định vị và ảnh danh thắng)
            val city = try { ClockWidget.shortCity(WeatherRepo.cityName(ctx)) } catch (e: Throwable) { "" }
            if (city.isNotBlank()) {
                val maxW = 228f
                val parts = city.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                p.typeface = fBold; p.textSize = 38f
                if (parts.size < 2 || p.measureText(city) <= maxW) {
                    text(wc, ellipsize(p, city, fBold, 38f, 28f, maxW), 862f, 445f, p.textSize, fBold, WHITE, Paint.Align.LEFT, maxW)
                } else {
                    // phường/xã ở trên, tỉnh/thành ở dưới
                    val top = parts.dropLast(1).joinToString(", "); val bot = parts.last()
                    text(wc, ellipsize(p, top, fBold, 32f, 24f, maxW), 862f, 427f, p.textSize, fBold, WHITE, Paint.Align.LEFT, maxW)
                    text(wc, ellipsize(p, bot, fMed, 27f, 22f, maxW), 862f, 467f, p.textSize, fMed, SOFT, Paint.Align.LEFT, maxW)
                }
            }

            // ===== dương lịch
            text(wc, THU[now.get(Calendar.DAY_OF_WEEK) - 1], 892f, 553f, 38f, fBold, WHITE, Paint.Align.CENTER, 190f)
            text(wc, "$dd", 882f, 640f, 112f, fBig, 0xFFECF4FF.toInt(), Paint.Align.CENTER, 290f)
            text(wc, "Tháng $mm", 882f, 722f, 36f, fBold, WHITE, Paint.Align.CENTER, 290f)

            // ===== âm lịch: số ngày vàng ánh kim
            try {
                val l = LunarCalendar.convert(dd, mm, yy)
                val s = "${l.day}"
                p.typeface = fBig; p.textSize = 118f; p.textAlign = Paint.Align.CENTER
                val r = Rect(); p.getTextBounds(s, 0, s.length, r)
                val fm = p.fontMetrics; val base = 628f - (fm.ascent + fm.descent) / 2f
                p.shader = LinearGradient(0f, base + r.top, 0f, base + r.bottom, intArrayOf(0xFFFFF4A8.toInt(), 0xFFFFC850.toInt(), 0xFFE8962A.toInt()), null, Shader.TileMode.CLAMP)
                gc.drawText(s, 1222f, base, p); p.shader = null
                text(wc, "Tháng ${l.month}" + (if (l.leap) " nhuận" else ""), 1218f, 710f, 36f, fBold, WHITE, Paint.Align.CENTER, 280f)
            } catch (e: Throwable) { }

            // ===== kinh độ / vĩ độ (thanh dưới trái, dưới chữ "Việt Nam")
            if (Prefs.b(ctx, K_COORD, true)) try {
                val ct = WeatherRepo.city(ctx)
                fun deg(v: Double, pos: String, neg: String) = String.format(Locale.US, "%.1f°%s", kotlin.math.abs(v), if (v >= 0) pos else neg)
                text(wc, "Kinh độ: ${deg(ct.lon, "E", "W")}  ·  Vĩ độ: ${deg(ct.lat, "N", "S")}", 234f, 940f, 22f, fMed, SOFT, Paint.Align.LEFT, 300f)
            } catch (e: Throwable) { }

            oc.restore()
            // quầng sáng + bóng đổ, rồi dán chữ lên
            glow(oc, wl, 0xB4508CFF.toInt())
            glow(oc, gl, 0x80FFBE3C.toInt())
            oc.drawBitmap(wl, 0f, 0f, null); oc.drawBitmap(gl, 0f, 0f, null)
            wl.recycle(); gl.recycle()
            return out
        }

        /** Thu cỡ chữ từ max xuống min cho vừa maxW; vẫn dài thì cắt "…". Cỡ chữ cuối nằm trong p.textSize. */
        private fun ellipsize(p: Paint, s: String, tf: Typeface, max: Float, min: Float, maxW: Float): String {
            p.typeface = tf; p.textSize = max
            val w = p.measureText(s); if (w <= maxW) return s
            p.textSize = maxOf(min, max * maxW / w)
            var t = s
            while (p.measureText(t) > maxW && t.length > 3) t = t.dropLast(2).trimEnd(' ', ',') + "…"
            return t
        }

        private fun glow(oc: Canvas, layer: Bitmap, col: Int) {
            try {
                val off = IntArray(2)
                val g = layer.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(9f, BlurMaskFilter.Blur.NORMAL) }, off)
                oc.drawBitmap(g, off[0].toFloat(), off[1].toFloat(), Paint().apply { color = col }); g.recycle()
                val sh = layer.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(3f, BlurMaskFilter.Blur.NORMAL) }, off)
                oc.drawBitmap(sh, off[0] + 1.5f, off[1] + 3f, Paint().apply { color = 0xB4000018.toInt() }); sh.recycle()
            } catch (e: Throwable) { }
        }
    }
}
