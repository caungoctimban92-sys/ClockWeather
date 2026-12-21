package com.example.clockweather

import kotlinx.coroutines.launch

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import com.google.android.material.tabs.TabLayout
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private var curTab = 0
    private val clockTools by lazy { ClockTools(this) }
    var calYear = Calendar.getInstance().get(Calendar.YEAR)
    private var appliedKey = ""
    private val handler = Handler(Looper.getMainLooper())
    private var firstTick = true
    val permPane by lazy { PermPane(this) }
    private val calPane by lazy { CalPane(this) }
    private val askNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun askNotifications() { if (Build.VERSION.SDK_INT >= 33) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS) }
    val askLocation = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) locateNow(true)
        else toast("Chưa được cấp quyền vị trí.")
    }
    /** Chọn ảnh cho widget Ảnh Cá Nhân (trình chọn ảnh của Android, không cần quyền). */
    private val pickPhotos = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(PhotoWidget.MAX_PHOTOS)) { uris ->
        if (uris.isNullOrEmpty()) return@registerForActivityResult
        toast("Đang thêm ${uris.size} ảnh…")
        thread {
            val n = try { PhotoWidget.addPhotos(applicationContext, uris) } catch (e: Throwable) { 0 }
            try { PhotoWidget.updateAll(applicationContext) } catch (e: Throwable) { }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                toast(if (n > 0) "Đã thêm $n ảnh" else "Không thêm được ảnh (tối đa ${PhotoWidget.MAX_PHOTOS} ảnh)")
                if (widgetFocus == 8) buildPhotoOpts(); renderPhotoPreview()
            }
        }
    }

    val pickQr = registerForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) clockTools.onPicked(uri) }

    /** Báo thức đã bỏ khỏi app: hủy các báo thức cũ còn hẹn trong hệ thống (một lần). */
    private fun clearOldAlarms() {
        if (Prefs.b(this, "alarms_cleared", false)) return
        try { AlarmStore.list(this).forEach { AlarmStore.cancel(this, it) }; AlarmStore.cancelTimer(this) } catch (e: Exception) { }
        Prefs.sp(this).edit().remove("alarms").putLong("snooze_end", 0L).putBoolean("alarms_cleared", true).apply()
    }

    private val askCalendar = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) {
            Prefs.sp(this).edit().putBoolean("ev_on", false).apply()
            findViewById<CompoundButton>(R.id.swEvents).isChecked = false
            toast("Chưa được cấp quyền lịch.")
        } else refreshAll()
    }

    private val tick = object : Runnable {
        override fun run() {
            updateFlip()
            handler.postDelayed(this, 1000 - System.currentTimeMillis() % 1000)
        }
    }

    /** Giao diện chính đã dựng xong chưa (trước đó đang hiện màn hình chào). */
    private var ready = false
    private var splash: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 1) hiện ngay màn hình chào (nhẹ) cho khung hình đầu; vòng sáng chạy trên RenderThread nên vẫn mượt khi app bận
        val sp = layoutInflater.inflate(R.layout.splash_view, null)
        setContentView(sp); splash = sp
        try { ((sp.findViewById<android.widget.ImageView>(R.id.splashRings)).drawable as? android.graphics.drawable.Animatable)?.start() } catch (e: Throwable) { }
        // nền Tết: phóng ảnh sao cho tâm trống đồng nằm đúng sau icon, vẫn phủ kín màn hình (tính lại mỗi khi khung đổi cỡ)
        try {
            val bg = sp.findViewById<android.widget.ImageView>(R.id.splashBg)
            val anchor = sp.findViewById<View>(R.id.splashRings)
            sp.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fitSplashBg(sp, bg, anchor) }
        } catch (e: Throwable) { }
        // 2) sau khi khung hình đầu đã vẽ mới dựng giao diện chính, rồi cho màn hình chào mờ dần
        android.view.Choreographer.getInstance().postFrameCallback {
            handler.post {
                if (isFinishing || isDestroyed) return@post
                initMain()
                ready = true
                resumeWork(first = true)
                showSplashOver()
            }
        }
    }

    /** Đặt ảnh nền màn hình chào: tâm trống đồng (tỉ lệ trong ảnh) trùng tâm icon, ảnh luôn phủ kín khung. */
    private fun fitSplashBg(root: View, bg: android.widget.ImageView, anchor: View) {
        try {
            val d = bg.drawable ?: return
            val iw = d.intrinsicWidth.toFloat(); val ih = d.intrinsicHeight.toFloat()
            val w = bg.width.toFloat(); val h = bg.height.toFloat()
            if (iw <= 0f || ih <= 0f || w <= 0f || h <= 0f) return
            var ax = anchor.width / 2f; var ay = anchor.height / 2f; var v: View = anchor
            while (v !== root) { ax += v.left; ay += v.top; v = v.parent as? View ?: return }
            ax -= bg.left; ay -= bg.top
            // đáy lời chào (khối icon + chữ) để chữ "Chúc Mừng Năm Mới" trong ảnh không đè lên lời chào
            val block = (anchor.parent as? View)?.parent as? View
            var textBottom = ay; var b: View? = block
            if (block != null) { textBottom = block.height.toFloat(); while (b != null && b !== root) { textBottom += b.top; b = b.parent as? View } }
            textBottom -= bg.top
            val cx = iw * 0.5f; val cy = ih * 0.469f        // tâm trống đồng trong ảnh splash_tet_2027
            val tTop = ih * 0.760f; val tBot = ih * 0.853f  // dòng chữ chúc Tết trong ảnh
            val cover = maxOf(maxOf(w / iw, h / ih), maxOf(ay / cy, (h - ay) / (ih - cy)), maxOf(ax / cx, (w - ax) / (iw - cx)))
            val clear = (textBottom + 12f * resources.displayMetrics.density - ay) / (tTop - cy)   // đẩy chữ trong ảnh xuống dưới lời chào
            val keep = (h - ay) / (tBot - cy)                                                     // nhưng không đẩy ra khỏi màn hình
            val s = maxOf(cover, minOf(clear, keep))
            val m = android.graphics.Matrix()
            m.setScale(s, s); m.postTranslate(ax - cx * s, ay - cy * s)
            bg.scaleType = android.widget.ImageView.ScaleType.MATRIX
            bg.imageMatrix = m
        } catch (e: Throwable) { }
    }

    /** Đặt màn hình chào đè lên giao diện chính vừa dựng rồi mờ dần (đủ lâu để người dùng đọc lời chào). */
    private fun showSplashOver() {
        val sp = splash ?: return
        try {
            (sp.parent as? android.view.ViewGroup)?.removeView(sp)
            (window.decorView as android.view.ViewGroup).addView(sp, android.view.ViewGroup.LayoutParams(-1, -1))
            sp.animate().alpha(0f).setStartDelay(350).setDuration(380).withEndAction {
                (sp.parent as? android.view.ViewGroup)?.removeView(sp); splash = null
            }.start()
        } catch (e: Throwable) { splash = null }
    }

    private fun initMain() {
        Prefs.sp(this).edit().putInt("clock_style", 1).apply()   // luôn dùng đồng hồ nghệ thuật Sơn Thủy
        GlassStyle.load(this)
        setContentView(R.layout.activity_main)
        // đọc sẵn số đo hệ thống ở luồng phụ để thẻ widget Hệ thống mở ra là có ngay
        Thread { try { SystemWidget.read(applicationContext) } catch (e: Throwable) { } }.start()

        findViewById<TabLayout>(R.id.tabMain).addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                val panes = listOf(R.id.paneClock, R.id.paneCal, R.id.paneWeather, R.id.paneWidget, R.id.paneSettings)
                panes.forEachIndexed { i, id ->
                    findViewById<View>(id).visibility = if (i == tab.position) View.VISIBLE else View.GONE
                }
                curTab = tab.position
                try { updateWidgetPin() } catch (e: Throwable) { }
                boldSelectedTab()
                renderTab()
            }
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })

        Prefs.sp(this).edit().putBoolean("h24", true).apply()   // luôn dùng định dạng 24 giờ
        sw(R.id.swLunar, "lunar_on", true); sw(R.id.swWkMon, "wk_mon", true); sw(R.id.swHol, "hol_on", true)
        sw(R.id.swWLunar, "w_lunar", true)
        sw(R.id.swWSeam, "w_seam", true); sw(R.id.swWClips, "w_clips", true)
        sw(R.id.swHdr, "hdr_on", true)
        spinner(R.id.spCard, "wcard", listOf("Thẻ trắng (kiểu cũ)", "Glass Slab (kính trong, mặc định)"))
        spinner(R.id.spShelf, "shelf_style", listOf("Kính cũ", "Kính 3D bóng", "Bàn Kính 5D (trong suốt, mặc định)"))
        spinner(R.id.spHdrFont, "hdr_font", HeaderArt.FONTS.map { it.name })
        spinner(R.id.spHdrColor, "hdr_color", HeaderArt.COLORS)
        styleColorSpinner()
        styleFontSpinner()
        setupHeaderText(); setupHeaderIcons()

        // thông báo ngày lễ / mùng 1 / rằm
        for ((id, k) in listOf(R.id.swNtHol to Reminders.K_HOL, R.id.swNtLunar to Reminders.K_LUNAR, R.id.swNtBefore to Reminders.K_BEFORE))
            findViewById<CompoundButton>(id).apply {
                isChecked = Prefs.b(this@MainActivity, k, true)
                setOnCheckedChangeListener { _, v ->
                    Prefs.sp(this@MainActivity).edit().putBoolean(k, v).apply()
                    if (v) askNotifications()
                    Reminders.scheduleNext(this@MainActivity)
                }
            }
        findViewById<CompoundButton>(R.id.swEvents).apply {
            isChecked = Prefs.b(this@MainActivity, "ev_on", false) && Events.hasPerm(this@MainActivity)
            setOnCheckedChangeListener { _, v ->
                Prefs.sp(this@MainActivity).edit().putBoolean("ev_on", v).apply()
                if (v && !Events.hasPerm(this@MainActivity)) askCalendar.launch(Manifest.permission.READ_CALENDAR)
                else onChanged("ev_on")
            }
        }


        findViewById<Button>(R.id.btnRefresh2).setOnClickListener { fetchWeather(true) }
        calPane.init()
        findViewById<View>(R.id.btnCalSettings).setOnClickListener { showCalSettings() }
        permPane.refresh()
        if (!hasLocPerm() && !Prefs.b(this, "asked_loc", false)) { Prefs.sp(this).edit().putBoolean("asked_loc", true).apply(); requestLocation() }
        ClockWidget.scheduleRefresh(this)

        findViewById<Button>(R.id.btnWidgetOpts).setOnClickListener { setWidgetFocus(if (widgetFocus == 1) 0 else 1) }
        findViewById<Button>(R.id.btnQrOpts).setOnClickListener { b ->
            val box = findViewById<View>(R.id.llQrOpts)
            val open = box.visibility != View.VISIBLE
            box.visibility = if (open) View.VISIBLE else View.GONE
            (b as Button).text = if (open) "Tùy chỉnh widget QR  ▴" else "Tùy chỉnh widget QR  ▾"
        }
        findViewById<Button>(R.id.btnAddArt).setOnClickListener { addWidgetShortcut(ArtWidget::class.java) }
        findViewById<Button>(R.id.btnAddCombo).setOnClickListener { addWidgetShortcut(ComboWidget::class.java) }
        findViewById<Button>(R.id.btnAddWxCal).setOnClickListener { addWidgetShortcut(WeatherCalWidget::class.java) }
        findViewById<Button>(R.id.btnAddTet).setOnClickListener { addWidgetShortcut(TetWidget::class.java) }
        findViewById<Button>(R.id.btnAddMapVn).setOnClickListener { addWidgetShortcut(MapVnWidget::class.java) }
        findViewById<Button>(R.id.btnMapVnOpts).setOnClickListener { setWidgetFocus(if (widgetFocus == 5) 0 else 5) }
        findViewById<Button>(R.id.btnAddRong).setOnClickListener { addWidgetShortcut(RongWidget::class.java) }
        findViewById<Button>(R.id.btnRongOpts).setOnClickListener { setWidgetFocus(if (widgetFocus == 6) 0 else 6) }
        findViewById<Button>(R.id.btnAddRobot).setOnClickListener { addWidgetShortcut(RobotWidget::class.java) }
        findViewById<Button>(R.id.btnRobotOpts).setOnClickListener { setWidgetFocus(if (widgetFocus == 7) 0 else 7) }
        findViewById<Button>(R.id.btnPhotoOpts).setOnClickListener { setWidgetFocus(if (widgetFocus == 8) 0 else 8) }
        setupWidgetPin()
        // chạm vào bản xem trước: chưa có ảnh thì mở chọn ảnh, có rồi thì mở Tùy chỉnh
        findViewById<View>(R.id.photoPrev).setOnClickListener {
            if (PhotoWidget.photos(this).isEmpty()) {
                try { pickPhotos.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } catch (e: Throwable) { toast("Máy không mở được trình chọn ảnh") }
            } else if (findViewById<View>(R.id.llPhotoWrap).visibility != View.VISIBLE) findViewById<View>(R.id.btnPhotoOpts).performClick()
        }
        findViewById<Button>(R.id.btnAddPhotoS).setOnClickListener { addWidgetShortcut(PhotoSquare::class.java) }
        findViewById<Button>(R.id.btnAddPhotoW).setOnClickListener { addWidgetShortcut(PhotoWide::class.java) }
        findViewById<Button>(R.id.btnAddPhotoB).setOnClickListener { addWidgetShortcut(PhotoBig::class.java) }
        findViewById<CompoundButton>(R.id.swRongCoord).apply {
            isChecked = Prefs.b(this@MainActivity, RongWidget.K_COORD, true)
            setOnCheckedChangeListener { _, v ->
                Prefs.sp(this@MainActivity).edit().putBoolean(RongWidget.K_COORD, v).apply()
                renderRongPreview(); bgWidgets { RongWidget.updateAll(it) }
            }
        }
        findViewById<CompoundButton>(R.id.swWcQuote).apply {
            isChecked = Prefs.b(this@MainActivity, WeatherCalWidget.K_QUOTE, true)
            setOnCheckedChangeListener { _, v ->
                Prefs.sp(this@MainActivity).edit().putBoolean(WeatherCalWidget.K_QUOTE, v).apply()
                renderWxCalPreview(); bgWidgets { WeatherCalWidget.updateAll(it) }
            }
        }
        findViewById<Button>(R.id.btnWxCalOpts).setOnClickListener { setWidgetFocus(if (widgetFocus == 4) 0 else 4) }
        setupCountdown()
        findViewById<Button>(R.id.btnComboOpts).setOnClickListener { setWidgetFocus(if (widgetFocus == 3) 0 else 3) }
        findViewById<Button>(R.id.btnAddMonth).setOnClickListener { addWidgetShortcut(MonthWidget::class.java) }
        findViewById<Button>(R.id.btnAddMonthGrid).setOnClickListener { addWidgetShortcut(MonthGridWidget::class.java) }
        findViewById<Button>(R.id.btnAddDayCard).setOnClickListener { addWidgetShortcut(DayCardWidget::class.java) }
        findViewById<Button>(R.id.btnAddBattery).setOnClickListener {
            // chưa có quyền Bluetooth thì xin trước, xin xong mới mở hộp thoại thêm widget (tránh 2 hộp thoại chồng nhau)
            if (!BatteryWidget.btAllowed(this) && Build.VERSION.SDK_INT >= 31) { addBatAfterPerm = true; askBt.launch(Manifest.permission.BLUETOOTH_CONNECT) }
            else addWidgetShortcut(BatteryWidget::class.java)
        }
        findViewById<Button>(R.id.btnBatPerm).setOnClickListener {
            if (Build.VERSION.SDK_INT >= 31) askBt.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }
        findViewById<Button>(R.id.btnArtOpts).setOnClickListener { setWidgetFocus(if (widgetFocus == 2) 0 else 2) }
        setupQrColors()
        setupArtOptions()
        setupWidgetChips()
        findViewById<View>(R.id.btnHowAdd).setOnClickListener { addWidgetShortcut() }
        findViewById<Button>(R.id.btnAddSystem).setOnClickListener { addWidgetShortcut(SystemWidget::class.java) }
        findViewById<Button>(R.id.btnAddWidget).setOnClickListener { addWidgetShortcut() }
        findViewById<FlipCardView>(R.id.flipH).setLabel("Giờ")
        findViewById<FlipCardView>(R.id.flipM).setLabel("Phút")

        refreshAll()
        fetchWeather(false)
        handleIntent(intent)
        findViewById<View>(R.id.tabMain).post { boldSelectedTab() }
        // vừa đổi giao diện (dựng lại màn hình): mở lại đúng tab Cài đặt
        Prefs.i(this, "open_tab", -1).let { t -> if (t >= 0) { Prefs.sp(this).edit().remove("open_tab").apply(); findViewById<TabLayout>(R.id.tabMain).let { tl -> tl.post { tl.getTabAt(t)?.select() } } } }
        Reminders.scheduleNext(this)
        updatePane.init()
        updatePane.autoCheck()
    }

    /** Ô xem trước widget QR (widget thật) + hàng chọn màu kính. */
    private fun renderQrPreview() {
        val box = findViewById<FrameLayout>(R.id.qrPreviewBox)
        try {
            val rv = QrWidget.render(this, 340, 130)
            val v = rv.apply(applicationContext, box)
            box.removeAllViews()
            box.addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        } catch (e: Throwable) { }
    }

    /** Ô xem trước Sơn Thủy Widget (widget thật, tỷ lệ 4x3). */
    private fun renderArtPreview(retry: Int = 0) {
        val box = findViewById<FrameLayout>(R.id.artPreviewBox)
        fitPreview(box, 340, 248, retry, { renderArtPreview(it) }) { ArtWidget.render(this) }
        renderComboPreview()
        renderWxCalPreview()
        renderTetPreview()
        renderMapVnPreview()
        renderRongPreview()
        renderRobotPreview()
    }

    /** Dựng widget ở kích thước chuẩn (dp) rồi thu nhỏ đúng tỷ lệ cho vừa ô xem trước, để vị trí các phần không bị lệch. */
    private fun fitPreview(box: FrameLayout, refWdp: Int, refHdp: Int, retry: Int, again: (Int) -> Unit, make: () -> android.widget.RemoteViews) {
        // ô chưa được đo (thẻ vừa hiện): thử lại ở khung hình sau. Không gắn listener lúc bố trí vì
        // gọi nhiều lần sẽ dồn listener, làm vẽ lại hàng loạt trong lúc bố trí (app khựng, ô xem trước trống).
        if (box.width <= 0) { if (retry < 8) box.post { again(retry + 1) }; return }
        val d = resources.displayMetrics.density
        val rw = (refWdp * d).toInt(); val rh = (refHdp * d).toInt()
        val sc = box.width.toFloat() / rw
        val h = (rh * sc).toInt()
        if (box.layoutParams.height != h) box.layoutParams = box.layoutParams.apply { height = h }
        box.removeAllViews(); box.clipChildren = true
        try {
            val inner = FrameLayout(this).apply {
                layoutParams = FrameLayout.LayoutParams(rw, rh)
                pivotX = 0f; pivotY = 0f; scaleX = sc; scaleY = sc
            }
            inner.addView(make().apply(applicationContext, inner))
            box.addView(inner)
        } catch (e: Throwable) { }
    }

    /** Các công tắc tùy chỉnh của Sơn Thủy Widget. */
    private fun setupArtOptions() {
        val col = findViewById<LinearLayout>(R.id.llArtSwitches)
        val d = resources.displayMetrics.density
        col.removeAllViews()
        // Giao diện: Cổ điển (nền xám) / Trong suốt (tách nền + viền kính lỏng 3D)
        col.addView(TextView(this).apply { text = "Giao diện"; setTextColor(Color.WHITE); textSize = 14f; setPadding(0, (6 * d).toInt(), 0, (6 * d).toInt()) })
        val seg = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, (8 * d).toInt()) }
        fun fillSeg() {
            seg.removeAllViews()
            val cur = Prefs.i(this, ArtWidget.K_STYLE, 0)
            listOf("Cổ điển", "Trong suốt").forEachIndexed { i, n ->
                val tv = TextView(this).apply {
                    text = n; setTextColor(Color.WHITE); textSize = 14f; gravity = android.view.Gravity.CENTER; maxLines = 1
                    if (i == cur) setTypeface(typeface, Typeface.BOLD)
                    setPadding((8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt())
                    setOnClickListener {
                        Prefs.sp(this@MainActivity).edit().putInt(ArtWidget.K_STYLE, i).apply()
                        fillSeg(); renderArtPreview(); ArtWidget.updateAll(this@MainActivity)
                    }
                }
                Themes.applyGlass(tv, true)
                if (i == cur) tv.background = LiquidGlassDrawable(d, 40f, 0x662E93AA, -1, 1f).also { it.hostView = tv }
                seg.addView(tv, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i == 0) marginEnd = (8 * d).toInt() })
            }
        }
        fillSeg()
        col.addView(seg)
        for ((key, title, def) in ArtWidget.OPTS) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding(0, (6 * d).toInt(), 0, (6 * d).toInt()) }
            row.addView(TextView(this).apply { text = title; setTextColor(Color.WHITE); textSize = 14f }, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(android.widget.Switch(this).apply {
                isChecked = Prefs.b(this@MainActivity, key, def)
                setOnCheckedChangeListener { _, on ->
                    Prefs.sp(this@MainActivity).edit().putBoolean(key, on).apply()
                    renderArtPreview(); ArtWidget.updateAll(this@MainActivity)
                }
            })
            col.addView(row)
        }
        renderArtPreview()
    }

    private fun setupQrColors() {
        val row = findViewById<LinearLayout>(R.id.llQrColors)
        val d = resources.displayMetrics.density
        fun fill() {
            row.removeAllViews()
            val cur = Prefs.i(this, "qr_tint", 0)
            QrWidget.TINTS.forEachIndexed { i, (name, col) ->
                val tv = TextView(this).apply {
                    text = (if (i == cur) "✓ " else "") + name
                    setTextColor(Color.WHITE); textSize = 13f
                    if (i == cur) setTypeface(typeface, Typeface.BOLD)
                    setPadding((14 * d).toInt(), (9 * d).toInt(), (14 * d).toInt(), (9 * d).toInt())
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = 40 * d
                        setColor(if (col == 0) 0x22FFFFFF else (col and 0xFFFFFF) or 0x77000000)
                        setStroke((if (i == cur) 2 else 1) * d.toInt().coerceAtLeast(1), if (i == cur) Color.WHITE else 0x55FFFFFF)
                    }
                    setOnClickListener {
                        Prefs.sp(this@MainActivity).edit().putInt("qr_tint", i).apply()
                        fill(); renderQrPreview(); QrWidget.updateAll(this@MainActivity)
                    }
                }
                row.addView(tv, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = (8 * d).toInt() })
            }
        }
        fill(); renderQrPreview()
    }

    private var widgetSel = 0
    private val updatePane by lazy { UpdatePane(this) }
    /** Đang mở tùy chỉnh của widget nào trong tab "Widget Đồng Hồ": 0 = không, 1 = Đồng hồ 3D Glass, 2 = Sơn Thủy. */
    private var widgetFocus = 0

    // ---------- Xem trước ghim trên cùng khi cuộn trong phần Tùy chỉnh dài ----------
    private var pinBar: LinearLayout? = null
    private var pinMirror: PreviewMirror? = null
    private var pinLabel: TextView? = null
    private var pinCur = -1
    /** (ô xem trước, khối tùy chỉnh, nút Tùy chỉnh, tên) */
    private val pinSecs by lazy { listOf(
        arrayOf(R.id.previewBox, R.id.llWidgetOpts, R.id.btnWidgetOpts), arrayOf(R.id.qrPreviewBox, R.id.llQrOpts, R.id.btnQrOpts),
        arrayOf(R.id.artPreviewBox, R.id.llArtOpts, R.id.btnArtOpts), arrayOf(R.id.comboPrev, R.id.llComboWrap, R.id.btnComboOpts),
        arrayOf(R.id.wxcalPrev, R.id.llWxCalWrap, R.id.btnWxCalOpts), arrayOf(R.id.mapvnPrev, R.id.llMapVnWrap, R.id.btnMapVnOpts),
        arrayOf(R.id.rongPrev, R.id.llRongWrap, R.id.btnRongOpts), arrayOf(R.id.robotPrev, R.id.llRobotWrap, R.id.btnRobotOpts),
        arrayOf(R.id.photoPrev, R.id.llPhotoWrap, R.id.btnPhotoOpts), arrayOf(R.id.cdPrev, R.id.llCdWrap, R.id.btnCdOpts)) }

    private fun setupWidgetPin() {
        val pane = findViewById<ScrollView>(R.id.paneWidget)
        val host = pane.parent as? FrameLayout ?: return
        val d = resources.displayMetrics.density
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE
            setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
            background = GradientDrawable().apply { cornerRadius = 24 * d; setColor(0xEB101C34.toInt()); setStroke((1 * d).toInt(), 0x55FFFFFF) }
            elevation = 8 * d; isClickable = true   // chặn chạm xuyên xuống nội dung bên dưới
        }
        val mirror = PreviewMirror(this)
        bar.addView(mirror, LinearLayout.LayoutParams(-1, (120 * d).toInt()))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; isBaselineAligned = false; setPadding(0, (8 * d).toInt(), 0, 0) }
        val label = TextView(this).apply { setTextColor(0xFFB2EBF2.toInt()); textSize = 14f; setTypeface(typeface, Typeface.BOLD); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        row.addView(label, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(TextView(this).apply {
            text = "Thu gọn ▴"; gravity = android.view.Gravity.CENTER; setTextColor(Color.WHITE); includeFontPadding = false
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 13f); setTypeface(typeface, Typeface.BOLD)
            background = GradientDrawable().apply { cornerRadius = 16 * d; setColor(0); setStroke((1.5f * d).toInt(), 0xAAFFFFFF.toInt()) }
            setPadding((14 * d).toInt(), 0, (14 * d).toInt(), 0)
            setOnClickListener {
                val sec = pinSecs.getOrNull(pinCur) ?: return@setOnClickListener
                val btn = findViewById<View>(sec[2]); val prev = findViewById<View>(sec[0])
                btn.performClick()
                // đưa về ô xem trước của widget vừa thu gọn
                pane.post { val y = IntArray(2); val py = IntArray(2); prev.getLocationInWindow(y); pane.getLocationInWindow(py); pane.smoothScrollTo(0, maxOf(0, pane.scrollY + y[1] - py[1] - (60 * d).toInt())) }
            }
        }, LinearLayout.LayoutParams(-2, (34 * d).toInt()))
        bar.addView(row)
        host.addView(bar, FrameLayout.LayoutParams(-1, -2, android.view.Gravity.TOP).apply {
            leftMargin = (12 * d).toInt(); rightMargin = (12 * d).toInt(); topMargin = (6 * d).toInt()
        })
        pinBar = bar; pinMirror = mirror; pinLabel = label
        pane.setOnScrollChangeListener { _, _, _, _, _ -> updateWidgetPin() }
        pane.viewTreeObserver.addOnGlobalLayoutListener { if (bar.visibility == View.VISIBLE) mirror.invalidate() }
    }

    private fun updateWidgetPin() {
        val bar = pinBar ?: return
        val pane = findViewById<ScrollView>(R.id.paneWidget)
        if (!pane.isShown) { bar.visibility = View.GONE; return }
        val d = resources.displayMetrics.density
        val pl = IntArray(2); pane.getLocationInWindow(pl)
        var found = -1
        for ((i, sec) in pinSecs.withIndex()) {
            val wrap = findViewById<View>(sec[1]) ?: continue
            if (!wrap.isShown) continue
            // chỉ ghim với phần tùy chỉnh dài (cao hơn nửa màn hình)
            if (wrap.height < pane.height * 0.5f) continue
            val prev = findViewById<View>(sec[0]) ?: continue
            val a = IntArray(2); prev.getLocationInWindow(a)
            val w = IntArray(2); wrap.getLocationInWindow(w)
            val prevBottom = a[1] + prev.height - pl[1]
            val wrapBottom = w[1] + wrap.height - pl[1]
            if (prevBottom < 0 && wrapBottom > 200 * d) { found = i; break }
        }
        if (found < 0) { if (bar.visibility != View.GONE) bar.visibility = View.GONE; pinCur = -1; return }
        if (found != pinCur) {
            pinCur = found
            val sec = pinSecs[found]
            pinMirror?.src = findViewById(sec[0])
            pinLabel?.text = (findViewById<Button>(sec[2]).text?.toString() ?: "")
                .replace("Tùy chỉnh • ", "").replace("Tùy chỉnh ", "").replace("▴", "").replace("▾", "").trim().let { if (it.equals("widget", true)) "Đồng hồ 3D Glass" else it }
        }
        if (bar.visibility != View.VISIBLE) bar.visibility = View.VISIBLE
        pinMirror?.invalidate()
    }

    /**
     * Mở tùy chỉnh của một widget thì ẩn widget còn lại, để cuộn xuống chỉ chạm hết phần của widget đó.
     * Đóng tùy chỉnh thì hiện lại cả hai.
     */
    private fun setWidgetFocus(f: Int) {
        widgetFocus = f
        findViewById<View>(R.id.llWidgetOpts).visibility = if (f == 1) View.VISIBLE else View.GONE
        findViewById<View>(R.id.llArtOpts).visibility = if (f == 2) View.VISIBLE else View.GONE
        findViewById<Button>(R.id.btnWidgetOpts).text = if (f == 1) "Tùy chỉnh widget  ▴" else "Tùy chỉnh widget  ▾"
        findViewById<Button>(R.id.btnArtOpts).text = if (f == 2) "Tùy chỉnh • Sơn Thủy Widget  ▴" else "Tùy chỉnh • Sơn Thủy Widget  ▾"
        findViewById<View>(R.id.llComboWrap).visibility = if (f == 3) View.VISIBLE else View.GONE
        findViewById<Button>(R.id.btnComboOpts).text = if (f == 3) "Tùy chỉnh • Lịch Tổng Hợp  ▴" else "Tùy chỉnh • Lịch Tổng Hợp  ▾"
        if (f == 3) buildComboOpts()
        findViewById<View>(R.id.llWxCalWrap).visibility = if (f == 4) View.VISIBLE else View.GONE
        findViewById<Button>(R.id.btnWxCalOpts).text = if (f == 4) "Tùy chỉnh • Đồng hồ Thời Tiết  ▴" else "Tùy chỉnh • Đồng hồ Thời Tiết  ▾"
        findViewById<View>(R.id.llMapVnWrap).visibility = if (f == 5) View.VISIBLE else View.GONE
        findViewById<Button>(R.id.btnMapVnOpts).text = if (f == 5) "Tùy chỉnh • Đồng hồ Bản Đồ VN  ▴" else "Tùy chỉnh • Đồng hồ Bản Đồ VN  ▾"
        if (f == 5) buildMapVnOpts()
        findViewById<View>(R.id.llRongWrap).visibility = if (f == 6) View.VISIBLE else View.GONE
        if (f == 6) buildRongOpts()
        findViewById<View>(R.id.llRobotWrap).visibility = if (f == 7) View.VISIBLE else View.GONE
        findViewById<Button>(R.id.btnRobotOpts).text = if (f == 7) "Tùy chỉnh • Robot Future  ▴" else "Tùy chỉnh • Robot Future  ▾"
        if (f == 7) buildRobotOpts()
        findViewById<View>(R.id.llPhotoWrap).visibility = if (f == 8) View.VISIBLE else View.GONE
        findViewById<Button>(R.id.btnPhotoOpts).text = if (f == 8) "Tùy chỉnh • Ảnh Cá Nhân  ▴" else "Tùy chỉnh • Ảnh Cá Nhân  ▾"
        if (f == 8) buildPhotoOpts()
        findViewById<Button>(R.id.btnRongOpts).text = if (f == 6) "Tùy chỉnh • Future Luxury  ▴" else "Tùy chỉnh • Future Luxury  ▾"
        applyWidgetVisibility()
        val pane = findViewById<ScrollView>(R.id.paneWidget)
        val target = findViewById<View>(when (f) { 2 -> R.id.hdrArt; 3 -> R.id.hdrCombo; 4 -> R.id.hdrWxCal; 5 -> R.id.hdrMapVn; 6 -> R.id.hdrRong; 7 -> R.id.hdrRobot; 8 -> R.id.hdrPhoto; else -> R.id.hdrClock })
        if (f != 0) pane.post { pane.smoothScrollTo(0, maxOf(0, target.top - (8 * resources.displayMetrics.density).toInt())) }
        pane.post { try { updateWidgetPin() } catch (e: Throwable) { } }
    }

    /**
     * Mục tùy chỉnh màu của widget Lịch Tổng Hợp (gọn): một khung chung, mỗi mục 1 dòng tiêu đề kèm tên màu đang chọn
     * và 1 hàng chấm màu cuộn ngang (không ghi tên dưới từng chấm). Số phút chỉ có màu trơn.
     */
    private fun buildComboOpts() {
        val box = findViewById<LinearLayout>(R.id.llComboOpts)
        box.removeAllViews()
        val d = resources.displayMetrics.density
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundResource(R.drawable.card_opt)
            setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
        }
        fun section(title: String, key: String, solidOnly: Boolean) {
            val cur = Prefs.i(this, key, 0).let { if (solidOnly && it >= ComboWidget.SOLIDS) 0 else it }
            card.addView(TextView(this).apply {
                text = android.text.SpannableStringBuilder(title).apply {
                    val st = length; append("  ·  ${ComboWidget.SWATCHES[cur].name}")
                    setSpan(android.text.style.ForegroundColorSpan(Color.WHITE), st, length, 0)
                    setSpan(android.text.style.StyleSpan(Typeface.BOLD), st, length, 0)
                }
                setTextColor(0xFFB2EBF2.toInt()); textSize = 13f
                setPadding(0, (6 * d).toInt(), 0, (6 * d).toInt())
            })
            val list = if (solidOnly) ComboWidget.SWATCHES.take(ComboWidget.SOLIDS) else ComboWidget.SWATCHES
            // mỗi hàng 8 chấm chia đều bề ngang: màu trơn hàng trên, màu chuyển sắc hàng dưới (không phải cuộn)
            list.chunked(ComboWidget.SOLIDS).forEach { items ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                for (k in 0 until ComboWidget.SOLIDS) {
                    val cell = FrameLayout(this)
                    if (k < items.size) {
                        val sw = items[k]; val idx = ComboWidget.SWATCHES.indexOf(sw); val sel = idx == cur
                        val dot = View(this).apply {
                            background = android.graphics.drawable.LayerDrawable(arrayOf(
                                GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.TRANSPARENT); if (sel) setStroke((2.5f * d).toInt(), Color.WHITE) },
                                GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(sw.top, sw.bottom)).apply {
                                    shape = GradientDrawable.OVAL; setStroke((1 * d).toInt(), 0x55FFFFFF)
                                })).apply { val ins = (4f * d).toInt(); setLayerInset(1, ins, ins, ins, ins) }
                            contentDescription = sw.name
                            setOnClickListener {
                                Prefs.sp(this@MainActivity).edit().putInt(key, idx).apply()
                                buildComboOpts(); renderComboPreview(); ComboWidget.updateAll(this@MainActivity)
                            }
                        }
                        cell.addView(dot, FrameLayout.LayoutParams((31 * d).toInt(), (31 * d).toInt(), android.view.Gravity.CENTER))
                    }
                    row.addView(cell, LinearLayout.LayoutParams(0, (36 * d).toInt(), 1f))
                }
                card.addView(row)
            }
        }
        section("Số phút", ComboWidget.K_MIN, true)
        section("Chữ thứ", ComboWidget.K_NAME, false)
        section("Số ngày", ComboWidget.K_DAY, false)
        box.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (10 * d).toInt() })
    }

    // ---------- Đếm ngược sự kiện (dùng chung sự kiện với tab Lịch) ----------
    private var cdLunar = false
    private var cdD = 0; private var cdM = 0; private var cdY = 0

    private fun setupCountdown() {
        val now = Calendar.getInstance()
        cdD = now.get(Calendar.DAY_OF_MONTH); cdM = now.get(Calendar.MONTH) + 1; cdY = now.get(Calendar.YEAR)
        findViewById<Button>(R.id.btnCdOpts).setOnClickListener {
            val box = findViewById<View>(R.id.llCdWrap)
            val open = box.visibility != View.VISIBLE
            box.visibility = if (open) View.VISIBLE else View.GONE
            (it as Button).text = if (open) "Tùy chỉnh • Đếm ngược  ▴" else "Tùy chỉnh • Đếm ngược  ▾"
        }
        findViewById<View>(R.id.tvCdSolar).setOnClickListener { setCdLunar(false) }
        findViewById<View>(R.id.tvCdLunar).setOnClickListener { setCdLunar(true) }
        findViewById<View>(R.id.tvCdDate).setOnClickListener { pickCdDate() }
        Themes.applyGlass(findViewById(R.id.tvCdDate), true)
        findViewById<Button>(R.id.btnCdAdd).setOnClickListener {
            val et = findViewById<EditText>(R.id.etCdName)
            val name = et.text.toString().trim()
            if (name.isEmpty()) { Toast.makeText(this, "Nhập tên sự kiện trước nhé", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
            val rep = cdLunar || findViewById<CheckBox>(R.id.cbCdRepeat).isChecked
            MyEvents.add(this, MyEvent(System.currentTimeMillis(), name, cdLunar, cdD, cdM, cdY, rep, -1))
            et.setText("")
            Toast.makeText(this, "Đã thêm \"$name\"", Toast.LENGTH_SHORT).show()
            renderCountdown(); try { calPane.refresh() } catch (e: Throwable) { }
        }
        findViewById<Button>(R.id.btnAddCd).setOnClickListener { addWidgetShortcut(CountdownWidget::class.java) }
        findViewById<Button>(R.id.btnAddCdList).setOnClickListener { addWidgetShortcut(CountdownListWidget::class.java) }
        // thêm nhanh ngày lễ: lưới 2 cột
        val box = findViewById<LinearLayout>(R.id.llCdPresets)
        val d = resources.displayMetrics.density
        Countdown.PRESETS.chunked(2).forEach { pair ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEachIndexed { k, (name, lunar, dm) ->
                val tv = TextView(this).apply {
                    text = if (lunar) "$name · ÂL" else name; setTextColor(Color.WHITE); textSize = 12.5f; gravity = android.view.Gravity.CENTER; maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding((6 * d).toInt(), (9 * d).toInt(), (6 * d).toInt(), (9 * d).toInt())
                    setOnClickListener {
                        val y = Calendar.getInstance().get(Calendar.YEAR)
                        // đã có rồi thì không thêm trùng
                        if (MyEvents.all(this@MainActivity).any { it.title == name && it.lunar == lunar && it.d == dm.first && it.m == dm.second }) {
                            Toast.makeText(this@MainActivity, "\"$name\" đã có trong danh sách", Toast.LENGTH_SHORT).show(); return@setOnClickListener
                        }
                        MyEvents.add(this@MainActivity, MyEvent(System.currentTimeMillis(), name, lunar, dm.first, dm.second, y, true, -1))
                        Toast.makeText(this@MainActivity, "Đã thêm \"$name\"", Toast.LENGTH_SHORT).show()
                        renderCountdown(); try { calPane.refresh() } catch (e: Throwable) { }
                    }
                }
                Themes.applyGlass(tv, true)
                row.addView(tv, LinearLayout.LayoutParams(0, -2, 1f).apply { if (k == 0) marginEnd = (8 * d).toInt(); bottomMargin = (8 * d).toInt() })
            }
            if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            box.addView(row)
        }
        setCdLunar(false)
    }

    private fun setCdLunar(l: Boolean) {
        val d = resources.displayMetrics.density
        if (l != cdLunar) {
            // đổi kiểu ngày: giữ đúng ngày hôm nay theo kiểu mới
            val now = Calendar.getInstance()
            if (l) { val lu = LunarCalendar.convert(now.get(Calendar.DAY_OF_MONTH), now.get(Calendar.MONTH) + 1, now.get(Calendar.YEAR)); cdD = lu.day; cdM = lu.month }
            else { cdD = now.get(Calendar.DAY_OF_MONTH); cdM = now.get(Calendar.MONTH) + 1 }
            cdY = now.get(Calendar.YEAR)
        }
        cdLunar = l
        for ((id, sel) in listOf(R.id.tvCdSolar to !l, R.id.tvCdLunar to l)) {
            val tv = findViewById<TextView>(id)
            Themes.applyGlass(tv, true)
            tv.setTypeface(null, if (sel) Typeface.BOLD else Typeface.NORMAL)
            if (sel) tv.background = LiquidGlassDrawable(d, 40f, 0x662E93AA, -1, 1f).also { it.hostView = tv }
        }
        findViewById<View>(R.id.cbCdRepeat).visibility = if (l) View.GONE else View.VISIBLE
        updateCdDateLabel()
    }

    private fun updateCdDateLabel() {
        findViewById<TextView>(R.id.tvCdDate).text =
            if (cdLunar) "Ngày âm: $cdD/$cdM (lặp hằng năm)  · chạm để đổi"
            else "Ngày dương: %02d/%02d/%04d  · chạm để đổi".format(cdD, cdM, cdY)
    }

    private fun pickCdDate() {
        if (!cdLunar) {
            android.app.DatePickerDialog(this, { _, y, m, dd -> cdY = y; cdM = m + 1; cdD = dd; updateCdDateLabel() }, cdY, cdM - 1, cdD).show()
            return
        }
        val d = resources.displayMetrics.density
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER; setPadding(0, (12 * d).toInt(), 0, 0) }
        val npD = NumberPicker(this).apply { minValue = 1; maxValue = 30; value = cdD.coerceIn(1, 30) }
        val npM = NumberPicker(this).apply { minValue = 1; maxValue = 12; value = cdM.coerceIn(1, 12); displayedValues = Array(12) { "Tháng ${it + 1}" } }
        row.addView(npD); row.addView(View(this), LinearLayout.LayoutParams((24 * d).toInt(), 1)); row.addView(npM)
        android.app.AlertDialog.Builder(this).setTitle("Chọn ngày âm lịch").setView(row)
            .setPositiveButton("Chọn") { _, _ -> cdD = npD.value; cdM = npM.value; updateCdDateLabel() }
            .setNegativeButton("Huỷ", null).show()
    }

    private fun renderCountdown(retry: Int = 0) {
        try { fitPreview(findViewById(R.id.cdPrev), 340, 150, retry, { renderCountdown(it) }) { CountdownListWidget.views(this) } } catch (e: Throwable) { }
        val box = findViewById<LinearLayout>(R.id.llCdEvents)
        box.removeAllViews()
        val d = resources.displayMetrics.density
        val list = Countdown.upcoming(this)
        if (list.isEmpty()) {
            box.addView(TextView(this).apply {
                text = "Chưa có sự kiện. Bấm \"Tùy chỉnh • Đếm ngược\" để thêm, hoặc thêm ở tab Lịch."
                setTextColor(0xCCFFFFFF.toInt()); textSize = 13f; setPadding((4 * d).toInt(), (6 * d).toInt(), 0, (6 * d).toInt())
            })
            return
        }
        for (n in list) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.card_opt)
                setPadding((14 * d).toInt(), (10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt())
            }
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(TextView(this).apply { text = n.ev.title; setTextColor(Color.WHITE); textSize = 15f; setTypeface(typeface, Typeface.BOLD); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            col.addView(TextView(this).apply { text = Countdown.subtitle(n); setTextColor(0xCCFFFFFF.toInt()); textSize = 12f; maxLines = 1 })
            row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(TextView(this).apply {
                text = if (n.days == 0) "Hôm nay" else "${n.days} ngày"
                setTextColor(Countdown.CYAN); textSize = 16f; setTypeface(typeface, Typeface.BOLD); setPadding((8 * d).toInt(), 0, (8 * d).toInt(), 0)
            })
            row.addView(TextView(this).apply {
                text = "✕"; setTextColor(0xFFFF7A7A.toInt()); textSize = 18f; setPadding((8 * d).toInt(), (4 * d).toInt(), (8 * d).toInt(), (4 * d).toInt())
                setOnClickListener {
                    android.app.AlertDialog.Builder(this@MainActivity).setMessage("Xoá sự kiện \"${n.ev.title}\"? (Sự kiện cũng mất khỏi tab Lịch)")
                        .setPositiveButton("Xoá") { _, _ -> MyEvents.remove(this@MainActivity, n.ev.id); renderCountdown(); try { calPane.refresh() } catch (e: Throwable) { } }
                        .setNegativeButton("Huỷ", null).show()
                }
            })
            box.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = (8 * d).toInt() })
        }
    }

    /** Tùy chỉnh Đồng hồ Future Luxury: chọn tông kính (5 màu). */
    private fun buildRongOpts() {
        val box = findViewById<LinearLayout>(R.id.llRongTone)
        box.removeAllViews()
        val d = resources.displayMetrics.density
        val tones = RongWidget.TONES; val cur = RongWidget.tone(this)
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundResource(R.drawable.card_opt)
            setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
        }
        c.addView(TextView(this).apply {
            text = android.text.SpannableStringBuilder("Tông kính").apply {
                val st = length; append("  ·  ${tones[cur].name}")
                setSpan(android.text.style.ForegroundColorSpan(Color.WHITE), st, length, 0)
                setSpan(android.text.style.StyleSpan(Typeface.BOLD), st, length, 0)
            }
            setTextColor(0xFFB2EBF2.toInt()); textSize = 13f; setPadding(0, (6 * d).toInt(), 0, (6 * d).toInt())
        })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tones.forEachIndexed { i, t ->
            val cell = FrameLayout(this)
            val dot = View(this).apply {
                background = android.graphics.drawable.LayerDrawable(arrayOf(
                    GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.TRANSPARENT); if (i == cur) setStroke((2.5f * d).toInt(), Color.WHITE) },
                    GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(t.top, t.bottom)).apply {
                        shape = GradientDrawable.OVAL; setStroke((1.5f * d).toInt(), 0xFFE6B450.toInt())
                    })).apply { val ins = (4f * d).toInt(); setLayerInset(1, ins, ins, ins, ins) }
                contentDescription = t.name
                setOnClickListener {
                    Prefs.sp(this@MainActivity).edit().putInt(RongWidget.K_TONE, i).apply()
                    buildRongOpts(); renderRongPreview(); bgWidgets { RongWidget.updateAll(it) }
                }
            }
            cell.addView(dot, FrameLayout.LayoutParams((38 * d).toInt(), (38 * d).toInt(), android.view.Gravity.CENTER))
            row.addView(cell, LinearLayout.LayoutParams(0, (44 * d).toInt(), 1f))
        }
        c.addView(row)
        box.addView(c, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (12 * d).toInt() })

        // bộ icon thời tiết: 2 nút bằng nhau, 1 dòng
        val ic = Prefs.i(this, RongWidget.K_ICON, 1).coerceIn(0, RongWidget.ICON_SETS.size - 1)
        val c2 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundResource(R.drawable.card_opt)
            setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
        }
        c2.addView(TextView(this).apply {
            text = android.text.SpannableStringBuilder("Bộ icon thời tiết").apply {
                val st = length; append("  ·  ${RongWidget.ICON_SETS[ic]}")
                setSpan(android.text.style.ForegroundColorSpan(Color.WHITE), st, length, 0)
                setSpan(android.text.style.StyleSpan(Typeface.BOLD), st, length, 0)
            }
            setTextColor(0xFFB2EBF2.toInt()); textSize = 13f; setPadding(0, (6 * d).toInt(), 0, (8 * d).toInt())
        })
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        RongWidget.ICON_SETS.forEachIndexed { i, name ->
            val chip = TextView(this).apply {
                text = name; textSize = 14f; gravity = android.view.Gravity.CENTER; maxLines = 1; isSingleLine = true
                setTypeface(typeface, Typeface.BOLD); setTextColor(if (i == ic) Color.WHITE else 0xFFB2EBF2.toInt())
                background = GradientDrawable().apply {
                    cornerRadius = 22 * d
                    setColor(if (i == ic) 0x553C8CFF else 0x22FFFFFF)
                    setStroke((1.5f * d).toInt(), if (i == ic) Color.WHITE else 0x55FFFFFF)
                }
                setOnClickListener {
                    Prefs.sp(this@MainActivity).edit().putInt(RongWidget.K_ICON, i).apply()
                    buildRongOpts(); renderRongPreview(); bgWidgets { RongWidget.updateAll(it) }
                }
            }
            row2.addView(chip, LinearLayout.LayoutParams(0, (44 * d).toInt(), 1f).apply { if (i > 0) marginStart = (12 * d).toInt() })
        }
        c2.addView(row2)
        box.addView(c2, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (10 * d).toInt() })
    }

    /** Một thẻ tùy chọn gồm tiêu đề "Tên · lựa chọn" và các nút bằng nhau 1 dòng. */
    private fun chipCard(title: String, names: List<String>, cur: Int, perRow: Int = names.size, onPick: (Int) -> Unit): View {
        val d = resources.displayMetrics.density
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundResource(R.drawable.card_opt)
            setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
        }
        c.addView(TextView(this).apply {
            text = android.text.SpannableStringBuilder(title).apply {
                val st = length; if (cur in names.indices) append("  ·  ${names[cur]}")
                setSpan(android.text.style.ForegroundColorSpan(Color.WHITE), st, length, 0)
                setSpan(android.text.style.StyleSpan(Typeface.BOLD), st, length, 0)
            }
            setTextColor(0xFFB2EBF2.toInt()); textSize = 13f; setPadding(0, (6 * d).toInt(), 0, (8 * d).toInt())
        })
        var row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; isBaselineAligned = false }
        names.forEachIndexed { i, name ->
            if (i > 0 && i % perRow == 0) {
                c.addView(row); row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; isBaselineAligned = false }
                (row.layoutParams as? LinearLayout.LayoutParams)?.topMargin = (8 * d).toInt()
            }
            val chip = TextView(this).apply {
                text = name; gravity = android.view.Gravity.CENTER; maxLines = 1; isSingleLine = true; includeFontPadding = false
                setPadding((4 * d).toInt(), 0, (4 * d).toInt(), 0)
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 14f)
                setTypeface(typeface, Typeface.BOLD); setTextColor(if (i == cur) Color.WHITE else 0xFFB2EBF2.toInt())
                background = GradientDrawable().apply {
                    cornerRadius = 22 * d
                    setColor(if (i == cur) 0x553C8CFF else 0x22FFFFFF)
                    setStroke((1.5f * d).toInt(), if (i == cur) Color.WHITE else 0x55FFFFFF)
                }
                setOnClickListener { onPick(i) }
            }
            row.addView(chip, LinearLayout.LayoutParams(0, (44 * d).toInt(), 1f).apply { if (i % perRow > 0) marginStart = (10 * d).toInt(); if (i >= perRow) topMargin = (8 * d).toInt() })
        }
        // hàng cuối thiếu nút: thêm ô trống để nút giữ cùng cỡ
        if (names.size > perRow) for (k in 0 until (perRow - names.size % perRow) % perRow) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = (10 * d).toInt() })
        c.addView(row)
        c.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = (12 * d).toInt() }
        // mọi nút trong thẻ dùng CÙNG một cỡ chữ: lấy cỡ lớn nhất mà chữ dài nhất vẫn vừa nút (font máy vivo to hơn cũng không tràn)
        c.post {
            val chips = ArrayList<TextView>()
            for (k in 1 until c.childCount) (c.getChildAt(k) as? LinearLayout)?.let { rw -> for (j in 0 until rw.childCount) (rw.getChildAt(j) as? TextView)?.let { chips.add(it) } }
            val w = chips.firstOrNull()?.width ?: 0
            if (w <= 0) return@post
            var size = 14f
            val p = android.graphics.Paint(chips[0].paint)
            while (size > 9f) {
                p.textSize = size * d
                if (chips.all { p.measureText(it.text.toString()) <= it.width - 12 * d }) break
                size -= 0.5f
            }
            for (t in chips) t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, size)
        }
        return c
    }

    private fun renderPhotoPreview(retry: Int = 0) {
        try { fitPreview(findViewById(R.id.photoPrev), 340, 170, retry, { renderPhotoPreview(it) }) { PhotoWidget.render(this, PhotoWidget.WIDE, preview = true) } } catch (e: Throwable) { }
    }

    /** Tùy chỉnh Ảnh Cá Nhân: ảnh, kiểu đổi ảnh, khung, chữ trên ảnh, vị trí chữ. */
    private var photoPerOpen = false

    /** Ảnh nhỏ nét: giảm vừa đủ cho cạnh px (không giảm quá tay làm vỡ hạt). */
    private fun thumb(f: java.io.File, px: Int): Bitmap? = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.absolutePath, o)
        var ss = 1; while (minOf(o.outWidth, o.outHeight) / (ss * 2) >= px) ss *= 2
        BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = ss })
    } catch (e: Throwable) { null }

    /** Bảng chọn ảnh cố định cho một widget: ô "Tự động" + lưới ảnh 4 cột. */
    private fun pickPhotoFor(id: Int, list: List<java.io.File>, done: () -> Unit) {
        val d = resources.displayMetrics.density
        val own = PhotoWidget.pickFor(this, id)
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((18 * d).toInt(), (8 * d).toInt(), (18 * d).toInt(), (8 * d).toInt()) }
        var dlg: AlertDialog? = null
        val cells = ArrayList<View>()
        cells.add(TextView(this).apply {
            text = "Tự động"; gravity = android.view.Gravity.CENTER; textSize = 12f; setTextColor(Color.WHITE)
            background = GradientDrawable().apply { cornerRadius = 10 * d; setColor(0x33FFFFFF); setStroke(((if (own.isEmpty()) 3f else 1f) * d).toInt(), if (own.isEmpty()) 0xFF00BCD4.toInt() else 0x55FFFFFF) }
            setOnClickListener { PhotoWidget.setPick(this@MainActivity, id, ""); dlg?.dismiss(); done() }
        })
        for (f in list) cells.add(ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP; clipToOutline = true; outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
            val on = own == f.name; val pad = ((if (on) 3f else 0f) * d).toInt(); setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply { cornerRadius = 10 * d; setColor(if (on) 0xFF00BCD4.toInt() else 0x22FFFFFF) }
            setImageBitmap(thumb(f, (72 * d).toInt()))
            setOnClickListener { PhotoWidget.setPick(this@MainActivity, id, f.name); dlg?.dismiss(); done() }
        })
        var r: LinearLayout? = null
        cells.forEachIndexed { i, v ->
            if (i % 4 == 0) { r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }; grid.addView(r, LinearLayout.LayoutParams(-1, -2).apply { if (i > 0) topMargin = (8 * d).toInt() }) }
            r!!.addView(SquareFrame(this).apply { addView(v, android.widget.FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i % 4 > 0) marginStart = (8 * d).toInt() })
        }
        r?.let { row -> for (k in 0 until (4 - cells.size % 4) % 4) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = (8 * d).toInt() }) }
        dlg = AlertDialog.Builder(this).setTitle("Chọn ảnh cho widget này").setView(ScrollView(this).apply { addView(grid) }).setNegativeButton("Đóng", null).show()
    }

    /** Màn "Căn ảnh": kéo khung chọn phần ảnh hiện trên widget, xem theo từng cỡ. */
    private fun showCropDialog(f: java.io.File, done: () -> Unit) {
        val bmp = try {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.absolutePath, o)
            var ss = 1; while (maxOf(o.outWidth, o.outHeight) / (ss * 2) >= 1000) ss *= 2
            BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = ss })
        } catch (e: Throwable) { null } ?: run { toast("Không mở được ảnh"); return }
        val d = resources.displayMetrics.density
        val cv = PhotoCropView(this, bmp)
        PhotoWidget.focus(this, f).let { cv.fx = it.first; cv.fy = it.second }
        cv.aspect = PhotoWidget.photoAspect(this, PhotoWidget.SQUARE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding((18 * d).toInt(), (18 * d).toInt(), (18 * d).toInt(), (14 * d).toInt())
            background = GradientDrawable().apply { cornerRadius = 22 * d; setColor(0xFF12203A.toInt()) }
        }
        root.addView(TextView(this).apply { text = "Căn ảnh"; setTextColor(Color.WHITE); textSize = 20f; setTypeface(typeface, Typeface.BOLD) })
        root.addView(TextView(this).apply { text = "Kéo khung sáng tới phần muốn hiện trên widget"; setTextColor(0xFFB2EBF2.toInt()); textSize = 13f; setPadding(0, (4 * d).toInt(), 0, (12 * d).toInt()) })
        root.addView(cv, LinearLayout.LayoutParams(-1, -2))
        // chọn cỡ để xem khung cắt tương ứng
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; isBaselineAligned = false }
        val shapes = listOf("Vuông 2x2" to PhotoWidget.SQUARE, "Ngang 4x2" to PhotoWidget.WIDE, "To 4x4" to PhotoWidget.BIG)
        val tvs = ArrayList<TextView>()
        fun selTab(i: Int) {
            tvs.forEachIndexed { j, t ->
                t.setTextColor(if (j == i) Color.WHITE else 0xFFB2EBF2.toInt())
                t.background = GradientDrawable().apply { cornerRadius = 20 * d; setColor(if (j == i) 0xFF00BCD4.toInt() else 0x22FFFFFF) }
            }
            cv.aspect = PhotoWidget.photoAspect(this, shapes[i].second)
        }
        shapes.forEachIndexed { i, (t, _) ->
            val tv = TextView(this).apply {
                text = t; gravity = android.view.Gravity.CENTER; maxLines = 1; includeFontPadding = false
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 13f); setTypeface(typeface, Typeface.BOLD)
                setOnClickListener { selTab(i) }
            }
            tvs.add(tv); tabs.addView(tv, LinearLayout.LayoutParams(0, (40 * d).toInt(), 1f).apply { if (i > 0) marginStart = (8 * d).toInt() })
        }
        selTab(0)
        root.addView(tabs, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (14 * d).toInt() })
        root.addView(TextView(this).apply { text = "Một điểm căn dùng cho cả 3 cỡ widget"; setTextColor(0x99B2EBF2.toInt()); textSize = 12f; gravity = android.view.Gravity.CENTER; setPadding(0, (6 * d).toInt(), 0, 0) })
        val btns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; isBaselineAligned = false }
        val dlg = android.app.Dialog(this)
        fun btn(t: String, fill: Boolean, act: () -> Unit) = TextView(this).apply {
            text = t; gravity = android.view.Gravity.CENTER; includeFontPadding = false
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 16f); setTypeface(typeface, Typeface.BOLD)
            setTextColor(if (fill) Color.WHITE else 0xFF00BCD4.toInt())
            background = GradientDrawable().apply { cornerRadius = 24 * d; if (fill) setColor(0xFF00BCD4.toInt()) else { setColor(0); setStroke((2 * d).toInt(), 0xFF00BCD4.toInt()) } }
            setOnClickListener { act() }
        }
        btns.addView(btn("Tự động", false) {
            val r = PhotoWidget.resetFocus(this, f); cv.fx = r.first; cv.fy = r.second; cv.invalidate()
        }, LinearLayout.LayoutParams(0, (48 * d).toInt(), 1f))
        btns.addView(btn("Xong", true) {
            PhotoWidget.setFocus(this, f, cv.fx, cv.fy); dlg.dismiss(); done(); toast("Đã căn ảnh")
        }, LinearLayout.LayoutParams(0, (48 * d).toInt(), 1f).apply { marginStart = (12 * d).toInt() })
        root.addView(btns, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (16 * d).toInt() })
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        dlg.setContentView(ScrollView(this).apply { addView(root) })
        dlg.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        dlg.window?.setLayout((resources.displayMetrics.widthPixels * 0.92f).toInt(), android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        dlg.show()
    }

    private fun buildPhotoOpts() {
        val box = findViewById<LinearLayout>(R.id.llPhotoOpts); box.removeAllViews()
        val d = resources.displayMetrics.density
        fun changed() { buildPhotoOpts(); renderPhotoPreview(); bgWidgets { PhotoWidget.updateAll(it) } }
        fun pick(k: String, v: Int) { Prefs.sp(this).edit().putInt(k, v).apply(); changed() }
        fun card(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundResource(R.drawable.card_opt)
            setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = (12 * d).toInt() }
        }
        fun label(t: String) = TextView(this).apply { text = t; setTextColor(0xFFB2EBF2.toInt()); textSize = 13f; setPadding(0, (6 * d).toInt(), 0, (8 * d).toInt()) }

        // 1) ảnh của bạn
        val list = PhotoWidget.photos(this)
        val c1 = card(); c1.addView(label("Ảnh của bạn  ·  ${list.size}/${PhotoWidget.MAX_PHOTOS}"))
        val tiles = ArrayList<View>()
        list.forEachIndexed { i, f ->
            tiles.add(ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP; clipToOutline = true
                background = GradientDrawable().apply { cornerRadius = 12 * d; setColor(0x22FFFFFF) }
                outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
                setImageBitmap(thumb(f, (80 * d).toInt()))
                setOnClickListener {
                    AlertDialog.Builder(this@MainActivity).setTitle("Ảnh thứ ${i + 1}")
                        .setItems(arrayOf("Căn ảnh", "Đưa lên trước", "Đưa ra sau", "Xóa ảnh này")) { _, w ->
                            if (w == 0) { showCropDialog(f) { changed() }; return@setItems }
                            when (w) { 1 -> PhotoWidget.movePhoto(this@MainActivity, f, -1); 2 -> PhotoWidget.movePhoto(this@MainActivity, f, 1); else -> PhotoWidget.removePhoto(this@MainActivity, f) }
                            changed()
                        }.setNegativeButton("Đóng", null).show()
                }
            })
        }
        if (list.size < PhotoWidget.MAX_PHOTOS) tiles.add(TextView(this).apply {
            text = "+"; textSize = 28f; gravity = android.view.Gravity.CENTER; setTextColor(Color.WHITE)
            background = GradientDrawable().apply { cornerRadius = 12 * d; setColor(0x1AFFFFFF); setStroke((1.5f * d).toInt(), 0x99FFFFFF.toInt()) }
            contentDescription = "Thêm ảnh"
            setOnClickListener { try { pickPhotos.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } catch (e: Throwable) { toast("Máy không mở được trình chọn ảnh") } }
        })
        // lưới 4 ô một hàng, ô vuông bằng nhau
        var r: LinearLayout? = null
        tiles.forEachIndexed { i, t ->
            if (i % 4 == 0) { r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }; c1.addView(r, LinearLayout.LayoutParams(-1, -2).apply { if (i > 0) topMargin = (8 * d).toInt() }) }
            r!!.addView(SquareFrame(this).apply { addView(t, android.widget.FrameLayout.LayoutParams(-1, -1)) }, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i % 4 > 0) marginStart = (8 * d).toInt() })
        }
        r?.let { row -> for (k in 0 until (4 - tiles.size % 4) % 4) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = (8 * d).toInt() }) }
        c1.addView(TextView(this).apply { text = "Chạm vào ảnh để căn ảnh, đổi thứ tự hoặc xóa"; setTextColor(0x99B2EBF2.toInt()); textSize = 12f; setPadding(0, (8 * d).toInt(), 0, 0) })
        box.addView(c1)

        // 1b) ảnh riêng cho từng widget đang đặt ngoài màn hình — thu gọn, chỉ hiện khi có từ 2 widget
        val placed = PhotoWidget.placed(this)
        if (list.isNotEmpty() && placed.size >= 2) {
            val cw = card()
            val head = TextView(this).apply {
                text = "Ảnh cho từng widget  (${placed.size})  " + if (photoPerOpen) "▴" else "▾"
                setTextColor(0xFFB2EBF2.toInt()); textSize = 13f; setPadding(0, (6 * d).toInt(), 0, (6 * d).toInt())
                setOnClickListener { photoPerOpen = !photoPerOpen; buildPhotoOpts() }
            }
            cw.addView(head)
            if (photoPerOpen) {
                cw.addView(TextView(this).apply { text = "Tự động: mỗi widget tự hiện một ảnh khác nhau. Chạm để chọn cố định một ảnh."; setTextColor(0x99B2EBF2.toInt()); textSize = 12f; setPadding(0, 0, 0, (4 * d).toInt()) })
                val cnt = IntArray(3)
                for ((sh, id) in placed) {
                    cnt[sh]++
                    val own = PhotoWidget.pickFor(this, id)
                    val ownF = list.firstOrNull { it.name == own }
                    val rowv = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; isBaselineAligned = false
                        setPadding(0, (6 * d).toInt(), 0, (6 * d).toInt())
                        setOnClickListener { pickPhotoFor(id, list) { changed() } }
                    }
                    rowv.addView(TextView(this).apply { text = arrayOf("2x2", "4x2", "4x4")[sh] + "  ·  cái thứ " + cnt[sh]; setTextColor(Color.WHITE); textSize = 14f; setTypeface(typeface, Typeface.BOLD) }, LinearLayout.LayoutParams(0, -2, 1f))
                    if (ownF != null) rowv.addView(ImageView(this).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP; clipToOutline = true; outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
                        background = GradientDrawable().apply { cornerRadius = 8 * d; setColor(0x22FFFFFF) }
                        setImageBitmap(thumb(ownF, (40 * d).toInt()))
                    }, LinearLayout.LayoutParams((40 * d).toInt(), (40 * d).toInt()))
                    else rowv.addView(TextView(this).apply { text = "Tự động"; setTextColor(0xFFB2EBF2.toInt()); textSize = 13f })
                    rowv.addView(TextView(this).apply { text = "  ›"; setTextColor(Color.WHITE); textSize = 18f })
                    cw.addView(rowv)
                }
            }
            box.addView(cw)
        }

        // 2) đổi ảnh, khung, vị trí chữ
        box.addView(chipCard("Đổi ảnh", PhotoWidget.MODES, PhotoWidget.mode(this)) { pick(PhotoWidget.K_MODE, it) })
        val fr = Prefs.i(this, PhotoWidget.K_FRAME, 0).coerceIn(0, 9)
        // một thẻ "Khung" gồm 2 nhóm: sang trọng (4 nút) và cute (2 hàng × 3 nút)
        val all = PhotoWidget.FRAMES_LUX + PhotoWidget.FRAMES_CUTE
        val fc = chipCard("Khung", PhotoWidget.FRAMES_LUX, if (fr < 4) fr else -1) { pick(PhotoWidget.K_FRAME, it) } as LinearLayout
        ((fc.getChildAt(0)) as? TextView)?.text = android.text.SpannableStringBuilder("Khung").apply {
            val st = length; append("  ·  ${all[fr]}")
            setSpan(android.text.style.ForegroundColorSpan(Color.WHITE), st, length, 0); setSpan(android.text.style.StyleSpan(Typeface.BOLD), st, length, 0)
        }
        fc.addView(TextView(this).apply { text = "Sang trọng"; setTextColor(0x99B2EBF2.toInt()); textSize = 12f; setPadding(0, 0, 0, (4 * d).toInt()) }, 1)
        fc.addView(TextView(this).apply { text = "Cute"; setTextColor(0x99B2EBF2.toInt()); textSize = 12f; setPadding(0, (12 * d).toInt(), 0, (4 * d).toInt()) })
        val cute = chipCard("", PhotoWidget.FRAMES_CUTE, if (fr >= 4) fr - 4 else -1, 3) { pick(PhotoWidget.K_FRAME, it + 4) } as LinearLayout
        while (cute.childCount > 1) { val ch = cute.getChildAt(1); cute.removeViewAt(1); fc.addView(ch) }
        box.addView(fc)

        // 3) chữ trên ảnh
        val c3 = card(); c3.addView(label("Chữ trên ảnh"))
        fun sw(t: String, k: String, def: Boolean) = c3.addView(com.google.android.material.switchmaterial.SwitchMaterial(this).apply {
            text = t; setTextColor(Color.WHITE); textSize = 15f; isChecked = Prefs.b(this@MainActivity, k, def)
            setOnCheckedChangeListener { _, v -> Prefs.sp(this@MainActivity).edit().putBoolean(k, v).apply(); renderPhotoPreview(); bgWidgets { PhotoWidget.updateAll(it) } }
        })
        sw("Giờ", PhotoWidget.K_TIME, true)
        sw("Ngày dương · âm lịch", PhotoWidget.K_DATE, true)
        sw("Thời tiết", PhotoWidget.K_WX, false)
        sw("Câu riêng", PhotoWidget.K_CAP_ON, false)
        val capRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; isBaselineAligned = false }
        val capEd = EditText(this).apply {
            setText(Prefs.s(this@MainActivity, PhotoWidget.K_CAP, "")); hint = "Ví dụ: Gia đình mình ❤"; setSingleLine(); filters = arrayOf(android.text.InputFilter.LengthFilter(40))
            setTextColor(Color.WHITE); setHintTextColor(0x88FFFFFF.toInt()); textSize = 15f
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
        }
        fun saveCap() {
            val t = capEd.text.toString().trim()
            Prefs.sp(this).edit().putString(PhotoWidget.K_CAP, t).putBoolean(PhotoWidget.K_CAP_ON, t.isNotEmpty()).apply()
            capEd.clearFocus()
            (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(capEd.windowToken, 0)
            toast(if (t.isEmpty()) "Đã xóa câu riêng" else "Đã lưu câu riêng")
            changed()
        }
        capEd.setOnEditorActionListener { _, _, _ -> saveCap(); true }
        capRow.addView(capEd, LinearLayout.LayoutParams(0, -2, 1f))
        capRow.addView(TextView(this).apply {
            text = "Lưu"; gravity = android.view.Gravity.CENTER; includeFontPadding = false
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 15f); setTypeface(typeface, Typeface.BOLD); setTextColor(Color.WHITE)
            background = GradientDrawable().apply { cornerRadius = 20 * d; setColor(0xFF00BCD4.toInt()) }
            setOnClickListener { saveCap() }
        }, LinearLayout.LayoutParams((68 * d).toInt(), (40 * d).toInt()).apply { marginStart = (10 * d).toInt() })
        c3.addView(capRow)
        box.addView(c3)
        box.addView(chipCard("Vị trí chữ", PhotoWidget.POS, PhotoWidget.pos(this)) { pick(PhotoWidget.K_POS, it) })
    }

    /** Tùy chỉnh Đồng hồ Robot Future: bộ icon thời tiết. */
    private fun buildRobotOpts() {
        val box = findViewById<LinearLayout>(R.id.llRobotOpts); box.removeAllViews()
        fun pick(key: String, v: Int) {
            Prefs.sp(this).edit().putInt(key, v).apply()
            buildRobotOpts(); renderRobotPreview(); bgWidgets { RobotWidget.updateAll(it) }
        }
        box.addView(chipCard("Bộ icon thời tiết", RongWidget.ICON_SETS, Prefs.i(this, RobotWidget.K_ICON, 1).coerceIn(0, 1)) { pick(RobotWidget.K_ICON, it) })
    }

    private fun renderRobotPreview(retry: Int = 0) {
        try { fitPreview(findViewById(R.id.robotPrev), 340, 235, retry, { renderRobotPreview(it) }) { RobotWidget.render(this) } } catch (e: Throwable) { }
    }

    private fun renderRongPreview(retry: Int = 0) {
        try { fitPreview(findViewById(R.id.rongPrev), 340, 224, retry, { renderRongPreview(it) }) { RongWidget.render(this) } } catch (e: Throwable) { }
    }

    private fun renderMapVnPreview(retry: Int = 0) {
        try { fitPreview(findViewById(R.id.mapvnPrev), 340, 299, retry, { renderMapVnPreview(it) }) { MapVnWidget.render(this) } } catch (e: Throwable) { }
    }

    /** Tùy chỉnh Đồng hồ Bản Đồ VN: màu số ngày, màu thứ, màu bản đồ, hình nền, câu châm ngôn. */
    private fun buildMapVnOpts() {
        val box = findViewById<LinearLayout>(R.id.llMapVnOpts)
        box.removeAllViews()
        val d = resources.displayMetrics.density
        fun changed() { buildMapVnOpts(); renderMapVnPreview(); bgWidgets { MapVnWidget.updateAll(it) } }
        fun card(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundResource(R.drawable.card_opt)
            setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
        }
        fun title(c: LinearLayout, t: String, v: String) {
            c.addView(TextView(this).apply {
                text = android.text.SpannableStringBuilder(t).apply {
                    val st = length; append("  ·  $v")
                    setSpan(android.text.style.ForegroundColorSpan(Color.WHITE), st, length, 0)
                    setSpan(android.text.style.StyleSpan(Typeface.BOLD), st, length, 0)
                }
                setTextColor(0xFFB2EBF2.toInt()); textSize = 13f; setPadding(0, (6 * d).toInt(), 0, (6 * d).toInt())
            })
        }
        fun dotRow(c: LinearLayout, cols: List<Pair<Int, Int>>, names: List<String>, cur: Int, perRow: Int, pick: (Int) -> Unit) {
            cols.indices.chunked(perRow).forEach { idxs ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                for (k in 0 until perRow) {
                    val cell = FrameLayout(this)
                    if (k < idxs.size) {
                        val i = idxs[k]; val sel = i == cur
                        val dot = View(this).apply {
                            background = android.graphics.drawable.LayerDrawable(arrayOf(
                                GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.TRANSPARENT); if (sel) setStroke((2.5f * d).toInt(), Color.WHITE) },
                                GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(cols[i].first, cols[i].second)).apply {
                                    shape = GradientDrawable.OVAL; setStroke((1 * d).toInt(), 0x55FFFFFF)
                                })).apply { val ins = (4f * d).toInt(); setLayerInset(1, ins, ins, ins, ins) }
                            contentDescription = names[i]
                            setOnClickListener { pick(i) }
                        }
                        cell.addView(dot, FrameLayout.LayoutParams((31 * d).toInt(), (31 * d).toInt(), android.view.Gravity.CENTER))
                    }
                    row.addView(cell, LinearLayout.LayoutParams(0, (36 * d).toInt(), 1f))
                }
                c.addView(row)
            }
        }
        val sws = ComboWidget.SWATCHES
        for ((t, key) in listOf("Màu số ngày" to MapVnWidget.K_DAY, "Màu thứ" to MapVnWidget.K_WD)) {
            val c = card(); val cur = Prefs.i(this, key, 1).coerceIn(0, sws.size - 1)
            title(c, t, sws[cur].name)
            dotRow(c, sws.map { it.top to it.bottom }, sws.map { it.name }, cur, ComboWidget.SOLIDS) { i ->
                Prefs.sp(this).edit().putInt(key, i).apply(); changed()
            }
            box.addView(c, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (10 * d).toInt() })
        }
        run {
            val c = card(); val mc = MapVnWidget.MAP_COLS; val cur = Prefs.i(this, MapVnWidget.K_MAP, 0).coerceIn(0, mc.size - 1)
            title(c, "Màu bản đồ", mc[cur].name)
            dotRow(c, mc.map { it.color to it.color }, mc.map { it.name }, cur, mc.size) { i ->
                Prefs.sp(this).edit().putInt(MapVnWidget.K_MAP, i).apply(); changed()
            }
            box.addView(c, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (10 * d).toInt() })
        }
        run {
            val c = card(); val cur = Prefs.i(this, MapVnWidget.K_BG, 0).coerceIn(0, MapVnWidget.BGS.size - 1)
            title(c, "Hình nền", MapVnWidget.BGS[cur])
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            MapVnWidget.BGS.forEachIndexed { i, name ->
                val chip = TextView(this).apply {
                    text = name; textSize = 14f; gravity = android.view.Gravity.CENTER; maxLines = 1; isSingleLine = true
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD)
                    setPadding((8 * d).toInt(), 0, (8 * d).toInt(), 0)
                    background = GradientDrawable().apply {
                        cornerRadius = 20 * d
                        if (i == 1) { colors = intArrayOf(0xFF3A2478.toInt(), 0xFF963C6E.toInt(), 0xFFEC8C28.toInt()); orientation = GradientDrawable.Orientation.TOP_BOTTOM }
                        else setColor(0x22FFFFFF)
                        setStroke((if (i == cur) 2.5f * d else 1f * d).toInt(), if (i == cur) Color.WHITE else 0x55FFFFFF)
                    }
                    setOnClickListener { Prefs.sp(this@MainActivity).edit().putInt(MapVnWidget.K_BG, i).apply(); changed() }
                }
                row.addView(chip, LinearLayout.LayoutParams(0, (44 * d).toInt(), 1f).apply { if (i > 0) marginStart = (12 * d).toInt() })
            }
            c.addView(row)
            box.addView(c, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (10 * d).toInt() })
        }
        run {
            val c = card()
            c.addView(com.google.android.material.switchmaterial.SwitchMaterial(this).apply {
                text = "Hiện câu châm ngôn"; setTextColor(Color.WHITE); isChecked = Prefs.b(this@MainActivity, MapVnWidget.K_QUOTE, true)
                setOnCheckedChangeListener { _, v -> Prefs.sp(this@MainActivity).edit().putBoolean(MapVnWidget.K_QUOTE, v).apply(); renderMapVnPreview(); bgWidgets { MapVnWidget.updateAll(it) } }
            })
            box.addView(c, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (10 * d).toInt() })
        }
    }

    /** Xem trước Đồng Hồ Tết mức 4x4: dựng đúng bản widget Glance (330 x 330 dp) vào khung xem trước. */
    @OptIn(androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi::class)
    /** Số liệu đã đọc cho ô xem trước Đồng Hồ Tết (đọc ở luồng nền, vẽ ở luồng chính). */
    private var tetPrevState: com.example.clockweather.tet.TetUiState? = null

    private fun renderTetPreview() {
        findViewById<TextView>(R.id.tvTetSizes)?.visibility = View.GONE
        val app = applicationContext
        kotlinx.coroutines.MainScope().launch {
            tetPrevState = try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.example.clockweather.tet.TetRepo.load(app) }
            } catch (e: Throwable) { com.example.clockweather.tet.TetMock.sample() }
            drawTetPreview(0)
        }
    }

    /** Vẽ như các widget khác: dựng ở cỡ chuẩn 330x330 dp bằng context của app rồi thu vừa ô xem trước. */
    private fun drawTetPreview(retry: Int) {
        val st = tetPrevState ?: return
        try {
            fitPreview(findViewById(R.id.tetPrev), 330, 330, retry, { drawTetPreview(it) }) {
                com.example.clockweather.tet.TetViews.build(applicationContext, st, com.example.clockweather.tet.TetLevel.L44)
            }
        } catch (e: Throwable) { }
    }

    private fun renderWxCalPreview(retry: Int = 0) {
        try { fitPreview(findViewById(R.id.wxcalPrev), 340, 273, retry, { renderWxCalPreview(it) }) { WeatherCalWidget.render(this) } } catch (e: Throwable) { }
    }

    private fun renderComboPreview(retry: Int = 0) {
        try { fitPreview(findViewById(R.id.comboPrev), 340, 333, retry, { renderComboPreview(it) }) { ComboWidget.render(this) } } catch (e: Throwable) { }
    }

    private fun applyWidgetVisibility() {
        // đang mở Tùy chỉnh của widget nào thì chỉ hiện widget đó (1 đồng hồ, 2 Sơn Thủy, 3 Lịch Tổng Hợp, 4 Đồng hồ Thời Tiết)
        val clock = widgetSel == 0 && (widgetFocus == 0 || widgetFocus == 1)
        val art = widgetSel == 0 && (widgetFocus == 0 || widgetFocus == 2)
        for (id in intArrayOf(R.id.hdrClock, R.id.secWidget)) findViewById<View>(id).visibility = if (clock) View.VISIBLE else View.GONE
        for (id in intArrayOf(R.id.hdrQr, R.id.secQr)) findViewById<View>(id).visibility = if (widgetSel == 1) View.VISIBLE else View.GONE
        for (id in intArrayOf(R.id.hdrArt, R.id.secArt)) findViewById<View>(id).visibility = if (art) View.VISIBLE else View.GONE
        for (id in intArrayOf(R.id.hdrCombo, R.id.secCombo)) findViewById<View>(id).visibility = if (widgetSel == 0 && (widgetFocus == 0 || widgetFocus == 3)) View.VISIBLE else View.GONE
        for (id in intArrayOf(R.id.hdrWxCal, R.id.secWxCal)) findViewById<View>(id).visibility = if (widgetSel == 0 && (widgetFocus == 0 || widgetFocus == 4)) View.VISIBLE else View.GONE
        for (id in intArrayOf(R.id.hdrTet, R.id.secTet)) findViewById<View>(id).visibility = if (widgetSel == 0 && widgetFocus == 0) View.VISIBLE else View.GONE
        for (id in intArrayOf(R.id.hdrMapVn, R.id.secMapVn)) findViewById<View>(id).visibility = if (widgetSel == 0 && (widgetFocus == 0 || widgetFocus == 5)) View.VISIBLE else View.GONE
        for (id in intArrayOf(R.id.hdrRong, R.id.secRong)) findViewById<View>(id).visibility = if (widgetSel == 6 && (widgetFocus == 0 || widgetFocus == 6)) View.VISIBLE else View.GONE
        for (id in intArrayOf(R.id.hdrRobot, R.id.secRobot)) findViewById<View>(id).visibility = if (widgetSel == 6 && (widgetFocus == 0 || widgetFocus == 7)) View.VISIBLE else View.GONE
        for (id in intArrayOf(R.id.hdrPhoto, R.id.secPhoto)) findViewById<View>(id).visibility = if (widgetSel == 7) View.VISIBLE else View.GONE
        for (id in intArrayOf(R.id.hdrMonthW, R.id.secMonthW)) findViewById<View>(id).visibility = if (widgetSel == 2) View.VISIBLE else View.GONE
        findViewById<View>(R.id.secBattery).visibility = if (widgetSel == 3) View.VISIBLE else View.GONE
        findViewById<View>(R.id.secCountdown).visibility = if (widgetSel == 4) View.VISIBLE else View.GONE
        findViewById<View>(R.id.secSystem).visibility = if (widgetSel == 5) View.VISIBLE else View.GONE
    }

    /** Thẻ "Hệ thống": xem trước số liệu thật. */
    /**
     * Xem trước widget Hệ thống: hiện ngay bằng số đo gần nhất (nếu có), còn việc đọc dung lượng bộ nhớ máy
     * (gọi dịch vụ hệ thống, có máy mất vài trăm ms) chạy ở luồng phụ rồi vẽ lại, nên mở thẻ không bị khựng.
     */
    private fun renderSystem(retry: Int = 0) {
        val cached = SystemWidget.last
        if (cached != null) fitPreview(findViewById(R.id.sysPrev), 340, 124, retry, { renderSystem(it) }) { SystemWidget.preview(this, cached) }
        if (retry > 0) return
        Thread {
            val info = try { SystemWidget.read(applicationContext) } catch (e: Throwable) { null } ?: return@Thread
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                fitPreview(findViewById(R.id.sysPrev), 340, 124, 0, { r -> fitPreview(findViewById(R.id.sysPrev), 340, 124, r, { }) { SystemWidget.preview(this, info) } }) { SystemWidget.preview(this, info) }
            }
        }.start()
    }

    /** Thẻ "Pin thiết bị": xem trước, nút xin quyền Bluetooth. */
    private fun renderBattery(retry: Int = 0) {
        fitPreview(findViewById(R.id.batPrev), 340, 124, retry, { renderBattery(it) }) { BatteryWidget.preview(this) }
        findViewById<View>(R.id.btnBatPerm).visibility = if (BatteryWidget.btAllowed(this)) View.GONE else View.VISIBLE
    }

    private val askBt = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) Toast.makeText(this, "Chưa cho phép: widget chỉ hiện pin điện thoại", Toast.LENGTH_SHORT).show()
        BatteryWidget.updateAll(this); renderBattery()
        if (addBatAfterPerm) { addBatAfterPerm = false; addWidgetShortcut(BatteryWidget::class.java) }
    }
    private var addBatAfterPerm = false

    /** Xem trước widget Lịch Tháng ở 3 kích thước (rộng / vừa / nhỏ). */
    private fun renderMonthPreviews(retry: Int = 0) {
        fitPreview(findViewById(R.id.monthPrevFull), 340, 248, retry, { renderMonthPreviews(it) }) { MonthWidget.preview(this, MonthWidget.MODE_FULL) }
        fitPreview(findViewById(R.id.monthPrevGrid), 250, 170, retry, { }) { MonthWidget.preview(this, MonthWidget.MODE_MONTH) }
        fitPreview(findViewById(R.id.monthPrevDay), 160, 170, retry, { }) { MonthWidget.preview(this, MonthWidget.MODE_DAY) }
    }

    /** Hàng nút chọn widget ở đầu tab Widget: chọn nút nào thì hiện thẻ của widget đó bên dưới. */
    private fun setupWidgetChips() {
        val row = findViewById<LinearLayout>(R.id.llWidgetChips)
        val d = resources.displayMetrics.density
        // đang ở tab Widget nên bỏ chữ "Widget" cho gọn; 4 nút một hàng, chia đều bề ngang
        val names = listOf("Đồng Hồ", "Mã QR", "Lịch Tháng", "Pin", "Đếm ngược", "Hệ thống", "Robot", "Ảnh Cá Nhân")
        fun show() {
            applyWidgetVisibility()
            row.removeAllViews()
            if (Tet.on) Tet.clearDeco(row)
            // lưới nút: 4 nút một hàng, nút mới tự xuống hàng dưới (mỗi nút luôn rộng 1/4)
            var line: LinearLayout? = null
            names.forEachIndexed { i, n ->
                if (i % 4 == 0) {
                    line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    row.addView(line, LinearLayout.LayoutParams(-1, -2).apply { if (i > 0) topMargin = (10 * d).toInt() })
                }
                val tv = TextView(this).apply {
                    text = n; setTextColor(Color.WHITE); textSize = 14f
                    gravity = android.view.Gravity.CENTER; maxLines = 1
                    if (i == widgetSel) setTypeface(typeface, Typeface.BOLD)
                    setPadding((8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt())
                    // chữ dài thì tự thu nhỏ cho vừa nút (máy màn hình hẹp hoặc cỡ chữ hệ thống lớn)
                    androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(this, 10, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
                    setOnClickListener { widgetSel = i; if (widgetFocus != 0) setWidgetFocus(0); show(); if (i == 1) renderQrPreview(); if (i == 2) renderMonthPreviews(); if (i == 3) renderBattery(); if (i == 4) renderCountdown(); if (i == 5) renderSystem(); if (i == 6) { renderRongPreview(); renderRobotPreview() }; if (i == 7) renderPhotoPreview() }
                }
                Themes.applyGlass(tv, true)
                val bg = tv.background
                if (i == widgetSel) tv.background = LiquidGlassDrawable(d, 40f, 0x662E93AA, -1, 1f).also { it.hostView = tv; if (Tet.on) it.tetOverride = Tet.SURF_YELLOW }
                if (Tet.on) tv.setTextColor(if (i == widgetSel) Tet.RED_TXT else Tet.BROWN)
                line!!.addView(tv, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i % 4 != 3) marginEnd = (8 * d).toInt() })
                if (Tet.on && i == widgetSel) Tet.deco(tv, R.drawable.tet_no, 30f, 0.08f, 0.1f, key = "chip")
            }
            // hàng cuối chưa đủ 4 nút: thêm ô trống để các nút giữ đúng cỡ
            val rest = (4 - names.size % 4) % 4
            for (k in 0 until rest) line!!.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { if (k < rest - 1) marginEnd = (8 * d).toInt() })
        }
        show()
    }

    private var pausedAt = 0L

    /** Lối tắt thêm widget: thử yêu cầu hệ thống; nếu máy (vd. vivo) không hiện hộp thoại thì hiện hướng dẫn + nút mở màn hình chính. */
    private val ACT_PINNED = "com.example.clockweather.WIDGET_PINNED"
    private var pinOk = false
    private var pinReceiver: android.content.BroadcastReceiver? = null

    /** Tên + cỡ widget để hiện trong hướng dẫn. */
    private fun widgetLabel(cls: Class<*>): String = when (cls) {
        ArtWidget::class.java -> "Đồng hồ Sơn Thủy (4x3)"
        MonthWidget::class.java -> "Lịch Tháng (4x3)"
        MonthGridWidget::class.java -> "Lịch Tháng gọn (3x2)"
        DayCardWidget::class.java -> "Ngày Hôm Nay (2x2)"
        BatteryWidget::class.java -> "Pin thiết bị (2x2)"
        SystemWidget::class.java -> "Hệ thống (2x2)"
        ComboWidget::class.java -> "Đồng hồ Lịch Tổng Hợp (4x4)"
        WeatherCalWidget::class.java -> "Đồng hồ Thời Tiết (4x3)"
        TetWidget::class.java -> "Đồng Hồ Tết (4x4)"
        MapVnWidget::class.java -> "Đồng hồ Bản Đồ VN (4x4)"
        RongWidget::class.java -> "Đồng hồ Future Luxury (4x3)"
        RobotWidget::class.java -> "Đồng hồ Robot Future (4x3)"
        PhotoSquare::class.java -> "Ảnh Cá Nhân (2x2)"
        PhotoWide::class.java -> "Ảnh Cá Nhân (4x2)"
        PhotoBig::class.java -> "Ảnh Cá Nhân (4x4)"
        CountdownWidget::class.java -> "Đếm ngược (2x2)"
        CountdownListWidget::class.java -> "Đếm ngược · danh sách (4x2)"
        QrWidget::class.java -> "Mã QR (4x2)"
        else -> "Đồng hồ (4x3)"
    }

    private fun addWidgetShortcut(cls: Class<*>? = null) {
        val target = cls ?: (if (widgetSel == 1) QrWidget::class.java else ClockWidget::class.java)
        val mgr = AppWidgetManager.getInstance(this)
        pinOk = false
        var requested = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                if (mgr.isRequestPinAppWidgetSupported) {
                    // nhận báo khi launcher thêm xong
                    if (pinReceiver == null) {
                        pinReceiver = object : android.content.BroadcastReceiver() {
                            override fun onReceive(c: android.content.Context, i: Intent) {
                                pinOk = true
                                Toast.makeText(c, "Đã thêm widget ra màn hình chính", Toast.LENGTH_SHORT).show()
                            }
                        }
                        ContextCompat.registerReceiver(this, pinReceiver, android.content.IntentFilter(ACT_PINNED), ContextCompat.RECEIVER_NOT_EXPORTED)
                    }
                    val flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                        (if (Build.VERSION.SDK_INT >= 31) android.app.PendingIntent.FLAG_MUTABLE else 0)
                    val cb = android.app.PendingIntent.getBroadcast(this, 7701, Intent(ACT_PINNED).setPackage(packageName), flags)
                    requested = mgr.requestPinAppWidget(ComponentName(this, target), null, cb)
                }
            } catch (e: Exception) { requested = false }
        }
        if (!requested) { showWidgetGuide(target, false); return }
        Toast.makeText(this, "Đang mở hộp thoại thêm widget…", Toast.LENGTH_SHORT).show()
        // vivo/Oppo… thường báo "đã gửi" nhưng chặn im lặng (thiếu quyền lối tắt màn hình chính).
        // Nếu sau 2,5 giây chưa thêm được và app vẫn đang ở trước (không có hộp thoại nào che) → hiện hướng dẫn.
        handler.postDelayed({
            if (!pinOk && !isFinishing && hasWindowFocus()) showWidgetGuide(target, true)
        }, 2500)
    }

    override fun onDestroy() {
        pinReceiver?.let { try { unregisterReceiver(it) } catch (e: Exception) { } }
        pinReceiver = null
        super.onDestroy()
    }

    private fun showWidgetGuide(cls: Class<*>, blocked: Boolean) {
        val head = if (blocked)
            "Máy chưa cho app tự thêm widget. Trên vivo/Oppo/Xiaomi hãy bật quyền \"Lối tắt trên màn hình chính\" (Cài đặt → Ứng dụng → Đồng hồ Thời tiết → Quyền) rồi bấm thêm lại, hoặc thêm thủ công:\n\n"
        else "Máy của bạn không hỗ trợ thêm tự động. Làm thủ công:\n\n"
        AlertDialog.Builder(this)
            .setTitle("Thêm widget ra màn hình chính")
            .setMessage(head +
                "1. Bấm \"Về màn hình chính\" bên dưới.\n" +
                "2. Nhấn giữ vùng trống (hoặc chụm hai ngón tay) trên màn hình chính.\n" +
                "3. Chọn \"Widget\" (vivo: \"Tiện ích\" / \"Công cụ\").\n" +
                "4. Tìm \"Đồng hồ Thời tiết\", nhấn giữ widget \"${widgetLabel(cls)}\" rồi kéo thả ra màn hình.")
            .setPositiveButton("Về màn hình chính") { _, _ ->
                startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            .setNeutralButton("Mở quyền") { _, _ ->
                try {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                } catch (e: Exception) { }
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (ready) handleIntent(intent)   // chưa dựng xong thì initMain() sẽ tự xử lý intent
    }

    private fun handleIntent(i: Intent?) {
        val t = i?.getIntExtra("tab", -1) ?: -1
        val ws = i?.getIntExtra("wsel", -1) ?: -1
        if (ws in 0..7) { widgetSel = ws; try { setupWidgetChips(); if (ws == 4) renderCountdown(); if (ws == 5) renderSystem(); if (ws == 7) renderPhotoPreview() } catch (e: Throwable) { } }
        if (t in 0..4) findViewById<TabLayout>(R.id.tabMain).getTabAt(t)?.select()
    }

    override fun onResume() {
        super.onResume()
        if (ready) resumeWork(first = false)
        // vừa đặt / gỡ widget ảnh ngoài màn hình: cập nhật mục "Ảnh cho từng widget"
        if (ready && widgetFocus == 8) try { buildPhotoOpts() } catch (e: Throwable) { }
    }

    /** Việc làm mỗi lần quay lại app. first = ngay sau khi dựng giao diện (initMain đã refreshAll rồi, không làm lại). */
    private fun resumeWork(first: Boolean) {
        LiquidLight.start(this)
        try { renderQrPreview() } catch (e: Throwable) { }
        clearOldAlarms()
        clockTools.resume()
        permPane.refresh()
        if (widgetSel == 3) try { renderBattery() } catch (e: Throwable) { }
        if (widgetSel == 5) try { renderSystem() } catch (e: Throwable) { }
        bgWidgets { BatteryWidget.updateAll(it); SystemWidget.updateAll(it) }
        try { updatePane.resume() } catch (e: Throwable) { }
        if (!first) refreshAll()
        if (System.currentTimeMillis() - Prefs.sp(this).getLong("w_time", 0L) > 30 * 60 * 1000L) fetchWeather(false)
        firstTick = true
        handler.post(tick)
        if (hasLocPerm() && System.currentTimeMillis() - lastLocAt > 10 * 60 * 1000L) locateNow(false)
    }

    override fun onPause() {
        if (!ready) { super.onPause(); return }
        try { QrWidget.updateAll(this) } catch (e: Throwable) { }
        super.onPause()
        LiquidLight.stop()
        clockTools.pause()
        pausedAt = System.currentTimeMillis()
        handler.removeCallbacks(tick)
    }

    // ---------- vị trí GPS ----------
    private var lastLocAt = 0L
    private fun hasLocPerm() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Lấy vị trí GPS chính xác (ưu tiên GPS vệ tinh), dùng đúng tọa độ đó để tải thời tiết. */
    @Suppress("MissingPermission")
    private fun locateNow(showMsg: Boolean) {
        if (!hasLocPerm()) return
        lastLocAt = System.currentTimeMillis()
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        val providers = lm.getProviders(true)
        if (providers.isEmpty()) { if (showMsg) toast("Hãy bật Vị trí (GPS) trong cài đặt của máy."); return }
        var best: Location? = null
        for (p in providers) {
            val l: Location = (try { lm.getLastKnownLocation(p) } catch (e: Exception) { null }) ?: continue
            if (best == null || l.time > best!!.time) best = l
        }
        // vị trí vừa có (dưới 2 phút) và sai số nhỏ thì dùng luôn
        if (best != null && System.currentTimeMillis() - best!!.time < 2 * 60 * 1000L && best!!.accuracy <= 50f) { applyLocation(best!!, showMsg); return }
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val prov = when {
            fine && providers.contains(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            providers.contains(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            providers.contains(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> providers[0]
        }
        if (showMsg) toast("Đang lấy vị trí chính xác…")
        val cs = CancellationSignal()
        var done = false
        val h = Handler(Looper.getMainLooper())
        fun finish(loc: Location?) {
            if (done) return
            done = true
            val l = loc ?: best
            if (l != null) applyLocation(l, showMsg) else if (showMsg) toast("Không lấy được vị trí. Hãy ra nơi thoáng hoặc bật Vị trí.")
        }
        // quá 15 giây mà chưa có vị trí mới thì dùng vị trí tốt nhất đang có
        h.postDelayed({ if (!done) { cs.cancel(); finish(null) } }, 15000)
        try {
            LocationManagerCompat.getCurrentLocation(lm, prov, cs, ContextCompat.getMainExecutor(this)) { loc ->
                h.removeCallbacksAndMessages(null); finish(loc)
            }
        } catch (e: Exception) { h.removeCallbacksAndMessages(null); finish(null) }
    }

    private fun applyLocation(loc: Location, showMsg: Boolean) {
        WeatherRepo.savePlace(this, loc.latitude, loc.longitude)
        if (showMsg) toast("Đã lấy vị trí chính xác (sai số khoảng " + loc.accuracy.toInt() + " m)")
        fetchWeather(false)
        // tên phường / xã, tỉnh / thành và nước (nếu máy có dịch vụ địa chỉ); ở nước ngoài thì không gán tỉnh VN
        thread {
            if (WeatherRepo.geocode(applicationContext, loc.latitude, loc.longitude)) runOnUiThread { refreshAll() }
        }
    }

    /** Mở trang xin quyền vị trí (dùng cho mục Quyền ứng dụng). */
    fun requestLocation() {
        askLocation.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
    }

    // ---------- helpers ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    /** Màn hình "Cài đặt lịch" (kính, toàn màn hình): dùng lại khối công tắc secCalendar. */
    private fun showCalSettings() {
        val sec = findViewById<LinearLayout>(R.id.secCalendar)
        val home = sec.parent as? android.view.ViewGroup ?: return
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val dlg = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar)
        val root = android.widget.FrameLayout(this)
        root.addView(ImageView(this).apply { setImageResource(R.drawable.bg_theme2); scaleType = ImageView.ScaleType.CENTER_CROP }, android.widget.FrameLayout.LayoutParams(-1, -1))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(24)) }
        root.addView(android.widget.ScrollView(this).apply { overScrollMode = View.OVER_SCROLL_NEVER; addView(col) }, android.widget.FrameLayout.LayoutParams(-1, -1))
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
        head.addView(TextView(this).apply {
            text = "‹"; textSize = 30f; setTextColor(Color.WHITE); gravity = android.view.Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(52), dp(52)); Themes.applyGlass(this, true)
            setOnClickListener { dlg.dismiss() }
        })
        head.addView(TextView(this).apply { text = "Cài đặt lịch"; textSize = 20f; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD); setPadding(dp(16), 0, 0, 0) })
        col.addView(head)
        val idx = home.indexOfChild(sec)
        home.removeView(sec)
        sec.visibility = View.VISIBLE
        col.addView(sec, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })
        dlg.setOnDismissListener {
            col.removeView(sec); sec.visibility = View.GONE
            home.addView(sec, idx.coerceIn(0, home.childCount))
        }
        dlg.setContentView(root)
        dlg.window?.setLayout(-1, -1)
        dlg.window?.decorView?.viewTreeObserver?.addOnScrollChangedListener { GlassBackdrop.invalidateAll() }
        dlg.show()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun sw(id: Int, key: String, def: Boolean) {
        val s = findViewById<CompoundButton>(id)
        s.isChecked = Prefs.b(this, key, def)
        s.setOnCheckedChangeListener { _, v -> Prefs.sp(this).edit().putBoolean(key, v).apply(); onChanged(key) }
    }

    private fun spinner(id: Int, key: String, items: List<String>) {
        val s = findViewById<Spinner>(id)
        s.adapter = glassAdapter(items)
        glassPopup(s)
        val def = when (key) { "wstyle" -> 1; "wtheme" -> 2; "wcard" -> 1; "shelf_style" -> 2; else -> 0 }  // mặc định: Kính lỏng iOS + chủ đề Đêm; widget: Bàn Kính 5D + Glass Slab
        s.setSelection(Prefs.i(this, key, def))
        s.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, rowId: Long) {
                if (pos != Prefs.i(this@MainActivity, key, def)) {
                    Prefs.sp(this@MainActivity).edit().putInt(key, pos).apply(); onChanged(key)
                }
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
    }

    private fun seek(id: Int, key: String, min: Int, def: Int, label: Int, fmt: (Int) -> String) {
        val s = findViewById<SeekBar>(id); val tv = findViewById<TextView>(label)
        val v = Prefs.i(this, key, def)
        s.progress = v - min; tv.text = fmt(v)
        s.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) { tv.text = fmt(p + min) }
            override fun onStartTrackingTouch(sb: SeekBar) {}
            override fun onStopTrackingTouch(sb: SeekBar) {
                Prefs.sp(this@MainActivity).edit().putInt(key, sb.progress + min).apply(); onChanged(key)
            }
        })
    }

    private fun onChanged(key: String) {
        refreshAll()
        if (key == "city") fetchWeather(false)
    }

    /** Tab đang chọn in đậm, các tab khác chữ thường (kiểu thanh viên thuốc). */
    private fun boldSelectedTab() {
        val tl = findViewById<TabLayout>(R.id.tabMain)
        for (i in 0 until tl.tabCount) {
            val tabView = tl.getTabAt(i)?.view ?: continue
            for (c in 0 until tabView.childCount) {
                val child = tabView.getChildAt(c)
                if (child is TextView) child.setTypeface(null, if (i == tl.selectedTabPosition) Typeface.BOLD else Typeface.NORMAL)
            }
        }
    }

    private fun renderTab() {
        when (curTab) {
            1 -> calPane.refresh()
            2 -> renderForecast()
            3 -> { renderPreview(); renderArtPreview() }
            4 -> StylePane(this).refresh()
        }
    }

    private fun refreshAll() {
        applyTheme()
        findViewById<View>(R.id.llSecApp).visibility = if (Prefs.i(this, "clock_style", 1) == 1) View.GONE else View.VISIBLE   // giây trong app (kiểu thẻ lật)
        val c = Calendar.getInstance()
        findViewById<TextView>(R.id.tvDate).text = Vn.dateLine(c)
        findViewById<TextView>(R.id.tvLunar).apply {
            text = Vn.lunarLine(c)
            visibility = if (Prefs.b(this@MainActivity, "lunar_on", true)) View.VISIBLE else View.GONE
        }
        val artOn = Prefs.i(this, "clock_style", 1) == 1
        findViewById<View>(R.id.tvDate).visibility = if (artOn) View.GONE else View.VISIBLE
        if (artOn) findViewById<View>(R.id.tvLunar).visibility = View.GONE
        val hol = Holidays.todayLabel(this)
        findViewById<View>(R.id.cardClock).visibility = if (artOn && hol == null) View.GONE else View.VISIBLE
        findViewById<TextView>(R.id.tvHoliday).apply {
            text = hol ?: ""
            visibility = if (hol != null) View.VISIBLE else View.GONE
        }
        updateFlip()
        renderWeather()
        renderTab()
        updateClockStyle()
        bgWidgets { ClockWidget.updateAll(it) }
    }

    /** Việc vẽ lại widget ngoài màn hình chạy ở luồng nền, không làm khựng giao diện app. */
    private val bgExec = java.util.concurrent.Executors.newSingleThreadExecutor()
    private fun bgWidgets(job: (android.content.Context) -> Unit) {
        val app = applicationContext
        try { bgExec.execute { try { job(app) } catch (e: Throwable) { } } } catch (e: Throwable) { }
    }

    /** Kiểu đồng hồ trong app: 1 = đồng hồ nghệ thuật (mặc định), 0 = thẻ số lật cũ. */
    fun updateClockStyle() {
        val art = Prefs.i(this, "clock_style", 1) == 1
        findViewById<View>(R.id.artClock).visibility = if (art) View.VISIBLE else View.GONE
        for (id in intArrayOf(R.id.llWxRow, R.id.tvCond, R.id.llFlipRow, R.id.llSecApp)) findViewById<View>(id).visibility = if (art) View.GONE else View.VISIBLE
        if (!art) findViewById<View>(R.id.artClock).invalidate()
    }

    // ---------- hoạt ảnh lật số ----------
    private fun updateFlip() {
        val c = Calendar.getInstance()
        val h24 = Prefs.b(this, "h24", true)
        val h = if (h24) c.get(Calendar.HOUR_OF_DAY) else c.get(Calendar.HOUR).let { if (it == 0) 12 else it }
        val anim = false
        findViewById<FlipCardView>(R.id.flipH).setValue(String.format("%02d", h), anim)
        findViewById<FlipCardView>(R.id.flipM).setValue(String.format("%02d", c.get(Calendar.MINUTE)), anim)
        firstTick = false
    }

    /** Áp dụng chủ đề, ảnh nền, kiểu kính cho giao diện app. */
    private fun applyTheme() {
        if (appliedKey == "grad") return
        appliedKey = "grad"
        val bg = findViewById<ImageView>(R.id.appBg)
        bg.setImageResource(if (Tet.on) R.drawable.tet_nen_ca_ro else R.drawable.bg_theme2)
        findViewById<View>(R.id.scrim).setBackgroundColor(Color.TRANSPARENT)   // bỏ lớp tối cho nền sáng hơn
        bg.addOnLayoutChangeListener { _, l, t2, r, b, ol, ot, orr, ob ->
            if (GlassBackdrop.bmp == null || r - l != orr - ol || b - t2 != ob - ot) { GlassBackdrop.build(bg, 25); GlassBackdrop.invalidateAll(true) }
        }
        if (bg.width > 0) { GlassBackdrop.build(bg, 25); GlassBackdrop.invalidateAll(true) }
        window.decorView.viewTreeObserver.addOnScrollChangedListener { GlassBackdrop.invalidateAll() }

        updateClockStyle()
        for (id in listOf(R.id.cardClock, R.id.cardTools, R.id.boxMonth, R.id.cardDay, R.id.cardTrend,
            R.id.secCalendar, R.id.secPerms, R.id.secWidget, R.id.secQr, R.id.secArt, R.id.secCombo, R.id.secTet, R.id.secWxCal, R.id.secMapVn, R.id.secRong, R.id.secRobot, R.id.secPhoto, R.id.secMonthW, R.id.secBattery, R.id.secCountdown, R.id.secSystem)) {
            Themes.applyGlass(findViewById<View>(id))
        }
        for (id in listOf(R.id.btnRefresh2, R.id.barCal, R.id.btnToday, R.id.btnAddEvent, R.id.btnCalSettings, R.id.btnWidgetOpts, R.id.btnQrOpts, R.id.btnArtOpts, R.id.btnAddArt, R.id.btnAddMonth, R.id.btnAddMonthGrid, R.id.btnAddDayCard, R.id.btnAddBattery, R.id.btnBatPerm, R.id.btnAddCombo, R.id.btnAddWxCal, R.id.btnAddTet, R.id.btnWxCalOpts, R.id.btnAddMapVn, R.id.btnMapVnOpts, R.id.btnAddRong, R.id.btnRongOpts, R.id.btnAddRobot, R.id.btnRobotOpts, R.id.btnPhotoOpts, R.id.btnAddPhotoS, R.id.btnAddPhotoW, R.id.btnAddPhotoB, R.id.btnComboOpts, R.id.btnCdOpts, R.id.btnCdAdd, R.id.btnAddCd, R.id.btnAddCdList, R.id.btnAddSystem, R.id.btnHowAdd, R.id.btnAddWidget, R.id.tabMain)) {
            Themes.applyGlass(findViewById<View>(id), true)
        }
        val acc = Themes.accent(this)
        if (Tet.on) {
            TetScreens.apply(this)
        } else findViewById<TabLayout>(R.id.tabMain).apply {
            setTabTextColors(Color.parseColor("#CCFFFFFF"), Color.WHITE)
            setSelectedTabIndicator(LiquidGlassDrawable(resources.displayMetrics.density, 40f, 0x662E93AA, -1, 1f).also { it.hostView = this })
        }
        findViewById<View>(R.id.previewBox).setBackgroundResource(Themes.bgs[2])
    }


    private fun fetchWeather(showResult: Boolean) {
        thread {
            val w = WeatherRepo.fetch(this)
            val err = WeatherRepo.lastError(this)
            runOnUiThread {
                renderWeather(); renderTab(); renderTetPreview()
                if (showResult) {
                    if (err == null && w != null) toast("Đã cập nhật thời tiết")
                    else toast("Không tải được thời tiết. Kiểm tra mạng.\n" + (err ?: ""))
                }
            }
            ClockWidget.updateAll(this)
        }
    }

    // ---------- đồng hồ / thời tiết ----------
    private fun renderWeather() {
        findViewById<TextView>(R.id.tvCity).text = WeatherRepo.cityName(this)
        val w = WeatherRepo.cached(this)
        if (w == null) {
            findViewById<TextView>(R.id.tvCond).text = if (WeatherRepo.lastError(this) != null) "Chưa tải được (bấm Làm mới)" else "Đang tải…"
            return
        }
        val (txt, icon) = WeatherRepo.desc(w.code, w.isDay, w.wind)
        findViewById<TextView>(R.id.tvCond).text = txt
        findViewById<TextView>(R.id.tvTemp).text = WeatherRepo.fmt(this, w.temp)
    }

    // ---------- lịch cả năm ----------
    fun buildYear() {
        val ll = findViewById<LinearLayout>(R.id.llYear)
        ll.removeAllViews()
        findViewById<TextView>(R.id.tvMonth).text = "Năm $calYear • ${LunarCalendar.canChi(calYear)}"
        val today = Calendar.getInstance()
        for (m in 0..11) ll.addView(monthView(calYear, m, today))
        if (calYear == today.get(Calendar.YEAR)) {
            val sv = findViewById<ScrollView>(R.id.scrollYear)
            sv.post { sv.scrollTo(0, ll.getChildAt(today.get(Calendar.MONTH)).top) }
        }
    }

    private fun monthView(y: Int, m: Int, today: Calendar): LinearLayout {
        val mon = Prefs.b(this, "wk_mon", true)
        val showL = Prefs.b(this, "lunar_on", true)
        val showH = Prefs.b(this, "hol_on", true)
        val showE = Prefs.b(this, "ev_on", false) && Events.hasPerm(this)
        val evs: Map<Int, List<String>> = if (showE) Events.byDay(this, y, m) else emptyMap()
        val red = Color.parseColor("#FF8A80"); val gold = Color.parseColor("#FFD54F")
        val notes = StringBuilder()

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            also { Themes.applyGlass(it) }
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, dp(10)) }
        }
        box.addView(TextView(this).apply {
            text = "Tháng ${m + 1}"; textSize = 18f; setTypeface(typeface, Typeface.BOLD); setPadding(dp(6), 0, 0, dp(4))
        })
        val g = GridLayout(this).apply { columnCount = 7 }
        val heads = if (mon) listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN") else listOf("CN", "T2", "T3", "T4", "T5", "T6", "T7")
        heads.forEachIndexed { i, h ->
            g.addView(cell(h, 0, i, 13f).apply { setTextColor(if (h == "CN") red else Themes.accent(this@MainActivity)) })
        }
        val first = Calendar.getInstance().apply { clear(); set(y, m, 1, 12, 0) }
        val dow = first.get(Calendar.DAY_OF_WEEK)
        val offset = if (mon) (dow + 5) % 7 else dow - 1
        for (d in 1..first.getActualMaximum(Calendar.DAY_OF_MONTH)) {
            val idx = offset + d - 1
            val tv = cell("$d", 1 + idx / 7, idx % 7, 14f)
            val l = LunarCalendar.convert(d, m + 1, y)
            val hol = if (showH) Holidays.list(d, m + 1, y, l) else emptyList()
            val ev = evs[d]

            var bot = if (showL) (if (l.day == 1) "${l.day}/${l.month}" else "${l.day}") else ""
            if (ev != null) bot += if (bot.isEmpty()) "●" else " ●"
            val top = "$d"
            val s = SpannableString(if (bot.isEmpty()) top else "$top\n$bot")
            if (bot.isNotEmpty()) {
                s.setSpan(RelativeSizeSpan(0.62f), top.length + 1, s.length, 0)
                s.setSpan(ForegroundColorSpan(Color.parseColor("#B2EBF2")), top.length + 1, s.length, 0)
                if (ev != null) s.setSpan(ForegroundColorSpan(Color.parseColor("#FFAB91")), s.length - 1, s.length, 0)
            }
            tv.text = s

            if (idx % 7 == (if (mon) 6 else 0)) tv.setTextColor(red)
            if (hol.isNotEmpty()) tv.setTextColor(if (hol.any { Holidays.isOff(it) }) red else gold)
            if (today.get(Calendar.YEAR) == y && today.get(Calendar.MONTH) == m && today.get(Calendar.DAY_OF_MONTH) == d) {
                tv.background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat(); setColor(Themes.accent(this@MainActivity))
                }
                tv.setTextColor(Color.parseColor("#102027"))
            }
            g.addView(tv)
            if (hol.isNotEmpty()) notes.append("• $d/${m + 1}: ${hol.joinToString(", ")}\n")
            ev?.forEach { notes.append("• $d/${m + 1}: $it\n") }
        }
        box.addView(g)
        if (notes.isNotEmpty()) {
            box.addView(TextView(this).apply {
                text = notes.toString().trim(); textSize = 12.5f
                setTextColor(Color.parseColor("#E0F7FA")); setPadding(dp(6), dp(8), dp(6), 0)
            })
        }
        return box
    }

    private fun cell(text: String, row: Int, col: Int, size: Float) = TextView(this).apply {
        this.text = text
        gravity = Gravity.CENTER
        setPadding(0, dp(4), 0, dp(4))
        textSize = size
        layoutParams = GridLayout.LayoutParams(GridLayout.spec(row), GridLayout.spec(col, 1f)).apply {
            width = 0; setMargins(1, 1, 1, 1)
        }
    }

    // ---------- dự báo 7 ngày ----------
    private val weatherPane by lazy { WeatherPane(this) }
    private fun renderForecast() { weatherPane.refresh() }

    // ---------- xem trước widget ----------
    /**
     * Xem trước widget: launcher (vivo) vẽ widget với mật độ nhỏ hơn app khoảng 13% (đo từ ảnh chụp: chữ, icon, lề
     * đều nhỏ hơn ~1,15 lần với cùng chiều rộng). Nên vẽ widget vào khung lớn hơn 1/LAUNCHER_SCALE rồi thu lại,
     * tỉ lệ rộng : cao ≈ 1,37 như widget thật.
     */
    private fun renderPreview(retry: Int = 0) {
        val box = findViewById<FrameLayout>(R.id.previewBox)
        fitPreview(box, 330, 241, retry, { renderPreview(it) }) { ClockWidget.build(this, 330, 241) }
    }

    // ---------- dòng chữ + icon trên widget ----------
    private val hdrHandler = Handler(Looper.getMainLooper())
    private val hdrApply = Runnable { ClockWidget.updateAll(this); if (curTab == 3) renderPreview() }

    private fun setupHeaderText() {
        val et = findViewById<EditText>(R.id.etHdr)
        et.setText(Prefs.s(this, "hdr_text", "Design by A Thưởng"))
        et.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(e: android.text.Editable?) {
                Prefs.sp(this@MainActivity).edit().putString("hdr_text", e?.toString() ?: "").apply()
                hdrHandler.removeCallbacks(hdrApply); hdrHandler.postDelayed(hdrApply, 500)
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
    }

    private fun setupHeaderIcons() {
        val row = findViewById<LinearLayout>(R.id.llHdrIcons)
        val dp = resources.displayMetrics.density
        fun paint() {
            row.removeAllViews()
            val cur = Prefs.i(this, "hdr_icon", 1)
            HeaderArt.ICONS.forEachIndexed { i, ic ->
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    setPadding((8 * dp).toInt(), (6 * dp).toInt(), (8 * dp).toInt(), (6 * dp).toInt())
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        .apply { marginEnd = (8 * dp).toInt() }
                    background = GradientDrawable().apply {
                        cornerRadius = 14 * dp
                        setColor(if (i == cur) 0x33FFFFFF else 0x14FFFFFF)
                        setStroke((if (i == cur) 2 else 1).times(dp).toInt(), if (i == cur) 0xFFFFD54F.toInt() else 0x33FFFFFF)
                    }
                }
                val box = FrameLayout(this).apply { layoutParams = LinearLayout.LayoutParams((84 * dp).toInt(), (44 * dp).toInt()) }
                if (ic.left != 0) {
                    box.addView(ImageView(this).apply { setImageResource(ic.left); layoutParams = FrameLayout.LayoutParams((40 * dp).toInt(), (40 * dp).toInt(), Gravity.CENTER_VERTICAL or Gravity.START) })
                    box.addView(ImageView(this).apply {
                        if (ic.right != null) setImageResource(ic.right) else { setImageResource(ic.left); scaleX = -1f }
                        layoutParams = FrameLayout.LayoutParams((40 * dp).toInt(), (40 * dp).toInt(), Gravity.CENTER_VERTICAL or Gravity.END) })
                } else {
                    box.addView(TextView(this).apply { text = "✕"; textSize = 20f; setTextColor(0xFFFFFFFF.toInt()); gravity = Gravity.CENTER; layoutParams = FrameLayout.LayoutParams(-1, -1) })
                }
                cell.addView(box)
                cell.addView(TextView(this).apply { text = ic.name; textSize = 11f; setTextColor(0xFFFFFFFF.toInt()); gravity = Gravity.CENTER })
                cell.setOnClickListener {
                    Prefs.sp(this).edit().putInt("hdr_icon", i).apply(); paint()
                    hdrHandler.removeCallbacks(hdrApply); hdrHandler.post(hdrApply)
                }
                row.addView(cell)
            }
        }
        paint()
    }

    // ---------- danh sách màu chữ: nền kính tối, mỗi dòng hiện đúng màu của nó ----------
    private fun colorPreview(ci: Int, t: String): CharSequence {
        val cols = HeaderArt.colorsFor(ci)
        val sp = SpannableString(t)
        if (cols.size == 1) { sp.setSpan(ForegroundColorSpan(cols[0]), 0, t.length, 0); return sp }
        val ev = android.animation.ArgbEvaluator()
        val n = t.length
        for (i in 0 until n) {
            val pos = (if (n > 1) i / (n - 1f) else 0f) * (cols.size - 1)
            val k = pos.toInt().coerceAtMost(cols.size - 2)
            val c = ev.evaluate(pos - k, cols[k], cols[k + 1]) as Int
            sp.setSpan(ForegroundColorSpan(c), i, i + 1, 0)
        }
        return sp
    }

    /** Nền danh sách thả xuống kiểu kính: dải màu trong mờ, viền sáng, bo tròn. */
    private fun glassPopup(s: Spinner) {
        val dp = resources.displayMetrics.density
        val body = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFA285A78.toInt(), 0xFA2E3A7E.toInt(), 0xFA512E78.toInt())).apply {
            cornerRadius = 20 * dp; setStroke((1.3f * dp).toInt().coerceAtLeast(1), 0x99FFFFFF.toInt())
        }
        val shine = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x40FFFFFF, 0x00FFFFFF)).apply { cornerRadius = 20 * dp }
        // chừa lề trong để các dòng cuộn nằm gọn trong khung bo góc, không tràn qua viền
        s.setPopupBackgroundDrawable(android.graphics.drawable.LayerDrawable(arrayOf(body, shine)).apply {
            setPadding((6 * dp).toInt(), (10 * dp).toInt(), (6 * dp).toInt(), (10 * dp).toInt())
        })
    }

    private fun glassAdapter(items: List<String>): ArrayAdapter<String> {
        val dp = resources.displayMetrics.density
        return object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items) {
            override fun getDropDownView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
                val v = super.getDropDownView(position, convertView, parent) as TextView
                v.setTextColor(Color.WHITE); v.textSize = 16f
                v.setPadding((20 * dp).toInt(), (13 * dp).toInt(), (20 * dp).toInt(), (13 * dp).toInt())
                val sel = (parent as? android.widget.AbsListView)?.checkedItemPosition == position || (parent as? Spinner)?.selectedItemPosition == position
                v.background = GradientDrawable().apply { cornerRadius = 14 * dp; setColor(if (sel) 0x33FFFFFF else Color.TRANSPARENT) }
                return v
            }
        }.apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
    }

    /** Danh sách font: mỗi tên font được viết bằng chính font đó để dễ chọn. */
    private fun styleFontSpinner() {
        val s = findViewById<Spinner>(R.id.spHdrFont)
        val dp = resources.displayMetrics.density
        val fonts = HeaderArt.FONTS
        val tfs = fonts.map { f -> try { androidx.core.content.res.ResourcesCompat.getFont(this, f.res) } catch (e: Throwable) { null } }
        s.adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, fonts.map { it.name }) {
            override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
                val v = super.getView(position, convertView, parent) as TextView
                v.typeface = tfs[position] ?: Typeface.DEFAULT; v.textSize = 17f
                return v
            }
            override fun getDropDownView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
                val v = super.getDropDownView(position, convertView, parent) as TextView
                v.typeface = tfs[position] ?: Typeface.DEFAULT
                v.setTextColor(Color.WHITE); v.textSize = 15f
                v.isSingleLine = true; v.ellipsize = android.text.TextUtils.TruncateAt.END
                v.minHeight = 0; v.minimumHeight = 0
                // mỗi font một khung kính riêng, cách nhau một chút
                val sel = s.selectedItemPosition == position
                val card = GlassItemDrawable(dp, sel)
                // đặt nền trước rồi mới đặt lề: InsetDrawable tự ghi đè lề của chữ
                v.background = android.graphics.drawable.InsetDrawable(card, (6 * dp).toInt(), (3 * dp).toInt(), (6 * dp).toInt(), (3 * dp).toInt())
                v.setPadding((22 * dp).toInt(), (12 * dp).toInt(), (22 * dp).toInt(), (12 * dp).toInt())
                v.gravity = android.view.Gravity.CENTER
                return v
            }
        }.apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        s.setSelection(Prefs.i(this, "hdr_font", 0).coerceIn(fonts.indices))
        glassPopup(s)
    }

    private fun styleColorSpinner() {
        val s = findViewById<Spinner>(R.id.spHdrColor)
        val dp = resources.displayMetrics.density
        val items = HeaderArt.COLORS
        s.adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items) {
            override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
                val v = super.getView(position, convertView, parent) as TextView
                v.text = colorPreview(position, items[position]); v.setTypeface(null, Typeface.BOLD)
                return v
            }
            override fun getDropDownView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
                val v = super.getDropDownView(position, convertView, parent) as TextView
                v.text = colorPreview(position, items[position]); v.setTypeface(null, Typeface.BOLD)
                v.textSize = 15f
                v.isSingleLine = true; v.ellipsize = android.text.TextUtils.TruncateAt.END
                v.minHeight = 0; v.minimumHeight = 0
                // mỗi màu một khung kính riêng, giống danh sách font
                val sel = s.selectedItemPosition == position
                val card = GlassItemDrawable(dp, sel)
                // đặt nền trước rồi mới đặt lề: InsetDrawable tự ghi đè lề của chữ
                v.background = android.graphics.drawable.InsetDrawable(card, (6 * dp).toInt(), (3 * dp).toInt(), (6 * dp).toInt(), (3 * dp).toInt())
                v.setPadding((22 * dp).toInt(), (12 * dp).toInt(), (22 * dp).toInt(), (12 * dp).toInt())
                v.gravity = android.view.Gravity.CENTER
                return v
            }
        }.apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        s.setSelection(Prefs.i(this, "hdr_color", 0).coerceIn(items.indices))
        glassPopup(s)
    }
}
