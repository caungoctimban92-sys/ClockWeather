package com.example.clockweather

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import java.util.Calendar

/**
 * Widget "Lịch Thời Tiết" (4x3, nền trong suốt, không khung ngoài):
 * thẻ lịch kính 85% (dải đỏ tháng · số ngày · thứ · tiết khí) · vị trí · giờ:phút chữ có chân (TextClock)
 * · âm lịch · thời tiết hiện tại · câu châm ngôn đổi mỗi ngày · dải dự báo 7 ngày.
 * Ảnh nền vẽ trên khung thiết kế 1072 x 860 rồi giãn vừa widget; vị trí giờ/phút trong layout khớp theo tỷ lệ.
 */
class WeatherCalWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) try { mgr.updateAppWidget(id, render(ctx, mgr, id)) } catch (e: Throwable) { }
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, o: android.os.Bundle) {
        try { mgr.updateAppWidget(id, render(ctx, mgr, id)) } catch (e: Throwable) { }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_BOOT_COMPLETED -> updateAll(ctx)
        }
    }

    companion object {
        private const val W = 1072; private const val H = 860
        const val K_QUOTE = "wc_quote"
        private const val CREAM = 0xFFF6F0E4.toInt(); private const val CORAL = 0xFFFF8A6E.toInt()
        private const val WHITE = 0xFFFFFFFF.toInt(); private const val SOFT = 0xFFE8E8EC.toInt()

        private val THU = arrayOf("Chủ Nhật", "Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy")
        private val THU_NGAN = arrayOf("CN", "T2", "T3", "T4", "T5", "T6", "T7")
        private val TERMS = arrayOf("Xuân Phân", "Thanh Minh", "Cốc Vũ", "Lập Hạ", "Tiểu Mãn", "Mang Chủng", "Hạ Chí", "Tiểu Thử",
            "Đại Thử", "Lập Thu", "Xử Thử", "Bạch Lộ", "Thu Phân", "Hàn Lộ", "Sương Giáng", "Lập Đông", "Tiểu Tuyết", "Đại Tuyết",
            "Đông Chí", "Tiểu Hàn", "Đại Hàn", "Lập Xuân", "Vũ Thủy", "Kinh Trập")

        /** Câu hay, tục ngữ, ca dao: mỗi ngày một câu, xoay vòng theo ngày trong năm. */
        val QUOTES = arrayOf(
            "Uống nước nhớ nguồn.",
            "Có công mài sắt, có ngày nên kim.",
            "Lá lành đùm lá rách.",
            "Ăn quả nhớ kẻ trồng cây.",
            "Thương người như thể thương thân.",
            "Đi một ngày đàng, học một sàng khôn.",
            "Tốt gỗ hơn tốt nước sơn.",
            "Kiến tha lâu cũng đầy tổ.",
            "Nước chảy đá mòn.",
            "Có chí thì nên.",
            "Một điều nhịn, chín điều lành.",
            "Ở hiền thì lại gặp lành.",
            "Chị ngã em nâng.",
            "Thất bại là mẹ thành công.",
            "Một miếng khi đói bằng một gói khi no.",
            "Gần mực thì đen, gần đèn thì rạng.",
            "Chớ thấy sóng cả mà ngã tay chèo.",
            "Cái nết đánh chết cái đẹp.",
            "Ăn có nhai, nói có nghĩ.",
            "Không thầy đố mày làm nên.",
            "Tiên học lễ, hậu học văn.",
            "Một cây làm chẳng nên non.",
            "Ba cây chụm lại nên hòn núi cao.",
            "Lời nói chẳng mất tiền mua.",
            "Đói cho sạch, rách cho thơm.",
            "Học thầy không tày học bạn.",
            "Muốn biết phải hỏi, muốn giỏi phải học.",
            "Mỗi ngày là một món quà, hãy mở nó bằng nụ cười.",
            "Sống chậm lại, thương nhau nhiều hơn.",
            "Bình yên là khi lòng biết đủ.",
            "Cười nhiều hơn, lo ít đi.",
            "Hạnh phúc là hành trình, không phải đích đến.",
            "Hôm nay cố gắng, ngày mai nhẹ nhàng.",
            "Việc nhỏ làm tốt, đời sẽ đẹp.",
            "Người tử tế luôn được đáp lại bằng tử tế.",
            "Gieo yêu thương, gặt bình an.",
            "Nhà là nơi có người chờ mình về.",
            "Mỗi bước nhỏ đều đưa ta đến gần ước mơ.",
            "Biết ơn những điều bình dị.",
            "Sức khỏe là vàng.",
            "Một nụ cười bằng mười thang thuốc bổ.",
            "Giận quá mất khôn.",
            "Ăn trông nồi, ngồi trông hướng.",
            "Lửa thử vàng, gian nan thử sức.",
            "Có làm thì mới có ăn.",
            "Tích tiểu thành đại.",
            "Cẩn tắc vô áy náy.",
            "Thua keo này, ta bày keo khác.",
            "Trăm hay không bằng tay quen.",
            "Có đi mới đến, có học mới hay.",
            "Hôm nay hãy là phiên bản tốt hơn hôm qua.",
            "Yêu thương không bao giờ là muộn.",
        )

        fun quoteOfDay(cal: Calendar = Calendar.getInstance()): String =
            QUOTES[((cal.get(Calendar.YEAR) * 366 + cal.get(Calendar.DAY_OF_YEAR)) % QUOTES.size + QUOTES.size) % QUOTES.size]

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = try { mgr.getAppWidgetIds(ComponentName(ctx, WeatherCalWidget::class.java)) } catch (e: Throwable) { IntArray(0) }
            if (ids.isEmpty()) return
            for (id in ids) try { mgr.updateAppWidget(id, render(ctx, mgr, id)) } catch (e: Throwable) { }
        }

        /** Bản cho từng widget: giữ đúng tỷ lệ thiết kế trên máy có ô widget khác tỷ lệ. */
        fun render(ctx: Context, mgr: AppWidgetManager, id: Int): RemoteViews {
            val v = render(ctx)
            val (w, h) = WidgetFit.sizeDp(ctx, mgr, id)
            WidgetFit.apply(v, WidgetFit.pads(ctx, w, h, W.toFloat(), H.toFloat()), R.id.wcBg, R.id.wcBox)
            return v
        }

        fun render(ctx: Context): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_wxcal)
            try { v.setImageViewBitmap(R.id.wcBg, background(ctx)) } catch (e: Throwable) { }
            // giờ:phút với dấu hai chấm màu cam (định dạng có màu: TextClock giữ nguyên màu khi thay số)
            try {
                val f = android.text.SpannableString("HH:mm").apply {
                    setSpan(android.text.style.ForegroundColorSpan(CORAL), 2, 3, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                v.setCharSequence(R.id.wcTime, "setFormat24Hour", f)
                v.setCharSequence(R.id.wcTime, "setFormat12Hour", f)
            } catch (e: Throwable) { }
            val fl = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            v.setOnClickPendingIntent(R.id.wcRoot, PendingIntent.getActivity(ctx, 81,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), fl))
            return v
        }

        private fun font(ctx: Context, id: Int): Typeface =
            try { ResourcesCompat.getFont(ctx, id) ?: Typeface.DEFAULT_BOLD } catch (e: Throwable) { Typeface.DEFAULT_BOLD }

        private fun termIdx(jdn: Int): Int {
            val d = ((LunarCalendar.sunDeg(jdn + 1) % 360.0) + 360.0) % 360.0
            return (d / 15).toInt().coerceIn(0, 23)
        }

        private fun background(ctx: Context): Bitmap {
            val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val oc = Canvas(out)
            val now = Calendar.getInstance()
            val dd = now.get(Calendar.DAY_OF_MONTH); val mm = now.get(Calendar.MONTH) + 1; val yy = now.get(Calendar.YEAR)

            // ===== lớp kính: thẻ lịch + dải dự báo (trong suốt 85%), không đổ bóng
            val card = RectF(40f, 40f, 380f, 520f)
            val strip = RectF(40f, 640f, 1032f, 820f)
            // bán kính góc đúng bằng góc của viền kính 9-patch (72px ở xxhdpi = 24dp, máy tự co giãn theo mật độ màn hình)
            val RAD = 24f * ctx.resources.displayMetrics.density + 2f
            glassBox(ctx, oc, card, RAD, glowAt = Pair(card.left + 30f, card.bottom - 30f), glowR = 240f, glowA = 0x50, withRim = false)
            glassBox(ctx, oc, strip, RAD, glowAt = Pair(strip.left + 80f, strip.bottom), glowR = 220f, glowA = 0x3A)
            // dải đỏ "THÁNG M" ở đầu thẻ
            run {
                oc.save()
                val clip = Path().apply { addRoundRect(RectF(card.left + 1.5f, card.top + 1.5f, card.right - 1.5f, card.bottom), RAD, RAD, Path.Direction.CW) }
                oc.clipPath(clip)
                val hp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, card.top, 0f, card.top + 86f, 0xFAD65254.toInt(), 0xFABA3A40.toInt(), Shader.TileMode.CLAMP)
                }
                oc.drawRect(card.left, card.top, card.right, card.top + 86f, hp)
                oc.restore()
                rim(ctx, oc, card)
            }

            // ===== lớp chữ (có bóng đổ)
            val layer = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val c = Canvas(layer)
            val fSemi = font(ctx, R.font.cb_inter_semibold)
            val fMed = font(ctx, R.font.cb_inter_medium)
            val serif = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            val italic = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)

            fun fitSize(s: String, size: Float, tf: Typeface, maxW: Float): Float {
                p.typeface = tf; p.textSize = size
                val w = p.measureText(s)
                return if (maxW > 0f && w > maxW) size * maxW / w else size
            }
            /** chữ căn giữa theo chiều dọc quanh cy */
            fun text(s: String, x: Float, cy: Float, size: Float, tf: Typeface, color: Int, align: Paint.Align = Paint.Align.LEFT, maxW: Float = 0f) {
                p.typeface = tf; p.textSize = fitSize(s, size, tf, maxW); p.color = color; p.textAlign = align; p.letterSpacing = 0f
                val fm = p.fontMetrics
                c.drawText(s, x, cy - (fm.ascent + fm.descent) / 2f, p)
            }
            /** chữ số căn theo chiều cao chữ hoa (số to: căn giữa đúng thị giác) */
            fun digits(s: String, x: Float, cy: Float, size: Float, color: Int, align: Paint.Align) {
                p.typeface = serif; p.textSize = size; p.color = color; p.textAlign = align; p.letterSpacing = 0f
                val r = android.graphics.Rect(); p.getTextBounds("0", 0, 1, r)
                c.drawText(s, x, cy - (r.top + r.bottom) / 2f, p)
            }

            // --- thẻ lịch
            val mid = card.centerX()
            p.letterSpacing = 0.16f
            run {
                p.typeface = fSemi; p.textSize = 38f; p.color = WHITE; p.textAlign = Paint.Align.CENTER; p.letterSpacing = 0.16f
                val fm = p.fontMetrics
                c.drawText("THÁNG $mm", mid, card.top + 43f - (fm.ascent + fm.descent) / 2f, p)
            }
            digits("$dd", mid, 290f, 212f, CREAM, Paint.Align.CENTER)
            text(THU[now.get(Calendar.DAY_OF_WEEK) - 1], mid, 425f, 44f, fMed, WHITE, Paint.Align.CENTER, 320f)
            val jdn = try { LunarCalendar.julian(dd, mm, yy) } catch (e: Throwable) { 0 }
            if (jdn > 0) text(TERMS[termIdx(jdn)], mid, 480f, 36f, fMed, CORAL, Paint.Align.CENTER, 320f)

            // --- cột phải
            val L = 430f
            val city = try { WeatherRepo.cityName(ctx) } catch (e: Throwable) { "" }
            if (city.isNotBlank()) {
                val pin = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE53935.toInt() }
                c.drawCircle(L + 17f, 75f, 13f, pin)
                c.drawPath(Path().apply { moveTo(L + 5.5f, 81f); lineTo(L + 28.5f, 81f); lineTo(L + 17f, 106f); close() }, pin)
                c.drawCircle(L + 17f, 75f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WHITE })
                text(city, L + 46f, 84f, 42f, fMed, SOFT, maxW = W - 40f - (L + 46f))
            }
            // âm lịch
            try {
                val l = LunarCalendar.convert(dd, mm, yy)
                text("${l.day} tháng ${l.month}${if (l.leap) " nhuận" else ""} ÂL · ${LunarCalendar.canChi(l.year)}", L, 398f, 42f, fMed, WHITE, maxW = W - 40f - L)
            } catch (e: Throwable) { }
            // thời tiết hiện tại
            val w = try { WeatherRepo.cached(ctx) } catch (e: Throwable) { null }
            if (w != null) {
                FlatWx.draw(c, FlatWx.kind(w.code, w.wind), w.isDay, L, 438f, 96f)
                val t = WeatherRepo.fmt(ctx, w.temp)
                digits(t, L + 112f, 486f, 104f, CORAL, Paint.Align.LEFT)
                p.typeface = serif; p.textSize = 104f
                val tx = L + 112f + p.measureText(t) + 30f
                text("${WeatherRepo.fmt(ctx, w.max)} / ${WeatherRepo.fmt(ctx, w.min)}", tx, 493f, 40f, fMed, SOFT, maxW = W - 30f - tx)
            } else {
                text("Đang tải thời tiết…", L, 486f, 38f, fMed, SOFT)
            }
            // câu châm ngôn
            if (Prefs.b(ctx, K_QUOTE, true)) text(quoteOfDay(now), 40f, 585f, 36f, italic, 0xFFEDEDF0.toInt(), maxW = 992f)

            // --- dự báo 7 ngày
            val days = try { WeatherRepo.forecast(ctx) } catch (e: Throwable) { emptyList() }
            val step = strip.width() / 7f
            val todayKey = String.format(java.util.Locale.US, "%04d-%02d-%02d", yy, mm, dd)
            val start = days.indexOfFirst { it.date >= todayKey }.let { if (it < 0) 0 else it }
            val list = if (days.isNotEmpty()) days.drop(start).take(7) else emptyList()
            for (i in 0 until 7) {
                val cx = strip.left + step * (i + 0.5f)
                val cal = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, i) }
                text(THU_NGAN[cal.get(Calendar.DAY_OF_WEEK) - 1], cx, strip.top + 52f, 40f, fSemi, if (i == 0) CORAL else WHITE, Paint.Align.CENTER)
                val d = list.getOrNull(i)
                // hôm nay: dùng đúng icon thời tiết hiện tại cho khớp với dòng nhiệt độ phía trên
                if (i == 0 && w != null) FlatWx.draw(c, FlatWx.kind(w.code, w.wind), w.isDay, cx - 40f, strip.top + 82f, 80f)
                else if (d != null) FlatWx.draw(c, FlatWx.kind(d.code, 0.0), true, cx - 40f, strip.top + 82f, 80f)
                else text("–", cx, strip.top + 122f, 40f, fSemi, SOFT, Paint.Align.CENTER)
            }

            // bóng đổ cho chữ: lớp mờ rộng + lớp sát chữ, giúp đọc rõ trên hình nền sáng
            try {
                val off = IntArray(2)
                for ((r, a) in listOf(Pair(14f, 0x8C000000.toInt()), Pair(4f, 0xB3000000.toInt()))) {
                    val sh = layer.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL) }, off)
                    oc.drawBitmap(sh, off[0].toFloat(), off[1] + 2f, Paint().apply { color = a })
                    sh.recycle()
                }
            } catch (e: Throwable) { }
            oc.drawBitmap(layer, 0f, 0f, null)
            layer.recycle()
            return out
        }

        /** Khối kính: phủ tối 15% (trong suốt 85%) + quầng cam nhẹ ở góc + viền kính lỏng. */
        private fun glassBox(ctx: Context, c: Canvas, r: RectF, rad: Float, glowAt: Pair<Float, Float>, glowR: Float, glowA: Int, withRim: Boolean = true) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x26141820 }
            c.drawRoundRect(r, rad, rad, p)
            c.save()
            c.clipPath(Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) })
            val g = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(glowAt.first, glowAt.second, glowR, (glowA shl 24) or 0xF0785F, 0x00F0785F, Shader.TileMode.CLAMP)
            }
            c.drawRect(r, g)
            c.restore()
            if (withRim) rim(ctx, c, r)
        }

        private fun rim(ctx: Context, c: Canvas, r: RectF) {
            try {
                ContextCompat.getDrawable(ctx, R.drawable.cd_glass_rim)?.mutate()?.let {
                    it.setBounds(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt()); it.draw(c)
                }
            } catch (e: Throwable) { }
        }
    }
}
