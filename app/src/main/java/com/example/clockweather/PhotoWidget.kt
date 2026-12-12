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
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.core.content.res.ResourcesCompat
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Widget "Ảnh cá nhân" — 3 cỡ: vuông 2x2, ngang 4x2, lớn 4x4 (mỗi cỡ một provider, dùng chung cài đặt).
 * Ảnh người dùng chọn (trình chọn ảnh của Android, không cần quyền) được lưu bản thu nhỏ trong bộ nhớ riêng của app.
 * Nền là bitmap: ảnh + khung + chữ (ngày, âm lịch, thời tiết, câu riêng, đếm ngày). Giờ là TextClock (hệ thống tự chạy).
 * Đổi ảnh: Cố định / Trình chiếu (AdapterViewFlipper do launcher tự lật, không chạy ngầm) / Mỗi giờ / Mỗi ngày.
 * Toạ độ tính theo tỉ lệ khung (0..1) để layout (trọng số) và bitmap luôn khớp nhau.
 */
open class PhotoWidget(private val shape: Int) : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) try { mgr.updateAppWidget(id, render(ctx, shape, id)) } catch (e: Throwable) { }
        if (mode(ctx) == MODE_SLIDE) try { mgr.notifyAppWidgetViewDataChanged(ids, R.id.phFlip) } catch (e: Throwable) { }
    }

    override fun onDeleted(ctx: Context, ids: IntArray) {
        val ed = Prefs.sp(ctx).edit(); for (id in ids) ed.remove(K_PICK + id); ed.apply()
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> updateAll(ctx)
        }
    }

    companion object {
        const val SQUARE = 0; const val WIDE = 1; const val BIG = 2
        const val MODE_FIXED = 0; const val MODE_SLIDE = 1; const val MODE_HOUR = 2; const val MODE_DAY = 3
        val MODES = listOf("Cố định", "Trình chiếu", "Mỗi giờ", "Mỗi ngày")
        val FRAMES_LUX = listOf("Viền kính", "Khung vàng", "Polaroid", "Bo góc")
        val FRAMES_CUTE = listOf("Trái tim", "Tai gấu", "Hoa xinh", "Băng keo", "Mây", "Cuộn phim")
        val POS = listOf("Trên", "Dưới", "Góc phải")
        const val MAX_PHOTOS = 20

        // khoá cài đặt
        const val K_LIST = "ph_list"; const val K_MODE = "ph_mode"; const val K_FRAME = "ph_frame"; const val K_POS = "ph_pos"
        const val K_TIME = "ph_time"; const val K_DATE = "ph_date"; const val K_WX = "ph_wx"
        /** Ảnh riêng cho từng widget: "ph_w_<id>" = tên tệp ảnh; không có thì tự chia ảnh khác nhau cho mỗi widget. */
        const val K_PICK = "ph_w_"
        const val K_CAP_ON = "ph_cap_on"; const val K_CAP = "ph_cap"; const val K_CNT_ON = "ph_cnt_on"; const val K_CNT = "ph_cnt"

        /** Kích thước bitmap theo cỡ widget. */
        /** Tỷ lệ rộng/cao của vùng ảnh trong widget (theo cỡ và khung đang chọn) — dùng cho màn Căn ảnh. */
        fun photoAspect(ctx: Context, shape: Int): Float {
            val (w, h) = canvas(shape); val r = photoRect(Prefs.i(ctx, K_FRAME, 0).coerceIn(0, 9), w, h); return r.width() / r.height()
        }

        /** Bỏ căn tay, cho app tự dò lại. */
        fun resetFocus(ctx: Context, f: File): Pair<Float, Float> { Prefs.sp(ctx).edit().remove(kFocus(f)).apply(); return focus(ctx, f) }

        fun canvas(shape: Int) = when (shape) { WIDE -> Pair(1000, 500); BIG -> Pair(800, 800); else -> Pair(600, 600) }

        /** Ô giờ (tỉ lệ 0..1): x0, y0, x1, y1 — dùng chung cho layout sinh sẵn và bitmap. */
        fun timeBox(shape: Int, pos: Int): FloatArray {
            val th = if (shape == WIDE) 0.26f else 0.20f
            val tw = when (shape) { WIDE -> 0.40f; BIG -> 0.55f; else -> 0.66f }
            val mx = if (shape == WIDE) 0.07f else 0.11f
            return when (pos) {
                1 -> floatArrayOf(mx, 0.58f - (if (shape == WIDE) 0.06f else 0f), mx + tw, 0.58f - (if (shape == WIDE) 0.06f else 0f) + th)
                2 -> floatArrayOf(1f - mx - tw, 0.10f, 1f - mx, 0.10f + th)
                else -> floatArrayOf(mx, 0.10f, mx + tw, 0.10f + th)
            }
        }

        fun cls(shape: Int): Class<*> = when (shape) { WIDE -> PhotoWide::class.java; BIG -> PhotoBig::class.java; else -> PhotoSquare::class.java }

        fun ids(ctx: Context, shape: Int): IntArray = try {
            AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, cls(shape)))
        } catch (e: Throwable) { IntArray(0) }

        fun updateAll(ctx: Context) {
            val mgr = try { AppWidgetManager.getInstance(ctx) } catch (e: Throwable) { return }
            for (sh in 0..2) {
                val ids = ids(ctx, sh); if (ids.isEmpty()) continue
                for (id in ids) try { mgr.updateAppWidget(id, render(ctx, sh, id)) } catch (e: Throwable) { }
                if (mode(ctx) == MODE_SLIDE) try { mgr.notifyAppWidgetViewDataChanged(ids, R.id.phFlip) } catch (e: Throwable) { }
            }
        }

        /** Mọi widget ảnh đang đặt ngoài màn hình (cỡ, id), theo thứ tự thêm vào. */
        fun placed(ctx: Context): List<Pair<Int, Int>> =
            (0..2).flatMap { sh -> ids(ctx, sh).map { Pair(sh, it) } }.sortedBy { it.second }

        fun pickFor(ctx: Context, id: Int): String = Prefs.s(ctx, K_PICK + id, "")
        fun setPick(ctx: Context, id: Int, name: String) =
            Prefs.sp(ctx).edit().apply { if (name.isEmpty()) remove(K_PICK + id) else putString(K_PICK + id, name) }.apply()

        fun mode(ctx: Context) = Prefs.i(ctx, K_MODE, MODE_SLIDE).coerceIn(0, 3)
        fun pos(ctx: Context) = Prefs.i(ctx, K_POS, 1).coerceIn(0, 2)

        // ---------- kho ảnh ----------
        fun dir(ctx: Context) = File(ctx.filesDir, "photos").apply { mkdirs() }
        fun photos(ctx: Context): List<File> =
            Prefs.s(ctx, K_LIST, "").split(",").filter { it.isNotBlank() }.map { File(dir(ctx), it) }.filter { it.exists() }

        private fun saveList(ctx: Context, l: List<File>) = Prefs.sp(ctx).edit().putString(K_LIST, l.joinToString(",") { it.name }).apply()

        /** Chép ảnh người dùng chọn vào bộ nhớ riêng, thu nhỏ cạnh dài còn 1280px, xoay theo EXIF. Gọi ở luồng nền. */
        fun addPhotos(ctx: Context, uris: List<Uri>): Int {
            val cur = photos(ctx).toMutableList(); var n = 0
            for (u in uris) {
                if (cur.size >= MAX_PHOTOS) break
                try {
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    ctx.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o) }
                    if (o.outWidth <= 0) continue
                    var ss = 1; while (max(o.outWidth, o.outHeight) / (ss * 2) >= 1280) ss *= 2
                    var b = ctx.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = ss }) } ?: continue
                    val rot = try { ctx.contentResolver.openInputStream(u)?.use { ExifInterface(it).rotationDegrees } ?: 0 } catch (e: Throwable) { 0 }
                    val k = min(1f, 1280f / max(b.width, b.height))
                    if (k < 1f || rot != 0) {
                        val m = Matrix().apply { postScale(k, k); postRotate(rot.toFloat()) }
                        val nb = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true); if (nb !== b) b.recycle(); b = nb
                    }
                    val f = File(dir(ctx), "p_" + System.currentTimeMillis() + "_" + n + ".jpg")
                    f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) }; b.recycle()
                    cur.add(f); n++
                    focus(ctx, f)   // dò khuôn mặt ngay lúc thêm (đang ở luồng nền)
                } catch (e: Throwable) { }
            }
            saveList(ctx, cur); return n
        }

        private fun kFocus(f: File) = "ph_fm_" + f.name      // căn tay
        private fun kAuto(f: File) = "ph_fa2_" + f.name      // tự dò (bản 2: lấy giữa mặt)

        /** Điểm cần giữ trong ảnh (0..1). Lần đầu tự dò khuôn mặt; không thấy mặt thì ảnh dọc lấy phần trên (thường là đầu người). */
        fun focus(ctx: Context, f: File): Pair<Float, Float> {
            val v = Prefs.s(ctx, kFocus(f), "")
            v.split(",").takeIf { it.size == 2 }?.let { val x = it[0].toFloatOrNull(); val y = it[1].toFloatOrNull(); if (x != null && y != null) return x to y }
            Prefs.s(ctx, kAuto(f), "").split(",").takeIf { it.size == 2 }?.let { val x = it[0].toFloatOrNull(); val y = it[1].toFloatOrNull(); if (x != null && y != null) return x to y }
            val r = detect(f); Prefs.sp(ctx).edit().putString(kAuto(f), "${r.first},${r.second}").apply(); return r
        }

        fun setFocus(ctx: Context, f: File, x: Float, y: Float) =
            Prefs.sp(ctx).edit().putString(kFocus(f), "${x.coerceIn(0f, 1f)},${y.coerceIn(0f, 1f)}").apply()

        private fun detect(f: File): Pair<Float, Float> {
            var portrait = false
            try {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.absolutePath, o)
                portrait = o.outHeight > o.outWidth * 1.1f
                var ss = 1; while (max(o.outWidth, o.outHeight) / (ss * 2) >= 480) ss *= 2
                val raw = BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = ss; inPreferredConfig = Bitmap.Config.RGB_565 }) ?: return 0.5f to (if (portrait) 0.3f else 0.45f)
                val ew = raw.width and 1.inv(); val eh = raw.height
                val b = if (ew != raw.width || raw.config != Bitmap.Config.RGB_565) raw.copy(Bitmap.Config.RGB_565, false).let { c -> Bitmap.createBitmap(c, 0, 0, ew, eh) } else raw
                val faces = arrayOfNulls<android.media.FaceDetector.Face>(5)
                val n = android.media.FaceDetector(ew, eh, 5).findFaces(b, faces)
                if (n > 0) {
                    var sx = 0f; var sy = 0f; val pt = android.graphics.PointF()
                    // giữa khuôn mặt (ngang mũi): khung ngang thấp vẫn đủ mắt + miệng, khung vuông vẫn đủ đầu
                    for (i in 0 until n) { val fc = faces[i]!!; fc.getMidPoint(pt); sx += pt.x; sy += pt.y + fc.eyesDistance() * 0.4f }
                    val cy = sy / n
                    return (sx / n / ew) to (cy / eh)
                }
            } catch (e: Throwable) { }
            return 0.5f to (if (portrait) 0.3f else 0.45f)
        }

        fun removePhoto(ctx: Context, f: File) {
            val l = photos(ctx).filter { it.name != f.name }; saveList(ctx, l); try { f.delete() } catch (e: Throwable) { }
            Prefs.sp(ctx).edit().remove(kFocus(f)).remove(kAuto(f)).apply()
        }

        fun movePhoto(ctx: Context, f: File, dir: Int) {
            val l = photos(ctx).toMutableList(); val i = l.indexOfFirst { it.name == f.name }; val j = i + dir
            if (i < 0 || j !in l.indices) return
            l[i] = l[j].also { l[j] = l[i] }; saveList(ctx, l)
        }

        /**
         * Ảnh đang hiện của một widget: ảnh bạn chọn riêng cho nó, không thì mỗi widget tự lấy một ảnh khác nhau
         * (widget thứ 1 ảnh 1, widget thứ 2 ảnh 2…), rồi xoay theo Mỗi giờ / Mỗi ngày. Trình chiếu: ảnh bắt đầu.
         */
        fun current(ctx: Context, id: Int = -1): File? {
            val l = photos(ctx); if (l.isEmpty()) return null
            val own = if (id >= 0) pickFor(ctx, id) else ""
            val base = l.indexOfFirst { it.name == own }.let { if (it >= 0) it else if (id >= 0) placed(ctx).indexOfFirst { p -> p.second == id }.coerceAtLeast(0) else 0 }
            val now = System.currentTimeMillis() + java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis())
            val i = when (mode(ctx)) {
                MODE_HOUR -> (now / 3_600_000L % l.size).toInt()
                MODE_DAY -> (now / 86_400_000L % l.size).toInt()
                else -> 0
            }
            return l[(base + i) % l.size]
        }

        // ---------- dựng RemoteViews ----------
        private fun layoutFor(shape: Int, pos: Int): Int = when (shape) {
            WIDE -> when (pos) { 1 -> R.layout.widget_photo_w_bot; 2 -> R.layout.widget_photo_w_right; else -> R.layout.widget_photo_w_top }
            BIG -> when (pos) { 1 -> R.layout.widget_photo_b_bot; 2 -> R.layout.widget_photo_b_right; else -> R.layout.widget_photo_b_top }
            else -> when (pos) { 1 -> R.layout.widget_photo_s_bot; 2 -> R.layout.widget_photo_s_right; else -> R.layout.widget_photo_s_top }
        }

        fun render(ctx: Context, shape: Int, id: Int = -1, preview: Boolean = false): RemoteViews {
            val v = RemoteViews(ctx.packageName, layoutFor(shape, pos(ctx)))
            val slide = !preview && mode(ctx) == MODE_SLIDE && photos(ctx).size > 1
            val cur = current(ctx, id)
            try { v.setImageViewBitmap(R.id.phBg, WidgetFit.big(compose(ctx, shape, cur, 1f))) } catch (e: Throwable) { }
            v.setViewVisibility(R.id.phFlip, if (slide) View.VISIBLE else View.GONE)
            if (slide) {
                val si = Intent(ctx, PhotoSlideService::class.java).putExtra("shape", shape)
                    .putExtra("v", photos(ctx).joinToString(",") { it.name } + Prefs.i(ctx, K_FRAME, 0) + pos(ctx))
                si.data = Uri.parse(si.toUri(Intent.URI_INTENT_SCHEME))
                v.setRemoteAdapter(R.id.phFlip, si)
                v.setPendingIntentTemplate(R.id.phFlip, openApp(ctx))
                // mỗi widget bắt đầu trình chiếu ở ảnh riêng của nó nên các widget không trùng ảnh
                cur?.let { f -> val k = photos(ctx).indexOfFirst { it.name == f.name }; if (k > 0) v.setDisplayedChild(R.id.phFlip, k) }
            }
            val showTime = Prefs.b(ctx, K_TIME, true)
            v.setViewVisibility(R.id.phTime, if (showTime) View.VISIBLE else View.INVISIBLE)
            if (!preview) v.setOnClickPendingIntent(R.id.phRoot, openApp(ctx))
            if (showTime && !preview) ClockWidget.bindClock(ctx, v, R.id.phTime)
            return v
        }

        private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(ctx, 88,
            Intent(ctx, MainActivity::class.java).putExtra("tab", 3).putExtra("wsel", 7)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        // ---------- vẽ ----------
        private fun font(ctx: Context, id: Int): Typeface =
            try { ResourcesCompat.getFont(ctx, id) ?: Typeface.DEFAULT_BOLD } catch (e: Throwable) { Typeface.DEFAULT_BOLD }

        /** Vùng ảnh bên trong khung (theo px của canvas). */
        private fun photoRect(frame: Int, w: Int, h: Int): RectF {
            val u = min(w, h) / 600f
            return when (frame) {
                1 -> RectF(16f * u, 16f * u, w - 16f * u, h - 16f * u)                                   // khung vàng
                2 -> RectF(26f * u, 26f * u, w - 26f * u, h - 26f * u - min(h * 0.16f, 110f * u))       // polaroid: dải trắng dưới
                3 -> RectF(0f, 0f, w.toFloat(), h.toFloat())                                             // bo góc
                4 -> RectF(34f * u, 34f * u, w - 34f * u, h - 34f * u)                                   // trái tim
                5 -> RectF(34f * u, 92f * u, w - 34f * u, h - 34f * u)                                   // tai gấu
                6 -> RectF(30f * u, 30f * u, w - 30f * u, h - 30f * u)                                   // hoa
                7 -> RectF(26f * u, 26f * u, w - 26f * u, h - 26f * u - min(h * 0.16f, 110f * u))       // băng keo
                8 -> RectF(46f * u, 46f * u, w - 46f * u, h - 46f * u)                                   // mây
                9 -> RectF(58f * u, 22f * u, w - 58f * u, h - 22f * u)                                   // cuộn phim
                else -> RectF(0f, 0f, w.toFloat(), h.toFloat())                                          // viền kính
            }
        }

        private fun photoRadius(frame: Int, u: Float) = when (frame) { 3, 0 -> 44f * u; 2, 7 -> 4f * u; 9 -> 8f * u; else -> max(10f * u, frameRadius(frame, u) - 20f * u) }

        private fun frameRadius(frame: Int, u: Float) = when (frame) { 2, 7 -> 12f * u; 5 -> 60f * u; 9 -> 20f * u; else -> 44f * u }

        /** Một khung hình hoàn chỉnh: nền khung + ảnh (cắt giữa cho vừa) + chữ. scale < 1 để nhẹ bớt cho trình chiếu. */
        fun compose(ctx: Context, shape: Int, photo: File?, scale: Float): Bitmap {
            val (cw, ch) = canvas(shape); val w = (cw * scale).toInt(); val h = (ch * scale).toInt()
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(out)
            val frame = Prefs.i(ctx, K_FRAME, 0).coerceIn(0, 9)
            val u = min(w, h) / 600f
            val pr = photoRect(frame, w, h)
            drawFrameBack(c, frame, w, h, u)
            // ảnh
            val inner = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val ic = Canvas(inner)
            val rr = photoRadius(frame, u)
            ic.drawRoundRect(pr, rr, rr, Paint(Paint.ANTI_ALIAS_FLAG))
            val bp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN) }
            val b = photo?.let { try { BitmapFactory.decodeFile(it.absolutePath, BitmapFactory.Options().apply { inSampleSize = if (max(w, h) < 700) 2 else 1 }) } catch (e: Throwable) { null } }
            if (b != null) {
                val k = max(pr.width() / b.width, pr.height() / b.height)
                val sw = pr.width() / k; val sh = pr.height() / k
                // cắt quanh điểm chính của ảnh (khuôn mặt / chỗ bạn căn tay), không cắt giữa máy móc
                val (fx, fy) = focus(ctx, photo!!)
                val l0 = (fx * b.width - sw / 2).coerceIn(0f, max(0f, b.width - sw)); val t0 = (fy * b.height - sh / 2).coerceIn(0f, max(0f, b.height - sh))
                val src = Rect(l0.toInt(), t0.toInt(), (l0 + sw).toInt(), (t0 + sh).toInt())
                ic.drawBitmap(b, src, pr, bp); b.recycle()
            } else {
                bp.shader = LinearGradient(0f, pr.top, 0f, pr.bottom, intArrayOf(0xFF4A6FD8.toInt(), 0xFF8A5CC8.toInt()), null, Shader.TileMode.CLAMP)
                ic.drawRect(pr, bp); bp.shader = null
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = 34f * u; typeface = font(ctx, R.font.cb_inter_bold) }
                // đặt về phía không có chữ: ngang thì nửa phải, vuông thì nửa trên / dưới đối diện ô giờ
                val pz = pos(ctx)
                val cx = if (shape == WIDE) (if (pz == 2) pr.left + pr.width() * 0.30f else pr.left + pr.width() * 0.72f) else pr.centerX()
                val cy = if (shape == WIDE) pr.centerY() - 20f * u else if (pz == 1) pr.top + pr.height() * 0.28f else pr.top + pr.height() * 0.66f
                ic.drawText("Chạm để chọn ảnh", cx, cy + 74f * u, tp)
                val pp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFFFFF.toInt(); style = Paint.Style.STROKE; strokeWidth = 6f * u }
                ic.drawRoundRect(RectF(cx - 46 * u, cy - 34 * u, cx + 46 * u, cy + 34 * u), 10 * u, 10 * u, pp)
                ic.drawCircle(cx, cy, 14 * u, pp)
            }
            drawTexts(ctx, ic, shape, w, h, u, pr, frame)
            c.drawBitmap(inner, 0f, 0f, null); inner.recycle()
            drawFrameFront(ctx, c, frame, w, h, u, pr)
            return out
        }

        // ---------- chữ ----------
        private fun drawTexts(ctx: Context, c: Canvas, shape: Int, w: Int, h: Int, u: Float, pr: RectF, frame: Int) {
            val pos = pos(ctx); val tb = timeBox(shape, pos)
            val showTime = Prefs.b(ctx, K_TIME, true)
            val lines = ArrayList<Pair<String, Int>>()   // (chữ, kiểu: 0 = ngày, 1 = phụ, 2 = câu riêng, 3 = đếm ngày)
            val now = Calendar.getInstance()
            val dd = now.get(Calendar.DAY_OF_MONTH); val mm = now.get(Calendar.MONTH) + 1; val yy = now.get(Calendar.YEAR)
            if (Prefs.b(ctx, K_DATE, true)) {
                val thu = arrayOf("Chủ Nhật", "Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy")[now.get(Calendar.DAY_OF_WEEK) - 1]
                lines.add(Pair("$thu, $dd/$mm", 0))
                try { val l = LunarCalendar.convert(dd, mm, yy); lines.add(Pair("ÂL ${l.day}/${l.month}" + (if (l.leap) " nhuận" else "") + " · ${LunarCalendar.canChi(l.year)}", 1)) } catch (e: Throwable) { }
            }
            var wxText: String? = null
            if (Prefs.b(ctx, K_WX, false)) try {
                WeatherRepo.cached(ctx)?.let { wx ->
                    val unit = if (Prefs.b(ctx, "unitF", false)) "F" else "C"
                    wxText = WeatherRepo.fmt(ctx, wx.temp) + unit + " · " + WeatherRepo.desc(wx.code, wx.isDay, wx.wind).first
                }
            } catch (e: Throwable) { }
            // widget ngang: thời tiết nằm riêng ở góc phải (đủ chỗ, không chen với ngày tháng); cỡ khác: thêm dòng dưới ngày
            val wxRight = shape == WIDE && pos != 2 && wxText != null
            if (wxText != null && !wxRight) lines.add(Pair(wxText!!, 1))
            val cap = Prefs.s(ctx, K_CAP, "").trim()
            if (Prefs.b(ctx, K_CAP_ON, false) && cap.isNotEmpty()) lines.add(Pair(cap, 2))
            if (Prefs.b(ctx, K_CNT_ON, false)) countText(ctx)?.let { lines.add(Pair(it, 3)) }
            if (lines.isEmpty() && !showTime && !wxRight) return

            val right = pos == 2
            val x = if (right) tb[2] * w else tb[0] * w + 4f * u
            var y = (if (showTime) tb[3] else tb[1]) * h + 6f * u
            val sz = (if (shape == WIDE) 38f else 30f) * u * (if (shape == BIG) 1.15f else 1f)
            // màn tối mờ sau chữ để đọc được trên mọi ảnh
            val est = lines.sumOf { (if (it.second == 2) 1.35 else 1.0) * sz * 1.32 }.toFloat()
            val top = (if (showTime) tb[1] * h else y) - 20f * u
            val bot = y + est + 20f * u
            val sp = Paint(Paint.ANTI_ALIAS_FLAG)
            if (pos == 1) sp.shader = LinearGradient(0f, top - 40f * u, 0f, pr.bottom, intArrayOf(0x00000000, 0x99000000.toInt()), null, Shader.TileMode.CLAMP)
            else sp.shader = LinearGradient(0f, pr.top, 0f, bot + 30f * u, intArrayOf(0x88000000.toInt(), 0x00000000), null, Shader.TileMode.CLAMP)
            c.save(); c.clipPath(Path().apply { addRoundRect(pr, photoRadius(frame, u), photoRadius(frame, u), Path.Direction.CW) })
            c.drawRect(pr.left, if (pos == 1) top - 40f * u else pr.top, pr.right, if (pos == 1) pr.bottom else bot + 30f * u, sp)
            c.restore()

            val fb = font(ctx, R.font.cb_inter_bold); val fs = font(ctx, R.font.cb_inter_semibold)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT; setShadowLayer(5f * u, 0f, 2f * u, 0xC8000000.toInt()) }
            val maxW = (if (right) tb[2] - 0.06f else 0.94f - tb[0]) * w
            // Polaroid / băng keo, chữ ở dưới: ghi ngày tháng lên dải giấy trắng (chữ sẫm), như viết tay dưới ảnh
            val paper = (frame == 2 || frame == 7) && pos == 1
            var limit = pr.bottom - 6f * u
            if (paper) { y = pr.bottom + 4f * u; limit = h - 10f * u; p.clearShadowLayer() }
            fun baseSize(k: Int) = when (k) { 2 -> sz * 1.35f; 0 -> sz * 1.05f; else -> sz * 0.92f }
            // thiếu chỗ thì thu nhỏ đều (tối đa 30%) trước khi phải bỏ bớt dòng
            val need = lines.sumOf { (baseSize(it.second) * 1.32f).toDouble() }.toFloat()
            val fit = if (need > limit - y) max(0.7f, (limit - y) / need) else 1f
            for ((s, k) in lines) {
                p.typeface = if (k == 0 || k == 2) fb else fs
                p.textSize = baseSize(k) * fit
                p.color = if (paper) (when (k) { 3 -> 0xFFB8862E.toInt(); 1 -> 0xFF6A6460.toInt(); else -> 0xFF3A3532.toInt() })
                          else when (k) { 3 -> 0xFFFFE296.toInt(); 1 -> 0xFFE6F0FF.toInt(); else -> Color.WHITE }
                val tw = p.measureText(s); if (tw > maxW) p.textSize *= maxW / tw
                y += p.textSize * 1.12f
                if (y > limit) break
                c.drawText(s, x, y, p); y += p.textSize * 0.2f
            }
            if (wxRight) {
                val q = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                    textAlign = Paint.Align.RIGHT; typeface = fb; color = Color.WHITE; textSize = sz * 1.05f
                    setShadowLayer(6f * u, 0f, 2f * u, 0xD0000000.toInt())
                }
                val xr = pr.right - 26f * u; val mw = pr.width() * 0.42f
                val tw = q.measureText(wxText!!); if (tw > mw) q.textSize *= mw / tw
                // lớp tối nhẹ sau chữ ở góc trên (khi chữ chính ở dưới thì nền dưới đã có lớp tối rồi)
                val yy = if (pos == 1) pr.bottom - 22f * u else pr.top + 22f * u + q.textSize
                if (pos != 1 || (frame == 2 || frame == 7)) {
                    val g = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.RadialGradient(xr - mw / 3, yy - q.textSize / 3, mw * 0.8f, 0x66000000, 0x00000000, Shader.TileMode.CLAMP) }
                    c.save(); c.clipPath(Path().apply { addRoundRect(pr, photoRadius(frame, u), photoRadius(frame, u), Path.Direction.CW) }); c.drawCircle(xr - mw / 3, yy - q.textSize / 3, mw * 0.8f, g); c.restore()
                }
                c.drawText(wxText!!, xr, yy, q)
            }
        }

        fun countText(ctx: Context): String? {
            val t0 = Prefs.sp(ctx).getLong(K_CNT, 0L); if (t0 <= 0L) return null
            val a = Calendar.getInstance().apply { timeInMillis = t0; set(Calendar.HOUR_OF_DAY, 12) }
            val b = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 12) }
            val days = ((b.timeInMillis - a.timeInMillis) / 86_400_000L).toInt()
            val n = String.format("%,d", kotlin.math.abs(days)).replace(',', '.')
            return if (days >= 0) "Bên nhau $n ngày" else "Còn $n ngày"
        }

        // ---------- khung ----------
        private fun drawFrameBack(c: Canvas, f: Int, w: Int, h: Int, u: Float) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG); val all = RectF(0f, 0f, w.toFloat(), h.toFloat())
            when (f) {
                1 -> { p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(0xFFFFF0BE.toInt(), 0xFFE6B450.toInt(), 0xFF96641E.toInt(), 0xFFF0C878.toInt()), null, Shader.TileMode.CLAMP); c.drawRoundRect(all, 44f * u, 44f * u, p) }
                2 -> { p.color = 0xFFFAF8F2.toInt(); c.drawRoundRect(all, 12f * u, 12f * u, p) }
                4 -> { p.color = 0xFFFFB6CB.toInt(); c.drawRoundRect(all, 56f * u, 56f * u, p) }
                5 -> {
                    p.color = 0xFFC4966E.toInt()
                    for (ex in floatArrayOf(0.17f, 0.83f)) { c.drawCircle(w * ex, 62f * u, 56f * u, p) }
                    c.drawRoundRect(RectF(0f, 60f * u, w.toFloat(), h.toFloat()), 64f * u, 64f * u, p)
                    p.color = 0xFFF0BEAA.toInt(); for (ex in floatArrayOf(0.17f, 0.83f)) c.drawCircle(w * ex, 62f * u, 30f * u, p)
                }
                6 -> { p.color = 0xFFECFAEC.toInt(); c.drawRoundRect(all, 40f * u, 40f * u, p) }
                7 -> { p.color = 0xFFFFFDF5.toInt(); c.drawRoundRect(all, 12f * u, 12f * u, p) }
                8 -> {
                    p.color = 0xFFC8E1FF.toInt()
                    c.drawRoundRect(RectF(22f * u, 22f * u, w - 22f * u, h - 22f * u), 70f * u, 70f * u, p)
                    val r = 30f * u; val per = 2 * (w + h - 4 * 52f * u); val n = (per / (r * 1.6f)).toInt().coerceAtLeast(8)
                    for (i in 0 until n) {
                        val (px, py) = perimeter(i.toFloat() / n, 52f * u, 52f * u, w - 52f * u, h - 52f * u); c.drawCircle(px, py, r, p)
                    }
                }
                9 -> {
                    p.color = 0xFF1E1E22.toInt(); c.drawRoundRect(all, 20f * u, 20f * u, p)
                    p.color = 0xFFF5F5F5.toInt(); var yy = 18f * u
                    while (yy < h - 30f * u) { for (xx in floatArrayOf(14f * u, w - 34f * u)) c.drawRoundRect(RectF(xx, yy, xx + 20f * u, yy + 24f * u), 5f * u, 5f * u, p); yy += 44f * u }
                }
            }
        }

        private fun perimeter(t: Float, x0: Float, y0: Float, x1: Float, y1: Float): Pair<Float, Float> {
            val ww = x1 - x0; val hh = y1 - y0; var d = t * 2 * (ww + hh)
            if (d < ww) return Pair(x0 + d, y0); d -= ww
            if (d < hh) return Pair(x1, y0 + d); d -= hh
            if (d < ww) return Pair(x1 - d, y1); d -= ww
            return Pair(x0, y1 - d)
        }

        private fun heart(c: Canvas, cx: Float, cy: Float, r: Float, col: Int) {
            val path = Path()
            for (i in 0..60) {
                val t = i / 60.0 * 2 * Math.PI
                val x = 16 * Math.pow(sin(t), 3.0); val y = -(13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t))
                val px = cx + (x * r / 16).toFloat(); val py = cy + (y * r / 16).toFloat()
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close(); c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col })
        }

        private fun flower(c: Canvas, cx: Float, cy: Float, r: Float, col: Int) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col }
            for (k in 0 until 5) { val a = k * 2 * Math.PI / 5; c.drawCircle(cx + (r * 0.55f * cos(a)).toFloat(), cy + (r * 0.55f * sin(a)).toFloat(), r * 0.5f, p) }
            p.color = 0xFFFFDC5A.toInt(); c.drawCircle(cx, cy, r * 0.35f, p)
        }

        private fun star(c: Canvas, cx: Float, cy: Float, r: Float, col: Int) {
            val path = Path()
            for (i in 0 until 10) {
                val rr = if (i % 2 == 0) r else r * 0.45f; val a = -Math.PI / 2 + i * Math.PI / 5
                val px = cx + (rr * cos(a)).toFloat(); val py = cy + (rr * sin(a)).toFloat()
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close(); c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col })
        }

        private fun drawFrameFront(ctx: Context, c: Canvas, f: Int, w: Int, h: Int, u: Float, pr: RectF) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            when (f) {
                0 -> {   // viền kính lỏng: vẽ theo đúng góc bo của ảnh (không dùng 9-patch vì góc 9-patch lệch với ảnh)
                    val r = 44f * u
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = 6f * u; p.color = 0x55FFFFFF
                    c.drawRoundRect(RectF(3f * u, 3f * u, w - 3f * u, h - 3f * u), r - 3f * u, r - 3f * u, p)
                    p.strokeWidth = 2.2f * u
                    p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(0xF0FFFFFF.toInt(), 0x66FFFFFF, 0x33FFFFFF, 0xAAD2E6FF.toInt()), null, Shader.TileMode.CLAMP)
                    c.drawRoundRect(RectF(1.2f * u, 1.2f * u, w - 1.2f * u, h - 1.2f * u), r - 1f * u, r - 1f * u, p); p.shader = null
                    p.strokeWidth = 1.4f * u; p.color = 0x40000000
                    c.drawRoundRect(RectF(7f * u, 7f * u, w - 7f * u, h - 7f * u), r - 7f * u, r - 7f * u, p)
                    // vệt bóng loáng ở góc trên trái
                    p.strokeWidth = 4f * u; p.color = 0xE6FFFFFF.toInt(); p.strokeCap = Paint.Cap.ROUND
                    c.drawArc(RectF(6f * u, 6f * u, 6f * u + 2 * (r - 2f * u), 6f * u + 2 * (r - 2f * u)), 190f, 70f, false, p)
                }
                1 -> {
                    p.style = Paint.Style.STROKE
                    p.color = 0xFF96641E.toInt(); p.strokeWidth = 3f * u; c.drawRoundRect(RectF(pr.left - 2 * u, pr.top - 2 * u, pr.right + 2 * u, pr.bottom + 2 * u), 30f * u, 30f * u, p)
                    p.color = 0xFFFFF0BE.toInt(); p.strokeWidth = 2f * u; c.drawRoundRect(RectF(3 * u, 3 * u, w - 3 * u, h - 3 * u), 42f * u, 42f * u, p)
                }
                3 -> { p.style = Paint.Style.STROKE; p.color = 0x33FFFFFF; p.strokeWidth = 2f * u; c.drawRoundRect(RectF(1f, 1f, w - 1f, h - 1f), 44f * u, 44f * u, p) }
                4 -> {
                    val cols = intArrayOf(0xFFFF5A8C.toInt(), Color.WHITE, 0xFFFF82AA.toInt()); val n = 24
                    for (i in 0 until n) { val (x, y) = perimeter(i.toFloat() / n, 17f * u, 17f * u, w - 17f * u, h - 17f * u); heart(c, x, y, (11 + (i * 7) % 3 * 3) * u, cols[i % 3]) }
                    heart(c, w - 62f * u, h - 64f * u, 42f * u, 0xFFFF4678.toInt())
                }
                5 -> { p.color = 0xFF784F2E.toInt(); c.drawOval(RectF(w / 2f - 28f * u, h - 30f * u, w / 2f + 28f * u, h - 4f * u), p) }
                6 -> {
                    val fl = arrayOf(floatArrayOf(34f, 34f, 36f), floatArrayOf(92f, 24f, 24f), floatArrayOf(24f, 94f, 24f))
                    val cs = intArrayOf(0xFFFFA0BE.toInt(), 0xFFFFD278.toInt(), 0xFFB4A0FF.toInt())
                    for ((i, a) in fl.withIndex()) { flower(c, a[0] * u, a[1] * u, a[2] * u, cs[i]); flower(c, w - a[0] * u, h - a[1] * u, a[2] * u, intArrayOf(0xFFFFA0BE.toInt(), 0xFFA0DCFF.toInt(), 0xFFFFD278.toInt())[i]) }
                }
                7 -> {
                    for ((i, cx) in floatArrayOf(w * 0.18f, w * 0.82f).withIndex()) {
                        c.save(); c.rotate(if (i == 0) -32f else 30f, cx, 18f * u)
                        p.color = if (i == 0) 0xC8FFBED2.toInt() else 0xC8AADCFF.toInt()
                        c.drawRect(cx - 62f * u, 0f, cx + 62f * u, 40f * u, p); c.restore()
                    }
                }
                8 -> { star(c, w - 40f * u, 42f * u, 24f * u, 0xFFFFE678.toInt()); star(c, 40f * u, h - 42f * u, 24f * u, 0xFFFFE678.toInt()) }
            }
        }
    }
}

class PhotoSquare : PhotoWidget(SQUARE)
class PhotoWide : PhotoWidget(WIDE)
class PhotoBig : PhotoWidget(BIG)

/** Cung cấp từng ảnh cho chế độ Trình chiếu (launcher tự lật, app không chạy ngầm). */
class PhotoSlideService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = object : RemoteViewsFactory {
        val shape = intent.getIntExtra("shape", PhotoWidget.SQUARE)
        var list: List<File> = emptyList()
        override fun onCreate() { list = PhotoWidget.photos(applicationContext) }
        override fun onDataSetChanged() { list = PhotoWidget.photos(applicationContext) }
        override fun onDestroy() {}
        override fun getCount() = list.size
        override fun getViewAt(i: Int): RemoteViews {
            val v = RemoteViews(packageName, R.layout.widget_photo_slide)
            try { v.setImageViewBitmap(R.id.phSlideImg, PhotoWidget.compose(applicationContext, shape, list.getOrNull(i), 0.8f)) } catch (e: Throwable) { }
            v.setOnClickFillInIntent(R.id.phSlideImg, Intent())
            return v
        }
        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(i: Int) = i.toLong()
        override fun hasStableIds() = false
    }
}
