package com.example.clockweather

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator

/** Thẻ số kiểu lật, tự vẽ bằng Canvas: nửa trên cũ gập xuống, nửa dưới mới bật lên. */
class FlipCardView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {

    private var cur = ""
    private var old = ""
    private var label = ""
    private var progress = 1f
    private var anim: ValueAnimator? = null
    private val camera = Camera()
    private val mat = Matrix()
    private val density = resources.displayMetrics.density

    private val textP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#141B2A"); typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD); textAlign = Paint.Align.CENTER
    }
    private val labelP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#222222"); textAlign = Paint.Align.CENTER }
    private val lineP = Paint().apply { color = 0x77000000 }
    private val topBg = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFFFFFFFF.toInt(), 0xFFF0F0F0.toInt()))
    private val botBg = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFFE9E9E9.toInt(), 0xFFCFCFCF.toInt()))
    private val hinge = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xFFE0E0E0.toInt(), 0xFF8A8A8A.toInt()))

    init {
        val r = 12f * density
        topBg.cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        botBg.cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
        hinge.cornerRadius = 2f * density
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    private fun dp(v: Int) = (v * density).toInt()

    fun setLabel(s: String) { label = s; invalidate() }

    fun setValue(v: String, animate: Boolean) {
        if (v == cur) return
        old = cur; cur = v
        anim?.cancel()
        if (!animate || old.isEmpty() || width == 0) { progress = 1f; invalidate(); return }
        progress = 0f
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 460
            interpolator = LinearInterpolator()
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    private fun drawHalf(c: Canvas, top: Boolean, s: String) {
        val w = width; val h = height; val mid = h / 2
        c.save()
        if (top) { c.clipRect(0, 0, w, mid); topBg.setBounds(0, 0, w, mid); topBg.draw(c) }
        else { c.clipRect(0, mid, w, h); botBg.setBounds(0, mid, w, h); botBg.draw(c) }
        val fm = textP.fontMetrics
        c.drawText(s, w / 2f, h * 0.46f - (fm.ascent + fm.descent) / 2f, textP)
        c.restore()
    }

    private fun rotate(c: Canvas, angle: Float) {
        camera.save(); camera.rotateX(angle); camera.getMatrix(mat); camera.restore()
        mat.preTranslate(-width / 2f, -height / 2f)
        mat.postTranslate(width / 2f, height / 2f)
        c.concat(mat)
    }

    override fun onDraw(c: Canvas) {
        val w = width; val h = height
        if (w == 0 || h == 0) return
        textP.textSize = h * 0.56f
        labelP.textSize = h * 0.085f
        val mid = h / 2
        if (progress >= 1f) {
            drawHalf(c, true, cur); drawHalf(c, false, cur)
        } else {
            drawHalf(c, true, cur); drawHalf(c, false, old)
            c.save()
            if (progress < 0.5f) { rotate(c, -180f * progress); drawHalf(c, true, old) }
            else { rotate(c, 180f * (1f - progress)); drawHalf(c, false, cur) }
            c.restore()
        }
        c.drawRect(0f, mid - dp(1).toFloat(), w.toFloat(), mid + dp(1).toFloat(), lineP)
        hinge.setBounds(0, mid - dp(13), dp(6), mid + dp(13)); hinge.draw(c)
        hinge.setBounds(w - dp(6), mid - dp(13), w, mid + dp(13)); hinge.draw(c)
        c.drawText(label, w / 2f, h - dp(8).toFloat(), labelP)
    }
}
