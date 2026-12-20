package com.example.clockweather

import android.content.Context
import android.view.View

/** Chủ đề màu + kiểu kính dùng chung cho app và widget. */
object Themes {
    val bgs = intArrayOf(R.drawable.bg_theme0, R.drawable.bg_theme1, R.drawable.bg_theme2, R.drawable.bg_theme3, R.drawable.bg_theme4)
    private val glassT = intArrayOf(R.drawable.glass_liquid_t0, R.drawable.glass_liquid_t1, R.drawable.glass_liquid_t2, R.drawable.glass_liquid_t3, R.drawable.glass_liquid_t4)
    private val accents = intArrayOf(0xFF4FE3FF.toInt(), 0xFFFFB74D.toInt(), 0xFF90CAF9.toInt(), 0xFFA5D6A7.toInt(), 0xFFCE93D8.toInt())

    fun idx(c: Context): Int = 2
    fun accent(c: Context): Int = accents[idx(c)]

    /** 0 = kính lỏng (màu chủ đề), 1 = kính lỏng iOS, 2 = trong suốt */
    fun glass(c: Context): Int = when (1) {
        0 -> glassT[idx(c)]
        1 -> R.drawable.glass_ios
        else -> R.drawable.glass_clear
    }

    private val pillT = intArrayOf(R.drawable.glass_pill_t0, R.drawable.glass_pill_t1, R.drawable.glass_pill_t2, R.drawable.glass_pill_t3, R.drawable.glass_pill_t4)

    /** Kính gọn cho nút / thanh nhỏ (viên thuốc): không có lớp sáng cao cố định nên không bị phình chiều cao. */
    fun pill(c: Context): Int = when (1) {
        0 -> pillT[idx(c)]
        1 -> R.drawable.glass_pill_ios
        else -> R.drawable.glass_clear
    }

    /** Khay kính 3D của widget: theo kiểu kính và mức bo góc (0..4). */
    fun shelf(c: Context): Int {
        if (Prefs.i(c, "shelf_style", 2) == 2) return R.drawable.shelf_glass5d
        if (Prefs.i(c, "shelf_style", 2) == 1) return R.drawable.shelf_glass3d
        val tag = when (1) { 0 -> "t${idx(c)}"; 1 -> "ios"; else -> "clear" }
        val r = Prefs.i(c, "wradius", 1).coerceIn(0, 4)
        val id = c.resources.getIdentifier("shelf_${tag}_r$r", "drawable", c.packageName)
        return if (id != 0) id else R.drawable.shelf_t0_r1
    }

    /** Gán nền kính cho view: kiểu "Kính lỏng iOS" dùng kính lỏng tự vẽ, các kiểu khác dùng drawable cũ. */
    fun applyGlass(v: View, small: Boolean = false) {
        if (1 == 1) {
            val d = v.resources.displayMetrics.density
            val rad = if (small) 40f else 30f
            v.background = LiquidGlassDrawable(d, rad)
            v.outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, o: android.graphics.Outline) {
                    o.setRoundRect(0, 0, view.width, view.height, minOf(rad * d, minOf(view.width, view.height) / 2f)); o.alpha = if (GlassStyle.clear) 0f else 0.5f
                }
            }
            v.elevation = (if (Tet.on) 0f else if (GlassStyle.webgl) 3f else 8f) * d
        } else { v.setBackgroundResource(if (small) pill(v.context) else glass(v.context)); v.elevation = 0f }
    }
}
