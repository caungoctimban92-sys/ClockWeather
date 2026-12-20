package com.example.clockweather

import android.Manifest
import android.app.DatePickerDialog
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import java.util.Calendar

/** Trang Lịch kiểu mới: lưới tháng (dương + âm), thẻ chi tiết ngày, nút Về hôm nay / Thêm sự kiện. */
class CalPane(private val a: MainActivity) {
    private val today = Calendar.getInstance()
    private var vy = today.get(Calendar.YEAR)
    private var vm = today.get(Calendar.MONTH)          // tháng đang xem 0..11
    private var sy = vy; private var sm = vm; private var sd = today.get(Calendar.DAY_OF_MONTH)  // ngày đang chọn
    private var yearMode = false
    private var dayExpanded = false
    private var upExpanded = false
    private var dayMode = Prefs.b(a, "cal_day", true)       // true = Lịch ngày (Vạn Niên), false = Lịch tháng
    private val dayPage = DayPage(a)

    private val GOLD = Color.parseColor("#FFE08A")
    private val RED = Color.parseColor("#FF8A80")
    private val DOT_NEW = Color.parseColor("#F5F5F5")
    private val DOT_FULL = Color.parseColor("#FFD54F")
    private val DOT_EVT = Color.parseColor("#FFAB91")
    private val DOW = arrayOf("Chủ nhật", "Thứ hai", "Thứ ba", "Thứ tư", "Thứ năm", "Thứ sáu", "Thứ bảy")

    private fun dp(v: Int) = (v * a.resources.displayMetrics.density).toInt()
    private fun <T : View> f(id: Int): T = a.findViewById(id)

