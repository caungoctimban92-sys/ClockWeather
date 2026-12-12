package com.example.clockweather

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min

/**
 * Màn "Căn ảnh": hiện cả ảnh, tô tối phần bị cắt, khung sáng là phần sẽ hiện trên widget.
 * Kéo ảnh để dời khung. Điểm giữ lại (fx, fy) theo tỷ lệ 0..1 của ảnh, giống cách PhotoWidget.compose cắt.
 */
class PhotoCropView(ctx: Context, private val bmp: Bitmap) : View(ctx) {
    var aspect = 1f; set(v) { field = v; invalidate() }
    var fx = 0.5f; var fy = 0.4f
    private val d = resources.displayMetrics.density
    private val img = RectF(); private val crop = RectF()
    private val pBmp = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val pDim = Paint().apply { color = 0xA0000000.toInt() }
    private val pLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.WHITE; strokeWidth = 3f * resources.displayMetrics.density }
    private val pGrid = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x66FFFFFF; strokeWidth = 1f * resources.displayMetrics.density }

    override fun onMeasure(wm: Int, hm: Int) {
        val w = MeasureSpec.getSize(wm)
        val maxH = (resources.displayMetrics.heightPixels * 0.5f).toInt()
        val h = min(maxH, (w * bmp.height.toFloat() / bmp.width).toInt())
        setMeasuredDimension(w, h)
    }

    /** Khung cắt (theo pixel ảnh) quanh điểm giữ lại, kẹp trong ảnh — y hệt compose. */
    private fun cropInImage(): RectF {
        val bw = bmp.width.toFloat(); val bh = bmp.height.toFloat()
        val sw: Float; val sh: Float
        if (bw / bh > aspect) { sh = bh; sw = bh * aspect } else { sw = bw; sh = bw / aspect }
        val l = (fx * bw - sw / 2).coerceIn(0f, max(0f, bw - sw)); val t = (fy * bh - sh / 2).coerceIn(0f, max(0f, bh - sh))
        return RectF(l, t, l + sw, t + sh)
    }

    override fun onDraw(c: Canvas) {
        val k = min(width / bmp.width.toFloat(), height / bmp.height.toFloat())
        val iw = bmp.width * k; val ih = bmp.height * k
        img.set((width - iw) / 2, (height - ih) / 2, (width + iw) / 2, (height + ih) / 2)
        c.drawBitmap(bmp, null, img, pBmp)
        val r = cropInImage()
        crop.set(img.left + r.left * k, img.top + r.top * k, img.left + r.right * k, img.top + r.bottom * k)
        val p = Path().apply { addRect(img, Path.Direction.CW); addRoundRect(crop, 18 * d, 18 * d, Path.Direction.CCW); fillType = Path.FillType.EVEN_ODD }
        c.drawPath(p, pDim)
        for (i in 1..2) {
            val x = crop.left + crop.width() * i / 3; val y = crop.top + crop.height() * i / 3
            c.drawLine(x, crop.top, x, crop.bottom, pGrid); c.drawLine(crop.left, y, crop.right, y, pGrid)
        }
        c.drawRoundRect(crop, 18 * d, 18 * d, pLine)
    }

    private var lx = 0f; private var ly = 0f
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lx = e.x; ly = e.y; parent?.requestDisallowInterceptTouchEvent(true)
                // bắt đầu từ đúng vị trí khung đang hiện (bỏ phần bị kẹp ở mép) để kéo không bị "chết"
                val r = cropInImage(); fx = r.centerX() / bmp.width; fy = r.centerY() / bmp.height
            }
            MotionEvent.ACTION_MOVE -> {
                if (img.width() > 0) { fx += (e.x - lx) / img.width(); fy += (e.y - ly) / img.height() }
                lx = e.x; ly = e.y
                val r = cropInImage(); fx = r.centerX() / bmp.width; fy = r.centerY() / bmp.height
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> parent?.requestDisallowInterceptTouchEvent(false)
        }
        return true
    }
}
