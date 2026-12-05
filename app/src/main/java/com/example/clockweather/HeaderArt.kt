package com.example.clockweather

import android.content.Context
import android.graphics.*
import androidx.core.content.res.ResourcesCompat

/** Vẽ dải chữ phía trên widget (cánh + chữ font Fiolex Girls, cầu vồng / neon) thành một ảnh. */
object HeaderArt {
    class Icon(val name: String, val left: Int, val right: Int?)   // right = null: lật ngang ảnh trái

    /** Thêm icon mới: bỏ ảnh PNG vào res/drawable-nodpi rồi thêm một dòng ở đây. */
    val ICONS = listOf(
        Icon("Không dùng icon", 0, null),
        Icon("Cánh thiên thần", R.drawable.hdr_wing_l, R.drawable.hdr_wing_r),
        Icon("Cánh trắng", R.drawable.hdr_wing_white_l, R.drawable.hdr_wing_white_r),
        Icon("Cánh xanh lông vũ", R.drawable.hdr_wing_ice_l, R.drawable.hdr_wing_ice_r),
        Icon("Cánh vàng bạc", R.drawable.hdr_wing_gold_silver_l, R.drawable.hdr_wing_gold_silver_r),
        Icon("Cánh đen", R.drawable.hdr_wing_black_l, R.drawable.hdr_wing_black_r),
        Icon("Thiên thần & ác quỷ", R.drawable.hdr_duo_devil_l, R.drawable.hdr_duo_devil_r),
        Icon("Vương miện", R.drawable.hdr_crown, null),
        Icon("Trái tim pixel", R.drawable.hdr_heart_pixel, null)
    )

    class Fnt(val name: String, val res: Int)

    /** Thêm font mới: bỏ file .ttf (tên chữ thường, gạch dưới) vào res/font rồi thêm một dòng ở đây. Chỉ dùng cho dòng chữ trên widget. */
    val FONTS = listOf(
        Fnt("Fiolex Girls", R.font.fiolex_girls),
        Fnt("FC VIP Clip", R.font.hdr_fc_vip_clip),
        Fnt("iCiel OldStyle", R.font.hdr_iciel_oldstyle),
        Fnt("SQT New Rocker", R.font.hdr_sqt_new_rocker),
        Fnt("TP Hán Zi", R.font.hdr_tp_han_zi),
        Fnt("TUV Noh Carbone", R.font.hdr_tuv_noh_carbone),
        Fnt("UVF Chops", R.font.hdr_uvf_chops),
        Fnt("UVN Đám Cưới", R.font.hdr_uvn_dam_cuoi),
        Fnt("UVN Đám Cưới Hẹp", R.font.hdr_uvn_dam_cuoi_hep),
        Fnt("SFU Old Style Viền", R.font.hdr_sfu_monotype_outline),
        Fnt("UVF Bleeding Cowboys", R.font.hdr_uvf_bleeding_cowboys)
    )

    val COLORS = listOf(
        "Cầu vồng 7 sắc", "Neon hồng", "Neon xanh dương", "Neon xanh lá", "Neon đỏ",
        "Neon tím", "Neon vàng", "Neon xanh - đỏ - tím - vàng"
    )
    private val RAINBOW = intArrayOf(0xFFFF2D55.toInt(), 0xFFFF9500.toInt(), 0xFFFFE600.toInt(), 0xFF34E34A.toInt(),
        0xFF00D0FF.toInt(), 0xFF3A5BFF.toInt(), 0xFFB83CFF.toInt())
    private val MULTI = intArrayOf(0xFF1E90FF.toInt(), 0xFFFF2D3D.toInt(), 0xFFB83CFF.toInt(), 0xFFFFE600.toInt())
    private val SOLID = intArrayOf(0, 0xFFFF4FD8.toInt(), 0xFF3AA0FF.toInt(), 0xFF3CFF6B.toInt(), 0xFFFF3030.toInt(),
        0xFFB45CFF.toInt(), 0xFFFFE23C.toInt())

    /** Màu dùng để xem trước tên màu trong danh sách chọn (1 màu hoặc dải màu). */
    fun colorsFor(ci: Int): IntArray = when (ci) { 0 -> RAINBOW; 7 -> MULTI; else -> intArrayOf(SOLID[ci]) }

    private const val W = 1400
    private const val H = 130