    fun init() {
        f<Button>(R.id.btnPrev).setOnClickListener { step(-1) }
        f<Button>(R.id.btnNext).setOnClickListener { step(1) }
        f<TextView>(R.id.tvMonth).setOnClickListener { yearMode = !yearMode; refresh() }
        f<Button>(R.id.btnToday).setOnClickListener {
            val t = Calendar.getInstance()
            vy = t.get(Calendar.YEAR); vm = t.get(Calendar.MONTH)
            sy = vy; sm = vm; sd = t.get(Calendar.DAY_OF_MONTH)
            yearMode = false; refresh()
        }
        f<Button>(R.id.btnAddEvent).setOnClickListener { showAddDialog() }
        f<View>(R.id.cardDay).setOnClickListener { dayExpanded = !dayExpanded; buildCard() }
        f<View>(R.id.tvModeDay).setOnClickListener { setMode(true) }
        f<View>(R.id.tvModeMonth).setOnClickListener { setMode(false) }
        glassBg(f(R.id.segCal), 40f)
        // vuốt trái/phải để lật ngày
        val gd = android.view.GestureDetector(a, object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: android.view.MotionEvent?, e2: android.view.MotionEvent, vx: Float, vy2: Float): Boolean {
                if (e1 == null || !dayMode || yearMode) return false
                val dx = e2.x - e1.x; val dy = e2.y - e1.y
                if (Math.abs(dx) > dp(80) && Math.abs(dx) > Math.abs(dy) * 1.6f && Math.abs(vx) > 600f) { moveDay(if (dx < 0) 1 else -1); return true }
                return false
            }
        })
        f<View>(R.id.scrollDayIn).setOnTouchListener { _, ev -> gd.onTouchEvent(ev); false }
        applyModeUi()
    }

    private fun setMode(day: Boolean) {
        dayMode = day; yearMode = false
        Prefs.sp(a).edit().putBoolean("cal_day", day).apply()
        applyModeUi(); refresh()
    }

    private fun applyModeUi() {
        val den = a.resources.displayMetrics.density
        val on = f<TextView>(if (dayMode) R.id.tvModeDay else R.id.tvModeMonth)
        val off = f<TextView>(if (dayMode) R.id.tvModeMonth else R.id.tvModeDay)
        on.background = LiquidGlassDrawable(den, 40f, 0x6678B8FF, -1, 1f); on.setTextColor(Color.WHITE)
        off.background = null; off.setTextColor(Color.parseColor("#CCFFFFFF"))
    }

    private fun moveDay(dir: Int) {
        val host = f<FrameLayout>(R.id.scrollDay); val sc = f<ScrollView>(R.id.scrollDayIn)
        val snap: android.graphics.Bitmap? = try {
            if (sc.width > 0 && sc.height > 0) android.graphics.Bitmap.createBitmap(sc.width, sc.height, android.graphics.Bitmap.Config.ARGB_8888).also {
                val cv = android.graphics.Canvas(it)
                // kiểu Clear: các khung trong suốt → vẽ nền app vào ảnh chụp trước, để trang lật không nhìn xuyên thấy trang mới
                if (GlassStyle.clear) try {
                    val bg = a.findViewById<View>(R.id.appBg)
                    val p1 = IntArray(2); val p2 = IntArray(2); sc.getLocationOnScreen(p1); bg.getLocationOnScreen(p2)
                    cv.save(); cv.translate((p2[0] - p1[0]).toFloat(), (p2[1] - p1[1]).toFloat()); bg.draw(cv); cv.restore()
                    cv.drawColor(Color.argb(10 * 255 / 100, 0, 0, 0))
                } catch (e: Throwable) { }
                sc.draw(cv)
            } else null
        } catch (e: Throwable) { null }
        val c = Calendar.getInstance().apply { clear(); set(sy, sm, sd, 12, 0); add(Calendar.DAY_OF_MONTH, dir) }
        sy = c.get(Calendar.YEAR); sm = c.get(Calendar.MONTH); sd = c.get(Calendar.DAY_OF_MONTH)
        vy = sy; vm = sm
        refresh()
        if (snap != null) try { flip(host, snap, dir) } catch (e: Throwable) { }
    }

    /** Hiệu ứng lật trang chéo từ góc dưới, mép giấy cuộn cong, mờ dần (xem CurlView). */
    private fun flip(host: FrameLayout, bmp: android.graphics.Bitmap, dir: Int) {
        val den = a.resources.displayMetrics.density
        val cv = CurlView(a, bmp, dir, den).apply {
            layoutParams = FrameLayout.LayoutParams(bmp.width, bmp.height)
            elevation = 30f * den
        }
        host.addView(cv)
        val an = android.animation.ValueAnimator.ofFloat(0f, 1f)
        an.duration = 750
        an.interpolator = android.view.animation.AccelerateDecelerateInterpolator()
        an.addUpdateListener { v -> cv.t = v.animatedValue as Float; cv.invalidate() }
        an.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) { host.removeView(cv) }
        })
        an.start()
    }

    private fun step(dir: Int) {
        if (yearMode) { a.calYear += dir; a.buildYear(); return }
        if (dayMode) { vm += dir; if (vm < 0) { vm = 11; vy-- } else if (vm > 11) { vm = 0; vy++ }
            val mx = Calendar.getInstance().apply { clear(); set(vy, vm, 1, 12, 0) }.getActualMaximum(Calendar.DAY_OF_MONTH)
            sy = vy; sm = vm; sd = minOf(sd, mx); refresh(); return }
        vm += dir
        if (vm < 0) { vm = 11; vy-- } else if (vm > 11) { vm = 0; vy++ }
        refresh()
    }

    fun refresh() {
        f<View>(R.id.scrollYear).visibility = if (yearMode) View.VISIBLE else View.GONE
        f<View>(R.id.scrollMonth).visibility = if (yearMode || dayMode) View.GONE else View.VISIBLE
        f<View>(R.id.scrollDay).visibility = if (!yearMode && dayMode) View.VISIBLE else View.GONE
        if (yearMode) { a.buildYear(); return }
        f<TextView>(R.id.tvMonth).text = if (dayMode) "Tháng ${vm + 1} · $vy" else "Tháng ${vm + 1}/$vy"
        if (dayMode) { dayPage.build(f(R.id.llDay), sy, sm + 1, sd); return }
        buildGrid(); buildCard()
    }

    // ---------- lưới tháng ----------
    private fun buildGrid() {
        val grid = f<GridLayout>(R.id.gridMonth)
        grid.removeAllViews()
        val mon = Prefs.b(a, "wk_mon", true)
        val showL = Prefs.b(a, "lunar_on", true)
        val showH = Prefs.b(a, "hol_on", true)
        val showE = Prefs.b(a, "ev_on", false) && Events.hasPerm(a)
        val phone: Map<Int, List<String>> = if (showE) Events.byDay(a, vy, vm) else emptyMap()
        val mine = MyEvents.byDay(a, vy, vm)

        val heads = if (mon) listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN") else listOf("CN", "T2", "T3", "T4", "T5", "T6", "T7")
        heads.forEachIndexed { i, h ->
            grid.addView(TextView(a).apply {
                text = h; gravity = Gravity.CENTER; textSize = 13f
                setTextColor(Color.parseColor("#CCFFFFFF")); setPadding(0, dp(4), 0, dp(8))
                layoutParams = GridLayout.LayoutParams(GridLayout.spec(0), GridLayout.spec(i, 1f)).apply { width = 0 }
            })
        }
        val first = Calendar.getInstance().apply { clear(); set(vy, vm, 1, 12, 0) }
        val dow = first.get(Calendar.DAY_OF_WEEK)
        val offset = if (mon) (dow + 5) % 7 else dow - 1
        val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)

        for (d in 1..first.getActualMaximum(Calendar.DAY_OF_MONTH)) {
            val idx = offset + d - 1
            val l = LunarCalendar.convert(d, vm + 1, vy)
            val hol = if (showH) Holidays.list(d, vm + 1, vy, l) else emptyList()
            val hasEvt = mine.containsKey(d) || phone.containsKey(d)
            val dotColor = when {
                hasEvt -> DOT_EVT
                l.day == 15 -> DOT_FULL
                l.day == 1 -> DOT_NEW
                else -> Color.TRANSPARENT
            }
            val isSun = idx % 7 == (if (mon) 6 else 0)
            val numColor = when {
                hol.any { Holidays.isOff(it) } -> RED
                isSun -> GOLD
                hol.isNotEmpty() -> GOLD
                else -> Color.WHITE
            }
            var lunarTxt = if (!showL) "" else if (l.day == 1) "${l.day}/${l.month}" else "${l.day}"
            // giao diện Tết: ô Tết đỏ, ô Giao thừa / Rằm vàng, ghi "Mùng 1 Tết", "29 Tết", "Rằm 15" (theo ảnh mẫu)
            val tet = Tet.on
            val tetDay = tet && !l.leap && l.month == 1 && l.day in 1..2
            val eve = tet && run {
                val nx = Calendar.getInstance().apply { clear(); set(vy, vm, d, 12, 0); add(Calendar.DAY_OF_MONTH, 1) }
                val ln = LunarCalendar.convert(nx.get(Calendar.DAY_OF_MONTH), nx.get(Calendar.MONTH) + 1, nx.get(Calendar.YEAR))
                ln.month == 1 && ln.day == 1 && !ln.leap
            }
            val full = tet && l.day == 15
            if (tet && showL) lunarTxt = when { tetDay -> "Mùng ${l.day} Tết"; eve -> "${l.day} Tết"; full -> "Rằm 15"; else -> lunarTxt }

            val sb = SpannableStringBuilder()
            sb.append("$d")
            if (!Tet.on) sb.setSpan(ForegroundColorSpan(numColor), 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.append("\n")
            val s1 = sb.length
            sb.append(if (lunarTxt.isEmpty()) " " else lunarTxt)
            sb.setSpan(RelativeSizeSpan(if (lunarTxt.length > 6) 0.5f else 0.6f), s1, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (!Tet.on) sb.setSpan(ForegroundColorSpan(Color.parseColor("#D9FFFFFF")), s1, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.append("\n")
            val s2 = sb.length
            sb.append("●")
            sb.setSpan(RelativeSizeSpan(0.4f), s2, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.setSpan(ForegroundColorSpan(dotColor), s2, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

            val isSel = (vy == sy && vm == sm && d == sd)
            val isToday = (vy == today.get(Calendar.YEAR) && vm == today.get(Calendar.MONTH) && d == today.get(Calendar.DAY_OF_MONTH))
            val tetKind = when {
                !tet -> -1
                isSel || tetDay -> Tet.SURF_RED
                eve || full -> Tet.SURF_YELLOW
                else -> -1
            }
            if (tet) {
                // chữ trên ô: trắng trên ô đỏ, đỏ trên ô Giao thừa, nâu ở các ô khác (Chủ nhật cũng nâu như ảnh mẫu)
                val nc = when {
                    tetKind == Tet.SURF_RED -> Color.WHITE
                    eve -> Tet.RED_TXT
                    hol.any { Holidays.isOff(it) } -> Tet.RED_TXT
                    hol.isNotEmpty() -> Tet.GOLD_TXT
                    else -> Tet.BROWN
                }
                sb.setSpan(ForegroundColorSpan(nc), 0, "$d".length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(ForegroundColorSpan(if (tetKind == Tet.SURF_RED) 0xFFFFE9D0.toInt() else if (eve) Tet.RED_TXT else Tet.BROWN2), s1, s1 + (if (lunarTxt.isEmpty()) 1 else lunarTxt.length), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            val cell = TextView(a).apply {
                text = sb; gravity = Gravity.CENTER; textSize = 18f; typeface = medium
                setLineSpacing(0f, 0.95f)
                setPadding(0, dp(4), 0, dp(2))
                if (tet) {
                    if (tetKind >= 0) background = TetDrawable(a.resources.displayMetrics.density, 14f, tetKind)
                    else if (isToday) background = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(Color.TRANSPARENT); setStroke(dp(1), 0xAAB07A50.toInt()) }
                } else if (GlassStyle.webgl && (isSel || isToday)) {
                    background = if (isSel) LiquidGlassDrawable(a.resources.displayMetrics.density, 14f, 0x885A7CFF.toInt(), -1, 1f) else LiquidGlassDrawable(a.resources.displayMetrics.density, 14f, 0x08FFFFFF, -1, 0f)
                } else if (isSel) background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat(); setColor(Color.parseColor("#885A7CFF")); setStroke(dp(1), Color.parseColor("#F3D98B"))
                } else if (isToday) background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat(); setColor(Color.TRANSPARENT); setStroke(dp(1), Color.parseColor("#88FFFFFF"))
                }
                layoutParams = GridLayout.LayoutParams(GridLayout.spec(1 + idx / 7), GridLayout.spec(idx % 7, 1f)).apply {
                    width = 0; if (tet) setMargins(dp(2), dp(2), dp(2), dp(2)) else setMargins(dp(1), dp(1), dp(1), dp(1))
                }
                setOnClickListener { sy = vy; sm = vm; sd = d; buildGrid(); buildCard() }
            }
            grid.addView(cell)
        }

        // chú thích
        val lg = SpannableStringBuilder()
        fun legend(color: Int, label: String) {
            val st = lg.length; lg.append("●"); lg.setSpan(ForegroundColorSpan(color), st, lg.length, 0)
            lg.append(" $label    ")
        }
        legend(DOT_NEW, "Mùng 1"); legend(DOT_FULL, "Rằm"); legend(DOT_EVT, "Có sự kiện")
        f<TextView>(R.id.tvLegend).apply { text = lg; setTextColor(Color.parseColor("#CCFFFFFF")) }
    }

    // ---------- thẻ chi tiết ngày ----------
    private fun chip(text: String, textColor: Int, stroke: Int): TextView = TextView(a).apply {
        this.text = text; setTextColor(textColor); textSize = 13f; setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(12), dp(5), dp(12), dp(5))
        background = GradientDrawable().apply {
            cornerRadius = dp(18).toFloat(); setColor(Color.parseColor("#55000000")); setStroke(dp(1), stroke)
        }
        layoutParams = LinearLayout.LayoutParams(-2, -2).apply { setMargins(0, 0, dp(8), dp(6)) }
    }

    private fun labelValue(label: String, value: String): CharSequence {
        val sb = SpannableStringBuilder("$label $value")
        sb.setSpan(StyleSpan(Typeface.BOLD), 0, label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(ForegroundColorSpan(Color.WHITE), 0, label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(ForegroundColorSpan(Color.parseColor("#E6FFFFFF")), label.length, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return sb
    }

    private fun buildCard() {
        val c = Calendar.getInstance().apply { clear(); set(sy, sm, sd, 12, 0) }
        val l = LunarCalendar.convert(sd, sm + 1, sy)
        val info = DayInfo.of(sd, sm + 1, sy, l)

        f<TextView>(R.id.tvDayTitle).text = "${DOW[c.get(Calendar.DAY_OF_WEEK) - 1]}, $sd/${sm + 1}/$sy" + (if (dayExpanded) "  ▴" else "  ▾")

        val lun = "${l.day}/${l.month}${if (l.leap) " nhuận" else ""}"
        val sb = SpannableStringBuilder("Âm lịch: $lun, năm ${LunarCalendar.canChi(l.year)}")
        sb.setSpan(StyleSpan(Typeface.BOLD), 9, 9 + lun.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        f<TextView>(R.id.tvDayLunar).text = sb
        f<TextView>(R.id.tvDayCanChi).text = "Ngày ${info.dayCanChi}, tháng ${info.monthCanChi}"

        val chips = f<LinearLayout>(R.id.llChips)
        chips.removeAllViews()
        val r1 = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        val ratingColor = when (info.rating) { "Ngày tốt" -> "#A5F3C8"; "Ngày xấu" -> "#FFB4A8"; else -> "#E6FFFFFF" }
        r1.addView(chip(info.rating, Color.parseColor(ratingColor), Color.parseColor("#44FFFFFF")))
        if (info.hoangDao) r1.addView(chip("Hoàng đạo: ${info.star}", Color.parseColor("#7FF0D2"), Color.parseColor("#7FF0D2")))
        else r1.addView(chip("Hắc đạo: ${info.star}", Color.parseColor("#FFB4A8"), Color.parseColor("#88FFB4A8")))
        chips.addView(r1)
        val r2 = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        r2.addView(chip("Trực ${info.truc}", Color.parseColor("#E6FFFFFF"), Color.parseColor("#44FFFFFF")))
        chips.addView(r2)

        f<TextView>(R.id.tvGood).text = labelValue("Hợp việc:", info.good)
        f<TextView>(R.id.tvBad).text = labelValue("Nên tránh:", info.bad)
        f<View>(R.id.llChips).visibility = if (dayExpanded) View.VISIBLE else View.GONE
        f<View>(R.id.tvBad).visibility = if (dayExpanded) View.VISIBLE else View.GONE

        // lễ + sự kiện
        val notes = f<LinearLayout>(R.id.llNotes)
        notes.removeAllViews()
        fun line(text: String, color: Int): TextView = TextView(a).apply {
            this.text = text; setTextColor(color); textSize = 14f; setPadding(0, dp(3), 0, dp(3))
        }
        if (Prefs.b(a, "hol_on", true)) {
            Holidays.list(sd, sm + 1, sy, l).forEach { notes.addView(line("🎉 $it", GOLD)) }
        }
        MyEvents.on(a, sd, sm + 1, sy, l).forEach { e ->
            notes.addView(line("📌 ${e.title}" + (if (e.lunar) " (âm lịch)" else "") + "  ✕", DOT_EVT).apply {
                setOnClickListener {
                    AlertDialog.Builder(a).setTitle("Xóa sự kiện?").setMessage(e.title)
                        .setPositiveButton("Xóa") { _, _ -> MyEvents.remove(a, e.id); Reminders.scheduleNext(a); try { MonthWidget.updateAll(a) } catch (x: Throwable) { }; refresh() }
                        .setNegativeButton("Hủy", null).show()
                }
            })
        }
        if (Prefs.b(a, "ev_on", false) && Events.hasPerm(a)) {
            Events.byDay(a, sy, sm)[sd]?.forEach { notes.addView(line("📅 $it", Color.parseColor("#E6FFFFFF"))) }
        }
        try { buildUpcoming() } catch (e: Throwable) { }
    }

    // ---------- Dịp sắp tới + Sự kiện sắp tới ----------
    private data class Up(val c: Calendar, val title: String, val lunar: String, val major: Boolean)

    private fun collectUpcoming(max: Int): List<Up> {
        val out = ArrayList<Up>()
        val hol = Prefs.b(a, "hol_on", true)
        val c = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }
        var n = 0
        while (n < 400 && out.size < max) {
            val d = c.get(Calendar.DAY_OF_MONTH); val m = c.get(Calendar.MONTH) + 1; val y = c.get(Calendar.YEAR)
            val l = LunarCalendar.convert(d, m, y)
            val lun = "${l.day} tháng ${l.month}${if (l.leap) " nhuận" else ""}, năm ${LunarCalendar.canChi(l.year)}"
            var any = false
            if (hol) {
                for (h in Holidays.list(d, m, y, l)) { out.add(Up(c.clone() as Calendar, h, lun, true)); any = true }
                if (!any && !l.leap && (l.day == 1 || l.day == 15)) out.add(Up(c.clone() as Calendar, if (l.day == 1) "Mùng 1 âm lịch" else "Ngày rằm", lun, false))
            }
            MyEvents.on(a, d, m, y, l).forEach { out.add(Up(c.clone() as Calendar, it.title, lun, true)) }
            c.add(Calendar.DAY_OF_MONTH, 1); n++
        }
        return out
    }

    private fun glassBg(v: View, rad: Float, tint: Int = 0) {
        val den = a.resources.displayMetrics.density
        v.background = LiquidGlassDrawable(den, rad, tint)
        v.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, o: android.graphics.Outline) {
                o.setRoundRect(0, 0, view.width, view.height, minOf(rad * den, minOf(view.width, view.height) / 2f)); o.alpha = 0.5f
            }
        }
        v.elevation = 6f * den
    }

    private fun openDay(c: Calendar) {
        sy = c.get(Calendar.YEAR); sm = c.get(Calendar.MONTH); sd = c.get(Calendar.DAY_OF_MONTH)
        vy = sy; vm = sm; yearMode = false
        refresh()
        try { f<ScrollView>(R.id.scrollMonth).smoothScrollTo(0, 0) } catch (e: Throwable) { }
    }

    private fun buildUpcoming() {
        val box = f<LinearLayout>(R.id.llUpcoming); box.removeAllViews()
        val all = collectUpcoming(if (upExpanded) 16 else 8)
        if (all.isEmpty()) return
        val dateFull = { c: Calendar -> "${Vn.days[c.get(Calendar.DAY_OF_WEEK) - 1]}, %02d/%02d/%04d".format(c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR)) }
        // ----- Dịp sắp tới -----
        val big = all.firstOrNull { it.major }
        if (big != null) {
            val card = LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(9), dp(14), dp(9))
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2); bottomMargin = dp(8) }
                isClickable = true; setOnClickListener { openDay(big.c) }
            }
            glassBg(card, 30f, 0x88B0303A.toInt())
            if (Tet.on) (card.background as? LiquidGlassDrawable)?.tetOverride = Tet.SURF_CREAM   // giao diện Tết: thẻ "Dịp sắp tới" màu kem như ảnh mẫu
            val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
            col.addView(TextView(a).apply { text = "DỊP SẮP TỚI"; textSize = 10f; setTextColor(0xFFFFE1C8.toInt()); setTypeface(typeface, Typeface.BOLD); letterSpacing = 0.1f })
            col.addView(TextView(a).apply { text = big.title; textSize = 19f; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD); setPadding(0, dp(1), 0, dp(2)) })
            col.addView(TextView(a).apply { text = dateFull(big.c); textSize = 12.5f; setTextColor(0xFFFFF0E6.toInt()) })
            col.addView(TextView(a).apply { text = big.lunar; textSize = 11f; setTextColor(0xFFFFD7BE.toInt()) })
            card.addView(col)
            card.addView(ImageView(a).apply { setImageResource(R.drawable.ic_i_star); layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)); setPadding(dp(6), dp(6), dp(6), dp(6)); glassBg(this, 20f, 0x33FFFFFF) })
            box.addView(card)
        }
        // ----- Sự kiện sắp tới -----
        val list = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(9), dp(14), dp(8))
            layoutParams = LinearLayout.LayoutParams(-1, -2)
        }
        glassBg(list, 30f)
        val head = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val ht = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        ht.addView(TextView(a).apply { text = "Sự kiện sắp tới"; textSize = 16f; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD) })
        val t0 = Calendar.getInstance()
        ht.addView(TextView(a).apply { text = "Từ %02d/%02d/%04d · chạm một dịp để mở ngày".format(t0.get(Calendar.DAY_OF_MONTH), t0.get(Calendar.MONTH) + 1, t0.get(Calendar.YEAR)); textSize = 10.5f; setTextColor(0xFFB2EBF2.toInt()); setPadding(0, dp(1), 0, 0) })
        head.addView(ht)
        head.addView(androidx.appcompat.widget.AppCompatButton(a).apply {
            text = if (upExpanded) "Thu gọn" else "Xem thêm"; textSize = 12f; setAllCaps(false); setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD)
            minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0; setPadding(dp(12), dp(6), dp(12), dp(6))
            Themes.applyGlass(this, true)
            setOnClickListener { upExpanded = !upExpanded; buildUpcoming() }
        })
        list.addView(head)
        val rows = if (upExpanded) all.take(16) else all.take(4)
        for ((i, u) in rows.withIndex()) {
            val row = LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(if (i == 0) 8 else 2) }
                setPadding(0, dp(3), 0, dp(3)); isClickable = true; setOnClickListener { openDay(u.c) }
            }
            val dbox = LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(12) }
            }
            glassBg(dbox, 12f, 0x22FFFFFF)
            dbox.addView(TextView(a).apply { text = "${u.c.get(Calendar.DAY_OF_MONTH)}"; textSize = 16f; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD); gravity = Gravity.CENTER; includeFontPadding = false })
            dbox.addView(TextView(a).apply { text = "Th%02d".format(u.c.get(Calendar.MONTH) + 1); textSize = 10f; setTextColor(0xFFD7EBFA.toInt()); gravity = Gravity.CENTER })
            row.addView(dbox)
            val tx = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
            tx.addView(TextView(a).apply { text = u.title; textSize = 14f; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD) })
            tx.addView(TextView(a).apply { text = u.lunar; textSize = 11f; setTextColor(0xFFBFD7F0.toInt()) })
            row.addView(tx)
            row.addView(TextView(a).apply { text = "›"; textSize = 20f; setTextColor(0xCCFFFFFF.toInt()) })
            list.addView(row)
            if (i < rows.size - 1) list.addView(View(a).apply { setBackgroundColor(0x22FFFFFF); layoutParams = LinearLayout.LayoutParams(-1, dp(1)).apply { marginStart = dp(56) } })
        }
        list.addView(TextView(a).apply { text = "Tiết khí tính gần đúng. Ngày lễ không đồng nghĩa lịch nghỉ chính thức."; textSize = 10f; setTextColor(0xFFBFD7F0.toInt()); gravity = Gravity.CENTER; setPadding(0, dp(6), 0, 0) })
        box.addView(list)
    }


    // ---------- hộp thoại thêm sự kiện (giao diện kính tối, đồng bộ với app) ----------
    private fun fieldBg(fill: Int = 0x1FFFFFFF, stroke: Int = 0x33FFFFFF, rad: Int = 16) = GradientDrawable().apply {
        cornerRadius = dp(rad).toFloat(); setColor(fill); setStroke(dp(1), stroke)
    }

    private fun glassAdapter(items: List<String>) = object : ArrayAdapter<String>(a, android.R.layout.simple_spinner_item, items) {
        init { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        override fun getView(pos: Int, cv: View?, parent: android.view.ViewGroup): View =
            (super.getView(pos, cv, parent) as TextView).apply { setTextColor(Color.WHITE); textSize = 16f; setPadding(0, 0, 0, 0) }
        override fun getDropDownView(pos: Int, cv: View?, parent: android.view.ViewGroup): View =
            (super.getDropDownView(pos, cv, parent) as TextView).apply {
                setTextColor(Color.WHITE); textSize = 15f; setPadding(dp(16), dp(12), dp(16), dp(12)); setBackgroundColor(Color.TRANSPARENT)
            }
    }

    /** Ô chọn kiểu kính: Spinner trong khung bo tròn + mũi tên ▾. */
    private fun glassSpinner(items: List<String>): Pair<FrameLayout, Spinner> {
        val sp = Spinner(a, Spinner.MODE_DROPDOWN).apply {
            adapter = glassAdapter(items); background = null
            setPadding(dp(14), dp(13), dp(36), dp(13))
            setPopupBackgroundDrawable(fieldBg(0xF21C2A52.toInt(), 0x44FFFFFF, 16))
            dropDownVerticalOffset = dp(4)
        }
        val box = FrameLayout(a).apply { ThemedGlass.apply(this, 16f, 0x14000A1E, 0f) }
        box.addView(sp, FrameLayout.LayoutParams(-1, -2))
        box.addView(TextView(a).apply { text = "▾"; textSize = 16f; setTextColor(0xCCFFFFFF.toInt()) },
            FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.CENTER_VERTICAL).apply { marginEnd = dp(14) })
        return box to sp
    }

    private fun showAddDialog() {
        val accent = Themes.accent(a)
        val card = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(20), dp(20), dp(16))
        }
        fun gap(h: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(h) }
        fun label(t: String) = TextView(a).apply {
            text = t; textSize = 12.5f; setTextColor(0xFFBFD7F0.toInt()); setTypeface(typeface, Typeface.BOLD)
            layoutParams = gap(14); setPadding(dp(4), 0, 0, dp(6))
        }

        card.addView(TextView(a).apply { text = "Sự kiện mới"; textSize = 22f; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD) })
        card.addView(TextView(a).apply { text = "Ngày giỗ, sinh nhật, kỷ niệm… sẽ được nhắc tự động"; textSize = 12f; setTextColor(0xFFB2EBF2.toInt()); setPadding(0, dp(2), 0, 0) })

        val etTitle = EditText(a).apply {
            hint = "Ví dụ: Giỗ ông nội"; setSingleLine(true); textSize = 16f
            setTextColor(Color.WHITE); setHintTextColor(0x80FFFFFF.toInt())
            setPadding(dp(14), dp(13), dp(14), dp(13)); ThemedGlass.apply(this, 16f, 0x14000A1E, 0f)
        }
        val (typeBox, spType) = glassSpinner(listOf("Dương lịch", "Âm lịch (lặp hằng năm)"))
        var py = sy; var pm = sm; var pd = sd
        val btnDate = TextView(a).apply {
            textSize = 16f; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD); gravity = Gravity.CENTER
            setPadding(dp(14), dp(13), dp(14), dp(13)); isClickable = true
            ThemedGlass.apply(this, 16f, 0x4D2E93AA, 0f)
        }
        fun dateText(): String {
            val lunar = spType.selectedItemPosition == 1
            return "📅  " + if (lunar) {
                val l = LunarCalendar.convert(pd, pm + 1, py)
                "%02d/%02d/%04d  (âm lịch ${l.day}/${l.month})".format(pd, pm + 1, py)
            } else "%02d/%02d/%04d".format(pd, pm + 1, py)
        }
        btnDate.text = dateText()
        btnDate.setOnClickListener {
            DatePickerDialog(a, android.R.style.Theme_Material_Dialog_Alert,
                { _, y, m, d -> py = y; pm = m; pd = d; btnDate.text = dateText() }, py, pm, pd).show()
        }
        val swRepeat = Switch(a).apply {
            val st = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
            thumbTintList = android.content.res.ColorStateList(st, intArrayOf(accent, 0xFFE0E0E0.toInt()))
            trackTintList = android.content.res.ColorStateList(st, intArrayOf(accent and 0x88FFFFFF.toInt(), 0x55FFFFFF))
        }
        val repeatRow = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(8), dp(8)); layoutParams = gap(14)
            ThemedGlass.apply(this, 16f, 0x14000A1E, 0f)
            addView(TextView(a).apply { text = "Lặp lại hằng năm"; textSize = 16f; setTextColor(Color.WHITE); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
            addView(swRepeat)
            setOnClickListener { if (swRepeat.isEnabled) swRepeat.toggle() }
        }
        spType.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                if (pos == 1) { swRepeat.isChecked = true; swRepeat.isEnabled = false } else swRepeat.isEnabled = true
                repeatRow.alpha = if (swRepeat.isEnabled) 1f else 0.6f
                btnDate.text = dateText()
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        val remindItems = listOf("Không nhắc", "Đúng ngày", "Trước 1 ngày", "Trước 3 ngày", "Trước 7 ngày")
        val remindDays = intArrayOf(-1, 0, 1, 3, 7)
        val (remindBox, spRemind) = glassSpinner(remindItems)
        spRemind.setSelection(1)

        card.addView(label("Tên sự kiện").apply { layoutParams = gap(18) }); card.addView(etTitle)
        card.addView(label("Loại ngày")); card.addView(typeBox)
        card.addView(label("Ngày")); card.addView(btnDate)
        card.addView(repeatRow)
        card.addView(label("Nhắc trước")); card.addView(remindBox)

        fun pill(t: String, primary: Boolean) = TextView(a).apply {
            text = t; textSize = 15f; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD); gravity = Gravity.CENTER
            setPadding(dp(20), dp(11), dp(20), dp(11)); isClickable = true
            ThemedGlass.apply(this, 24f, if (primary) 0x992E93AA.toInt() else 0, 3f)
        }
        val btnCancel = pill("Hủy", false)
        val btnSave = pill("Lưu sự kiện", true)
        card.addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END; layoutParams = gap(22)
            addView(btnCancel)
            addView(btnSave, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(10) })
        })

        val dlg = android.app.Dialog(a)
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        dlg.setContentView(ScrollView(a).apply {
            isFillViewport = true; overScrollMode = View.OVER_SCROLL_NEVER; clipToPadding = false
            setPadding(dp(4), dp(4), dp(4), dp(12)); addView(card)
        })
        ThemedGlass.dialog(dlg, card)
        dlg.window?.apply {
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            setLayout((a.resources.displayMetrics.widthPixels * 0.9f).toInt(), android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
            setDimAmount(0.65f)
        }
        btnCancel.setOnClickListener { dlg.dismiss() }
        run {
            btnSave.setOnClickListener {
                val title = etTitle.text.toString().trim()
                if (title.isEmpty()) { etTitle.error = "Nhập tên sự kiện"; return@setOnClickListener }
                val lunar = spType.selectedItemPosition == 1
                val remind = remindDays[spRemind.selectedItemPosition]
                val ev: MyEvent = if (lunar) {
                    val l = LunarCalendar.convert(pd, pm + 1, py)
                    MyEvent(System.currentTimeMillis(), title, true, l.day, l.month, l.year, true, remind)
                } else MyEvent(System.currentTimeMillis(), title, false, pd, pm + 1, py, swRepeat.isChecked, remind)
                MyEvents.add(a, ev)
                try { MonthWidget.updateAll(a) } catch (e: Throwable) { }
                if (remind >= 0 && Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(a, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    a.askNotifications()
                Reminders.scheduleNext(a)
                sy = py; sm = pm; sd = pd; vy = py; vm = pm; yearMode = false
                dlg.dismiss(); refresh()
            }
        }
        dlg.show()
    }
}
