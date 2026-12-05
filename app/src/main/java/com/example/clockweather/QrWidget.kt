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

        /** Nền kính tối: dùng đúng chất liệu kính WebGL (bản vẽ tay vì widget không chạy được shader). */
        private fun glassBg(ctx: Context, w: Int, h: Int, density: Float): Bitmap {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val d = LiquidGlassDrawable(density, 26f, 0xD0081224.toInt(), 1, 0f)
            d.setBounds(0, 0, w, h)
            d.draw(c)
            return bmp
        }

        fun build(ctx: Context, mgr: AppWidgetManager, id: Int): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_qr)
            val dens = ctx.resources.displayMetrics.density
            val opt = mgr.getAppWidgetOptions(id)
            val wDp = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250).coerceAtLeast(110)
            val hDp = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 130).coerceAtLeast(110)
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
            val side = ((minOf(hDp - 24, if (wide) wDp * 0.46f else wDp - 24f)) * dens).toInt().coerceIn(120, 560)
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