    fun make(ctx: Context): Bitmap? {
        val text = Prefs.s(ctx, "hdr_text", "Design by A Thưởng").trim()
        val iconIdx = Prefs.i(ctx, "hdr_icon", 1).coerceIn(ICONS.indices)
        val icon = ICONS[iconIdx]
        if (text.isEmpty() && icon.left == 0) return null
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val tf = ResourcesCompat.getFont(ctx, FONTS[Prefs.i(ctx, "hdr_font", 0).coerceIn(FONTS.indices)].res)

        // cánh: cao ~ 0,8 chiều cao dải
        var wl: Bitmap? = null; var wr: Bitmap? = null
        val gap = 14f
        var wingW = 0f
        if (icon.left != 0) {
            val l = BitmapFactory.decodeResource(ctx.resources, icon.left)
            val hh = H * 0.90f; val ww = l.width * hh / l.height
            wl = Bitmap.createScaledBitmap(l, ww.toInt(), hh.toInt(), true)
            wr = if (icon.right != null) {
                val r = BitmapFactory.decodeResource(ctx.resources, icon.right)
                Bitmap.createScaledBitmap(r, ww.toInt(), hh.toInt(), true)
            } else Bitmap.createBitmap(wl, 0, 0, wl.width, wl.height, Matrix().apply { preScale(-1f, 1f) }, true)
            wingW = wl.width.toFloat()
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = H * 0.88f }
        val maxTextW = W - 2 * (wingW + gap) - 40f
        var tw = if (text.isEmpty()) 0f else paint.measureText(text)
        if (tw > maxTextW && tw > 0) { paint.textSize *= maxTextW / tw; tw = paint.measureText(text) }
        // font có nét cao/dấu lớn (TP Hán Zi, Bleeding Cowboys…): thu nhỏ cho vừa chiều cao dải, căn giữa theo nét thật
        val tb = Rect()
        if (tw > 0) {
            paint.getTextBounds(text, 0, text.length, tb)
            val maxH = H * 0.9f
            if (tb.height() > maxH) { paint.textSize *= maxH / tb.height(); tw = paint.measureText(text); paint.getTextBounds(text, 0, text.length, tb) }
        }
        val total = wingW * 2 + (if (wingW > 0 && tw > 0) gap * 2 else 0f) + tw
        val x0 = (W - total) / 2f
        val wingY = (H - (wl?.height ?: 0)) / 2f + 4f
        var x = x0
        if (wl != null) { cv.drawBitmap(wl, x, wingY, null); x += wl.width + (if (tw > 0) gap else 0f) }
        if (tw > 0) {
            val by = H / 2f - tb.exactCenterY()
            drawGlowText(cv, text, x, by, tw, paint, Prefs.i(ctx, "hdr_color", 0).coerceIn(COLORS.indices))
            x += tw + gap
        }
        if (wr != null) cv.drawBitmap(wr, x, wingY, null)
        return bmp
    }

    private fun drawGlowText(cv: Canvas, t: String, x: Float, y: Float, w: Float, base: Paint, ci: Int) {
        val cols: IntArray = when (ci) { 0 -> RAINBOW; 7 -> MULTI; else -> intArrayOf(SOLID[ci]) }
        fun mkShader(): Shader? = if (cols.size > 1) LinearGradient(x, 0f, x + w, 0f, cols, null, Shader.TileMode.CLAMP) else null
        val solid = cols[0]
        // quầng sáng: hai lớp mờ
        for ((r, a) in listOf(16f to 150, 6f to 220)) {
            val p = Paint(base).apply {
                style = Paint.Style.FILL_AND_STROKE; strokeWidth = 2f
                maskFilter = BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL)
                if (cols.size > 1) shader = mkShader() else color = solid
                alpha = a
            }
            cv.drawText(t, x, y, p)
        }
        // lõi chữ: sáng hơn (trộn trắng) như ống neon
        val core = Paint(base).apply {
            style = Paint.Style.FILL
            if (cols.size > 1) shader = mkShader() else color = ColorUtils.mix(solid, Color.WHITE, 0.45f)
        }
        cv.drawText(t, x, y, core)
        if (cols.size > 1) {
            val hi = Paint(base).apply { style = Paint.Style.FILL; color = Color.WHITE; alpha = 70 }
            cv.drawText(t, x, y, hi)
        }
    }

    private object ColorUtils {
        fun mix(a: Int, b: Int, t: Float): Int {
            fun m(x: Int, y: Int) = (x + (y - x) * t).toInt()
            return Color.rgb(m(Color.red(a), Color.red(b)), m(Color.green(a), Color.green(b)), m(Color.blue(a), Color.blue(b)))
        }
    }
}
