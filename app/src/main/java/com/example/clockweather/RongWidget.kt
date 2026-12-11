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
 * Widget "Đồng hồ Future Luxury" (4x3, kéo giãn được, giữ tỷ lệ):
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
        const val K_TONE = "rp_tone"
        const val K_ICON = "rp_icon"            // bộ icon thời tiết: 0 = 3D, 1 = Chân thực (mặc định)
        val ICON_SETS = listOf("3D", "Chân thực")

        /** Đổi icon 3D sang icon chân thực tương ứng; trạng thái chưa có icon chân thực (dông, giông bão, gió) giữ icon 3D. */
        fun realIcon(res: Int, code: Int, isDay: Boolean): Int = when (res) {
            R.drawable.ic_w_sun -> R.drawable.rc_w_sun
            R.drawable.ic_w_partly -> R.drawable.rc_w_partly
            R.drawable.ic_w_cloud -> R.drawable.rc_w_cloud
            R.drawable.ic_w_fog -> R.drawable.rc_w_fog
            R.drawable.ic_w_rain -> if (isDay && code in 80..81) R.drawable.rc_w_shower else R.drawable.rc_w_rain
            R.drawable.ic_w_rain_heavy -> R.drawable.rc_w_rain_heavy
            R.drawable.ic_w_snow -> R.drawable.rc_w_snow
            R.drawable.ic_w_sleet -> R.drawable.rc_w_sleet
            R.drawable.ic_w_night_clear, R.drawable.ic_w_night_full -> R.drawable.rc_w_night_clear
            R.drawable.ic_w_night_partly -> R.drawable.rc_w_night_partly
            R.drawable.ic_w_night_rain -> R.drawable.rc_w_night_rain
            R.drawable.ic_w_night_snow -> R.drawable.rc_w_night_snow
            else -> res
        }

        /** Tông kính: chỉ đổi phần kính xanh của ảnh nền (giữ rồng vàng, số La Mã, hoa sen…) + màu quầng sáng của chữ. */
        data class Tone(val name: String, val hue: Int, val glow: Int, val top: Int, val bottom: Int, val label: Int)
        val TONES = listOf(
            Tone("Xanh sapphire", -1, 0xB4508CFF.toInt(), 0xFF5AA0FF.toInt(), 0xFF1A3C9A.toInt(), 0xFF7FE0FF.toInt()),
            Tone("Tím thạch anh", 138, 0xB4AA6EFF.toInt(), 0xFFB98CFF.toInt(), 0xFF4A1E9A.toInt(), 0xFFE6D2FF.toInt()),
            Tone("Đỏ ruby", 176, 0xB4FF5A6E.toInt(), 0xFFFF6E8A.toInt(), 0xFF8A1030.toInt(), 0xFFFFDCE2.toInt()),
            Tone("Xanh ngọc lục bảo", 80, 0xB43CDCAA.toInt(), 0xFF5CF0B4.toInt(), 0xFF0E7A56.toInt(), 0xFFD6FFEE.toInt()),
        )
        fun tone(ctx: Context) = Prefs.i(ctx, K_TONE, 0).let { if (it in TONES.indices) it else 0 }

        // ảnh nền đã pha màu, giữ trong bộ nhớ để lần vẽ sau không phải pha lại
        @Volatile private var bgCache: Pair<Int, Bitmap>? = null
        private fun baseBg(ctx: Context, t: Int): Bitmap {
            bgCache?.let { if (it.first == t && !it.second.isRecycled) return it.second }
            val b = BitmapFactory.decodeResource(ctx.resources, R.drawable.rp_bg, BitmapFactory.Options().apply { inScaled = false; inMutable = true })
            if (TONES[t].hue != -1) recolor(b, TONES[t].hue)
            bgCache = Pair(t, b)
            return b
        }

        /**
         * Đổi màu riêng vùng kính xanh (hue ~224°, đủ đậm), các màu khác giữ nguyên.
         * hue = hue đích theo thang 0..180 (như OpenCV); -2 = bạc titan (giảm độ đậm, tối nhẹ).
         */
        private fun recolor(b: Bitmap, hue: Int) {
            val w = b.width; val h = b.height; val px = IntArray(w * h)
            b.getPixels(px, 0, w, 0, 0, w, h)
            for (i in px.indices) {
                val c = px[i]; val a = c ushr 24; if (a == 0) continue
                val r = (c shr 16) and 255; val g = (c shr 8) and 255; val bl = c and 255
                val mx = maxOf(r, g, bl); val mn = minOf(r, g, bl); if (mx == 0 || mx == mn) continue
                val dlt = (mx - mn).toFloat()
                var hh = when (mx) { r -> 60f * (g - bl) / dlt; g -> 120f + 60f * (bl - r) / dlt; else -> 240f + 60f * (r - g) / dlt }
                if (hh < 0) hh += 360f
                var hc = hh / 2f; var sc = 255f * dlt / mx; var vc = mx.toFloat()
                val wt = ((32f - kotlin.math.abs(hc - 112f)) / 12f).coerceIn(0f, 1f) * ((sc - 25f) / 40f).coerceIn(0f, 1f)
                if (wt <= 0f) continue
                if (hue == -2) { sc *= 1f - 0.85f * wt; vc *= 1f - 0.38f * wt }
                else {
                    val nh = ((hue + (hc - 112f)) % 180f + 180f) % 180f
                    hc = ((hc * (1f - wt) + nh * wt) % 180f + 180f) % 180f
                    if (hue == 176) sc = (sc * (1f + 0.05f * wt)).coerceAtMost(255f)
                }
                // HSV -> RGB
                val hd = hc * 2f; val cc = vc * sc / 255f; val x = cc * (1f - kotlin.math.abs((hd / 60f) % 2f - 1f)); val m = vc - cc
                var r1 = 0f; var g1 = 0f; var b1 = 0f
                when ((hd / 60f).toInt()) { 0 -> { r1 = cc; g1 = x }; 1 -> { r1 = x; g1 = cc }; 2 -> { g1 = cc; b1 = x }; 3 -> { g1 = x; b1 = cc }; 4 -> { r1 = x; b1 = cc }; else -> { r1 = cc; b1 = x } }
                px[i] = (a shl 24) or (((r1 + m).toInt().coerceIn(0, 255)) shl 16) or (((g1 + m).toInt().coerceIn(0, 255)) shl 8) or ((b1 + m).toInt().coerceIn(0, 255))
            }
            b.setPixels(px, 0, w, 0, 0, w, h)
        }

        private const val WHITE = 0xFFFFFFFF.toInt(); private const val SOFT = 0xFFEAF2FF.toInt()
        private val THU = arrayOf("Chủ Nhật", "Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy")

        /** Ảnh danh thắng theo tỉnh/thành (34 tỉnh sau sắp xếp 2025); không khớp thì dùng Tháp Rùa. */
        val LANDMARKS = mapOf(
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
            ClockWidget.bindClock(ctx, v, R.id.rpAnalog, R.id.rpDigital)   // bấm vào giờ: mở Đồng hồ của máy
            return v
        }

        private fun font(ctx: Context, id: Int): Typeface =
            try { ResourcesCompat.getFont(ctx, id) ?: Typeface.DEFAULT_BOLD } catch (e: Throwable) { Typeface.DEFAULT_BOLD }

        /** Toạ độ thiết kế → điểm ảnh của bitmap. */
        private fun Canvas.design() { scale(S, S); translate(-OX, -OY) }

        fun background(ctx: Context): Bitmap {
            val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val oc = Canvas(out)
            val tn = tone(ctx)
            try { oc.drawBitmap(baseBg(ctx, tn), null, Rect(0, 0, W, H), Paint(Paint.FILTER_BITMAP_FLAG)) } catch (e: Throwable) { }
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

            // ===== khung vàng cổ điển cho giờ số trong mặt đồng hồ (ảnh vẽ sẵn x2; chữ giờ là TextClock trong layout,
            //       ô chữ x 347→503, y 490→548; ảnh khung phủ 307→543, 450→588)
            try {
                val fr = BitmapFactory.decodeResource(ctx.resources, R.drawable.rp_digi_frame, BitmapFactory.Options().apply { inScaled = false })
                oc.drawBitmap(fr, null, RectF(307f, 450f, 543f, 588f), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)); fr.recycle()
            } catch (e: Throwable) { }

            // ===== thời tiết (khung trên phải)
            val w = try { WeatherRepo.cached(ctx) } catch (e: Throwable) { null }
            if (w != null) {
                val (desc, icon0) = try { WeatherRepo.desc(w.code, w.isDay, w.wind) } catch (e: Throwable) { Pair("", R.drawable.ic_w_partly) }
                val icon = if (Prefs.i(ctx, K_ICON, 1) == 1) realIcon(icon0, w.code, w.isDay) else icon0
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
            // ở nước ngoài chưa có ảnh danh thắng: để trống thay vì hiện ảnh tỉnh VN
            if (!WeatherRepo.abroad(ctx)) try {
                val prov = WeatherRepo.provinceName(ctx)
                val lm = BitmapFactory.decodeResource(ctx.resources, LANDMARKS[prov] ?: R.drawable.rp_lm_ha_noi, BitmapFactory.Options().apply { inScaled = false })
                val k = minOf(230f / lm.width, 124f / lm.height)
                val lw = lm.width * k; val lh = lm.height * k
                oc.drawBitmap(lm, null, RectF(1268f - lw / 2, 497f - lh, 1268f + lw / 2, 497f), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)); lm.recycle()
            } catch (e: Throwable) { }

            // ===== nơi ở: chỉ tên tỉnh/thành (khớp ảnh danh thắng); dài thì thu nhỏ, vẫn dài thì cắt "…"
            val prov = try { WeatherRepo.provinceName(ctx) } catch (e: Throwable) { "" }
            if (prov.isNotBlank()) {
                val maxW = 228f
                text(wc, ellipsize(p, prov, fBold, 38f, 28f, maxW), 862f, 445f, p.textSize, fBold, WHITE, Paint.Align.LEFT, maxW)
            }

            // ===== dương lịch
            text(wc, THU[now.get(Calendar.DAY_OF_WEEK) - 1], 892f, 553f, 38f, fBold, WHITE, Paint.Align.CENTER, 190f)
            text(wc, "$dd", 882f, 640f, 112f, fBig, 0xFFECF4FF.toInt(), Paint.Align.CENTER, 290f)
            text(wc, "Tháng $mm", 882f, 722f, 36f, fBold, WHITE, Paint.Align.CENTER, 290f)
            // nhãn "Dương Lịch": vẽ lúc chạy, màu sáng theo tông để luôn đọc rõ trên nền kính
            text(wc, "Dương Lịch", 885f, 764f, 40f, fSemi, TONES[tn].label, Paint.Align.CENTER, 290f)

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
            glow(oc, wl, TONES[tn].glow)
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
