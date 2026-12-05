package com.example.clockweather

import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.switchmaterial.SwitchMaterial
import java.io.File
import kotlin.concurrent.thread

/** Mục "Cập nhật ứng dụng" ở cuối tab Cài đặt + tự kiểm tra khi mở app. */
class UpdatePane(private val a: MainActivity) {
    private val d = a.resources.displayMetrics.density
    private fun dp(v: Float) = (v * d).toInt()

    private var latest: Updater.Release? = null
    private var busy = false
    private var pendingFile: File? = null   // chờ người dùng bật quyền cài rồi quay lại

    private lateinit var tvStatus: TextView
    private lateinit var notesBox: LinearLayout
    private lateinit var tvNotesTitle: TextView
    private lateinit var tvNotes: TextView
    private lateinit var progBox: LinearLayout
    private lateinit var prog: GlassProgress
    private lateinit var tvPct: TextView
    private lateinit var btnCheck: TextView
    private lateinit var btnUpdate: TextView

    fun init() {
        val root = a.findViewById<LinearLayout>(R.id.llUpdate) ?: return
        root.removeAllViews()
        root.addView(TextView(a).apply {
            text = "CẬP NHẬT ỨNG DỤNG"; setTextColor(Color.parseColor("#B2EBF2")); textSize = 12f
            setTypeface(typeface, Typeface.BOLD); letterSpacing = 0.12f
            setPadding(dp(6f), 0, 0, dp(6f))
        })
        val card = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16f), dp(16f), dp(16f), dp(16f)) }
        Themes.applyGlass(card)
        root.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16f) })

        // phiên bản đang dùng
        card.addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(TextView(a).apply { text = "Phiên bản đang dùng"; setTextColor(Color.WHITE); textSize = 15f }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(TextView(a).apply { text = "v" + Updater.currentVersion(a); setTextColor(Color.WHITE); textSize = 16f; setTypeface(typeface, Typeface.BOLD) })
        })
        tvStatus = TextView(a).apply { setTextColor(Color.parseColor("#B2EBF2")); textSize = 13.5f; setPadding(0, dp(6f), 0, 0) }
        card.addView(tvStatus)

        // có gì mới
        notesBox = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE
            setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
            ThemedGlass.apply(this, 16f, 0x14000A1E, 0f)
        }
        tvNotesTitle = TextView(a).apply { setTextColor(Color.WHITE); textSize = 14.5f; setTypeface(typeface, Typeface.BOLD) }
        tvNotes = TextView(a).apply { setTextColor(Color.parseColor("#E6FFFFFF")); textSize = 13.5f; setLineSpacing(dp(3f).toFloat(), 1f); setPadding(0, dp(6f), 0, 0) }
        notesBox.addView(tvNotesTitle); notesBox.addView(tvNotes)
        card.addView(notesBox, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12f) })

        // tiến trình tải
        progBox = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        prog = GlassProgress(a)
        tvPct = TextView(a).apply { setTextColor(Color.WHITE); textSize = 13f; gravity = Gravity.END; setPadding(0, dp(4f), dp(2f), 0) }
        progBox.addView(prog, LinearLayout.LayoutParams(-1, dp(14f)))
        progBox.addView(tvPct)
        card.addView(progBox, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14f) })

        // nút
        fun pill(t: String) = TextView(a).apply {
            text = t; setTextColor(Color.WHITE); textSize = 14f; setTypeface(typeface, Typeface.BOLD); gravity = Gravity.CENTER
            setPadding(dp(18f), dp(10f), dp(18f), dp(10f)); isClickable = true
            Themes.applyGlass(this, true)
        }
        btnCheck = pill("Kiểm tra cập nhật")
        btnUpdate = pill("Cập nhật ngay").apply {
            background = LiquidGlassDrawable(d, 40f, 0x662E93AA, -1, 1f).also { it.hostView = this }
            visibility = View.GONE
        }
        card.addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_HORIZONTAL
            addView(btnCheck)
            addView(btnUpdate, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(10f) })
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14f) })
        btnCheck.setOnClickListener { check(manual = true) }
        btnUpdate.setOnClickListener { startUpdate() }

        // tùy chọn
        fun sw(label: String, key: String, def: Boolean) = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6f), 0, 0)
            addView(TextView(a).apply { text = label; setTextColor(Color.WHITE); textSize = 14.5f }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(SwitchMaterial(a).apply {
                isChecked = Prefs.b(a, key, def)
                setOnCheckedChangeListener { _, v -> Prefs.sp(a).edit().putBoolean(key, v).apply() }
            })
        }
        card.addView(View(a).apply { setBackgroundColor(0x33FFFFFF) }, LinearLayout.LayoutParams(-1, dp(1f)).apply { topMargin = dp(14f); bottomMargin = dp(4f) })
        card.addView(sw("Tự kiểm tra khi mở app", "upd_auto", true))
        card.addView(sw("Chỉ tải khi có Wi-Fi", "upd_wifi", false))

        // dòng đánh dấu sản phẩm dưới cùng tab Cài đặt
        root.addView(TextView(a).apply {
            text = "Đồng hồ Thời tiết · v" + Updater.currentVersion(a)
            setTextColor(0xB3FFFFFF.toInt()); textSize = 13f; setTypeface(typeface, Typeface.BOLD); gravity = Gravity.CENTER
            letterSpacing = 0.04f
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10f) })
        root.addView(TextView(a).apply {
            setTextColor(0x80FFFFFF.toInt()); textSize = 12f; gravity = Gravity.CENTER
            // lá cờ Việt Nam nhỏ sau tên (vẽ bằng hình, máy nào cũng hiện giống nhau)
            val sb = android.text.SpannableStringBuilder("Thiết kế & phát triển bởi Thưởng Bắc Bling  ")
            androidx.core.content.ContextCompat.getDrawable(a, R.drawable.flag_vn)?.let { fl ->
                val h = (textSize * 0.82f).toInt(); fl.setBounds(0, 0, h * 3 / 2, h)
                val st = sb.length
                sb.append("\u00A0")
                sb.setSpan(android.text.style.ImageSpan(fl, android.text.style.DynamicDrawableSpan.ALIGN_BASELINE), st, st + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            text = sb
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(3f); bottomMargin = dp(28f) })

        showIdle()
    }

    private fun showIdle() {
        val r = latest
        if (r != null && Updater.compare(r.version, Updater.currentVersion(a)) > 0) showAvailable(r)
        else tvStatus.text = "Bấm \"Kiểm tra cập nhật\" để xem có bản mới không"
    }

    private fun showAvailable(r: Updater.Release) {
        tvStatus.text = "Đã có bản mới v${r.version}" + (if (r.size > 0) "  ·  %.1f MB".format(r.size / 1048576f) else "")
        tvNotesTitle.text = "Có gì mới trong v${r.version}"
        tvNotes.text = r.notes.ifBlank { "• Cải thiện và sửa lỗi" }
        notesBox.visibility = View.VISIBLE
        btnUpdate.visibility = View.VISIBLE
        btnUpdate.text = if (pendingFile != null) "Cài đặt ngay" else "Cập nhật ngay"
    }

    /** manual = người dùng bấm nút; false = tự kiểm tra khi mở app (im lặng nếu không có gì). */
    fun check(manual: Boolean) {
        if (busy) return
        busy = true
        if (manual) { tvStatus.text = "Đang kiểm tra…"; btnCheck.isEnabled = false; btnCheck.alpha = 0.6f }
        thread {
            val res = try { Result.success(Updater.fetchLatest()) } catch (e: Throwable) { Result.failure(e) }
            a.runOnUiThread {
                busy = false
                btnCheck.isEnabled = true; btnCheck.alpha = 1f
                Prefs.sp(a).edit().putLong("upd_last", System.currentTimeMillis()).apply()
                res.onSuccess { r ->
                    latest = r
                    if (Updater.compare(r.version, Updater.currentVersion(a)) > 0) {
                        showAvailable(r)
                        if (!manual && Prefs.s(a, "upd_skip", "") != r.version) askDialog(r)
                    } else {
                        notesBox.visibility = View.GONE; btnUpdate.visibility = View.GONE
                        tvStatus.text = "Bạn đang dùng bản mới nhất ✓"
                    }
                }
                res.onFailure { e -> if (manual) tvStatus.text = "Không kiểm tra được: " + (e.message ?: "kiểm tra kết nối mạng") }
            }
        }
    }

    /** Gọi khi mở app: tự kiểm tra tối đa 6 giờ một lần. */
    fun autoCheck() {
        if (!Prefs.b(a, "upd_auto", true)) return
        val last = Prefs.sp(a).getLong("upd_last", 0L)
        if (System.currentTimeMillis() - last < 6 * 3600_000L) return
        check(manual = false)
    }

    private fun startUpdate() {
        val r = latest ?: return
        pendingFile?.let { if (it.exists()) { install(it); return } }
        if (busy) return
        if (Prefs.b(a, "upd_wifi", false) && !Updater.onWifi(a)) {
            tvStatus.text = "Đang dùng dữ liệu di động. Bật Wi-Fi hoặc tắt \"Chỉ tải khi có Wi-Fi\" để tải."
            return
        }
        busy = true
        btnUpdate.isEnabled = false; btnUpdate.alpha = 0.6f; btnCheck.isEnabled = false; btnCheck.alpha = 0.6f
        progBox.visibility = View.VISIBLE; prog.set(0f); tvPct.text = "Đang tải… 0%"
        tvStatus.text = "Đang tải bản v${r.version}"
        thread {
            val res = try { Result.success(Updater.download(a, r) { p -> a.runOnUiThread { prog.set(p / 100f); tvPct.text = "Đang tải… $p%" } }) }
                      catch (e: Throwable) { Result.failure(e) }
            a.runOnUiThread {
                busy = false
                btnUpdate.isEnabled = true; btnUpdate.alpha = 1f; btnCheck.isEnabled = true; btnCheck.alpha = 1f
                res.onSuccess { f ->
                    tvPct.text = "Đã tải xong 100%"
                    pendingFile = f; btnUpdate.text = "Cài đặt ngay"
                    install(f)
                }
                res.onFailure { e ->
                    progBox.visibility = View.GONE
                    tvStatus.text = "Tải không thành công: " + (e.message ?: "lỗi mạng") + ". Bấm \"Cập nhật ngay\" để thử lại."
                }
            }
        }
    }

    private fun install(f: File) {
        if (!Updater.canInstall(a)) {
            pendingFile = f
            tvStatus.text = "Hãy bật \"Cho phép từ nguồn này\" rồi quay lại app, quá trình cài sẽ tự tiếp tục."
            Updater.openInstallPermission(a)
            return
        }
        tvStatus.text = "Bấm \"Cập nhật\" trên màn hình hệ thống để hoàn tất."
        try { Updater.install(a, f) } catch (e: Throwable) { tvStatus.text = "Không mở được trình cài đặt: " + e.message }
    }

    /** Quay lại app sau khi bật quyền cài: tự mở trình cài. */
    fun resume() {
        val f = pendingFile ?: return
        if (Updater.canInstall(a) && f.exists() && tvStatus.text.startsWith("Hãy bật")) install(f)
    }

    /** Hộp thoại báo có bản mới (kiểu kính tối đồng bộ app). */
    private fun askDialog(r: Updater.Release) {
        val card = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20f), dp(20f), dp(20f), dp(16f))
        }
        card.addView(TextView(a).apply { text = "Đã có bản mới v${r.version}"; textSize = 20f; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD) })
        card.addView(TextView(a).apply { text = "Bạn đang dùng v${Updater.currentVersion(a)}"; textSize = 12.5f; setTextColor(0xFFB2EBF2.toInt()); setPadding(0, dp(2f), 0, 0) })
        card.addView(TextView(a).apply {
            text = r.notes.ifBlank { "• Cải thiện và sửa lỗi" }; textSize = 14f; setTextColor(0xE6FFFFFF.toInt())
            setLineSpacing(dp(3f).toFloat(), 1f); maxLines = 10
            setPadding(dp(14f), dp(12f), dp(14f), dp(12f)); ThemedGlass.apply(this, 16f, 0x14000A1E, 0f)
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14f) })
        val dlg = android.app.Dialog(a)
        fun pill(t: String, primary: Boolean) = TextView(a).apply {
            text = t; textSize = 15f; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD); gravity = Gravity.CENTER
            setPadding(dp(20f), dp(11f), dp(20f), dp(11f)); isClickable = true
            ThemedGlass.apply(this, 24f, if (primary) 0x992E93AA.toInt() else 0, 3f)
        }
        val later = pill("Để sau", false).apply { setOnClickListener { Prefs.sp(a).edit().putString("upd_skip", r.version).apply(); dlg.dismiss() } }
        val now = pill("Cập nhật ngay", true).apply { setOnClickListener { dlg.dismiss(); startUpdate() } }
        card.addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END
            addView(later); addView(now, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(10f) })
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18f) })
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        dlg.setContentView(android.widget.FrameLayout(a).apply { setPadding(dp(4f), dp(4f), dp(4f), dp(12f)); clipToPadding = false; addView(card) })
        ThemedGlass.dialog(dlg, card)
        dlg.window?.apply {
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            setLayout((a.resources.displayMetrics.widthPixels * 0.9f).toInt(), android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
            setDimAmount(0.65f)
        }
        dlg.show()
    }
}

/** Thanh tiến trình kiểu kính: rãnh mờ + phần đã tải chuyển màu xanh–tím, có vệt sáng. */
class GlassProgress(c: android.content.Context) : View(c) {
    private var v = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    fun set(f: Float) { v = f.coerceIn(0f, 1f); invalidate() }
    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val r = h / 2f
        p.shader = null; p.style = Paint.Style.FILL; p.color = 0x26FFFFFF
        cv.drawRoundRect(0f, 0f, w, h, r, r, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f * resources.displayMetrics.density; p.color = 0x55FFFFFF
        cv.drawRoundRect(0.6f, 0.6f, w - 0.6f, h - 0.6f, r, r, p)
        val fw = maxOf(h, w * v)
        if (v > 0f) {
            p.style = Paint.Style.FILL
            p.shader = LinearGradient(0f, 0f, w, 0f, 0xFF4FC3F7.toInt(), 0xFF7A5CFF.toInt(), Shader.TileMode.CLAMP)
            cv.drawRoundRect(0f, 0f, fw, h, r, r, p)
            p.shader = LinearGradient(0f, 0f, 0f, h, 0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
            cv.drawRoundRect(1f, 1f, fw - 1f, h * 0.55f, r, r, p)
        }
        p.shader = null
    }
}
