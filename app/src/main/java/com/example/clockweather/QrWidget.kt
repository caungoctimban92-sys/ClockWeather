package com.example.clockweather

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File

/** Widget "Mã QR nhận tiền": hiện mã QR đã lưu trong app cùng ngân hàng / số tài khoản / chủ tài khoản. Chạm để mở app. */
class QrWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) mgr.updateAppWidget(id, build(ctx, mgr, id))
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle) {
        mgr.updateAppWidget(id, build(ctx, mgr, id))
    }

    companion object {
        /** Màu thân kính (rất nhạt ~20%) để vẫn giữ cảm giác trong suốt. 0 = trong suốt. */
        val TINTS: List<Pair<String, Int>> = listOf(
            "Trong suốt" to 0,
            "Xanh dương" to 0x383C78FF,
            "Tím" to 0x38963CFF,
            "Hồng" to 0x38FF5A96,
            "Xanh lá" to 0x3328C88C,
            "Vàng cam" to 0x33FFAA32)

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, QrWidget::class.java))
            for (id in ids) try { mgr.updateAppWidget(id, build(ctx, mgr, id)) } catch (e: Throwable) { }
        }

        private fun qrBitmap(ctx: Context): Bitmap? {
            val t = Prefs.s(ctx, "qr_text", "")
            if (t.isNotEmpty()) return try {
                val m = QRCodeWriter().encode(t, BarcodeFormat.QR_CODE, 0, 0,
                    mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 1, EncodeHintType.CHARACTER_SET to "UTF-8"))
                val scale = maxOf(1, 480 / m.width)
                val w = m.width * scale; val h = m.height * scale
                val px = IntArray(w * h)
                for (y in 0 until h) for (x in 0 until w) px[y * w + x] = if (m.get(x / scale, y / scale)) 0xFF0B0B12.toInt() else Color.WHITE
                Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
            } catch (e: Exception) { null }
            val f = File(ctx.filesDir, "qr_img.png")
            if (!f.exists()) return null
            return try {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.path, o)
                var ss = 1
                while (o.outWidth / ss > 700 || o.outHeight / ss > 700) ss *= 2
                BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = ss })
            } catch (e: Exception) { null }
        }

        /** Mã QR trên nền trắng bo góc (để quét được cả khi nền widget tối). */
        private fun qrCard(src: Bitmap, side: Int): Bitmap {
            val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            p.color = Color.WHITE
            val r = side * 0.12f
            c.drawRoundRect(RectF(0f, 0f, side.toFloat(), side.toFloat()), r, r, p)
            val pad = side * 0.07f
            c.drawBitmap(src, null, RectF(pad, pad, side - pad, side - pad), p)
            return out
        }

        /** Đường bo góc mượt kiểu "squircle": mỗi góc là một phần siêu elip nên mép cong liền mạch như kính thật. */
        private fun squircle(l: Float, t: Float, r: Float, b: Float, rad: Float): Path {
            val p = Path()
            val n = 2.7
            val steps = 16
            fun pt(cx: Float, cy: Float, sx: Int, sy: Int, ang: Double): PointF {
                val c = Math.pow(Math.abs(Math.cos(ang)), 2.0 / n).toFloat()
                val s2 = Math.pow(Math.abs(Math.sin(ang)), 2.0 / n).toFloat()
                return PointF(cx + sx * rad * c, cy + sy * rad * s2)
            }
            var first = true
            // góc trên-trái → trên-phải → dưới-phải → dưới-trái, đi theo chiều kim đồng hồ
            fun quarter(cx: Float, cy: Float, sx: Int, sy: Int, startFromX: Boolean) {
                for (i in 0..steps) {
                    val k = i.toDouble() / steps
                    val ang = (Math.PI / 2) * (if (startFromX) k else 1 - k)
                    val q = pt(cx, cy, sx, sy, ang)
                    if (first) { p.moveTo(q.x, q.y); first = false } else p.lineTo(q.x, q.y)
                }
            }
            quarter(l + rad, t + rad, -1, -1, true)
            quarter(r - rad, t + rad, 1, -1, false)
            quarter(r - rad, b - rad, 1, 1, true)
            quarter(l + rad, b - rad, -1, 1, false)
            p.close()
            return p
        }

        /** Nền kính trong suốt: mép dày khúc xạ, viền sáng mảnh, gờ sáng ở đáy, đường tối bao ngoài. */
        private fun glassBg(ctx: Context, w: Int, h: Int, density: Float): Bitmap {
            val tint = TINTS.getOrNull(Prefs.i(ctx, "qr_tint", 0))?.second ?: 0
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val d = density
            val m = 2.5f * d
            val rad = minOf(36f * d, minOf(w, h) / 2.2f)
            val path = squircle(m, m, w - m, h - m, rad)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val wf = w.toFloat(); val hf = h.toFloat()
            // thân kính: gần như trong suốt, hơi tối nhẹ để chữ trắng dễ đọc
            p.style = Paint.Style.FILL
            p.shader = LinearGradient(0f, 0f, 0f, hf, intArrayOf(0x30101A2C, 0x1A101A2C, 0x2A101A2C), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
            c.drawPath(path, p)
            if (tint != 0) { p.shader = null; p.color = tint; c.drawPath(path, p) }
            c.save(); c.clipPath(path)
            // mép dày: tối dần vào trong (khúc xạ) + vệt sáng nhẹ ngay bên trong gờ
            p.style = Paint.Style.STROKE; p.shader = null
            p.strokeWidth = 10f * d; p.color = 0x14000000; c.drawPath(path, p)
            p.strokeWidth = 4f * d; p.color = 0x0F000000; c.drawPath(path, p)
            p.strokeWidth = 3.5f * d
            p.color = -1
            p.shader = LinearGradient(0f, 0f, wf, hf, intArrayOf(0x38FFFFFF, 0x10FFFFFF, 0x00FFFFFF, 0x30FFFFFF), floatArrayOf(0f, .35f, .65f, 1f), Shader.TileMode.CLAMP)
            c.drawPath(path, p)
            c.restore()
            // đường tối bao ngoài rồi viền sáng mảnh bên trên
            p.shader = null; p.strokeWidth = 2.0f * d; p.color = 0x66000000
            c.drawPath(path, p)
            p.strokeWidth = 1.0f * d
            p.color = -1
            p.shader = LinearGradient(0f, 0f, wf, hf, intArrayOf(0xD9FFFFFF.toInt(), 0x99FFFFFF.toInt(), 0x99FFFFFF.toInt(), 0xF2FFFFFF.toInt()), floatArrayOf(0f, .4f, .65f, 1f), Shader.TileMode.CLAMP)
            c.drawPath(path, p)
            // hai viền trái / phải màu đen (như khung kính mẫu) cho nổi khối: đậm ở sát mép, nhạt dần về phía góc
            p.strokeWidth = 1.5f * d
            p.color = -1
            p.shader = LinearGradient(0f, 0f, wf, 0f,
                intArrayOf(0xE6000000.toInt(), 0xCC000000.toInt(), 0x00000000, 0x00000000, 0xCC000000.toInt(), 0xE6000000.toInt()),
                floatArrayOf(0f, .035f, .09f, .91f, .965f, 1f), Shader.TileMode.CLAMP)
            c.drawPath(path, p)
            p.shader = null
            return bmp
        }

        fun build(ctx: Context, mgr: AppWidgetManager, id: Int): RemoteViews {
            val opt = mgr.getAppWidgetOptions(id)
            val wDp = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250).coerceAtLeast(110)
            val hDp = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 130).coerceAtLeast(110)
            return render(ctx, wDp, hDp)
        }

        /** Dựng giao diện widget với kích thước (dp) cho trước; dùng cho cả widget thật và ô xem trước trong app. */
        fun render(ctx: Context, wDp: Int, hDp: Int): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_qr)
            val dens = ctx.resources.displayMetrics.density
            val wPx = (wDp * dens).toInt().coerceAtMost(900); val hPx = (hDp * dens).toInt().coerceAtMost(700)

            try { v.setImageViewBitmap(R.id.qrBg, glassBg(ctx, wPx, hPx, dens)) } catch (e: Throwable) { }

            val src = qrBitmap(ctx)
            val wide = wDp >= 190
            val fl = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            v.setOnClickPendingIntent(R.id.qrRoot, PendingIntent.getActivity(ctx, 77,
                Intent(ctx, MainActivity::class.java).putExtra("tab", 0)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), fl))

            if (src == null) {
                v.setViewVisibility(R.id.qrContent, View.GONE)
                v.setViewVisibility(R.id.qrEmpty, View.VISIBLE)
                return v
            }
            v.setViewVisibility(R.id.qrContent, View.VISIBLE)
            v.setViewVisibility(R.id.qrEmpty, View.GONE)
            val side = ((minOf(hDp - 24f, if (wide) wDp * 0.46f else wDp - 24f)) * dens).toInt().coerceIn(120, 560)
            v.setImageViewBitmap(R.id.qrImg, qrCard(src, side))

            val bank = Prefs.s(ctx, "qr_bankfull", "").ifEmpty { Prefs.s(ctx, "qr_bank", "") }
            val acc = Prefs.s(ctx, "qr_acc", "")
            val name = Prefs.s(ctx, "qr_name", "")
            v.setViewVisibility(R.id.qrInfo, if (wide) View.VISIBLE else View.GONE)
            v.setTextViewText(R.id.qrBank, bank.ifEmpty { "Mã QR nhận tiền" })
            v.setTextViewText(R.id.qrAcc, acc)
            v.setViewVisibility(R.id.qrAcc, if (acc.isEmpty()) View.GONE else View.VISIBLE)
            v.setTextViewText(R.id.qrName, name)
            v.setViewVisibility(R.id.qrName, if (name.isEmpty()) View.GONE else View.VISIBLE)
            v.setViewVisibility(R.id.qrHint, if (hDp >= 120) View.VISIBLE else View.GONE)
            return v
        }
    }
}
