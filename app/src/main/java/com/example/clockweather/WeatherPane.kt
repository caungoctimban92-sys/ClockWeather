package com.example.clockweather

import android.graphics.Color
import android.graphics.Typeface
import android.content.Intent
import android.net.Uri
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Calendar

/** Tab Thời tiết: nhiệt độ lớn, dải theo giờ, biểu đồ 24 giờ, dự báo 7 ngày. */
class WeatherPane(private val act: MainActivity) {
    private val d = act.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()
    private fun <T : android.view.View> v(id: Int): T = act.findViewById(id)

    private var pinReady = false
    private fun setupPin() {
        if (pinReady) return
        pinReady = true
        val pin = v<LinearLayout>(R.id.pinWeather)
        try { Themes.applyGlass(pin) } catch (e: Throwable) { }
        // nền tối mờ dưới lớp kính: nội dung cuộn bên dưới không còn lộ xuyên qua, chữ không đè nhau
        if (!Tet.on) try {   // giao diện Tết: thẻ kem đã đục, không cần lớp tối
            val dark = android.graphics.drawable.GradientDrawable().apply { cornerRadius = 24f * act.resources.displayMetrics.density; setColor(0xE6101C34.toInt()) }
            pin.background = android.graphics.drawable.LayerDrawable(arrayOf(dark, pin.background ?: android.graphics.drawable.ColorDrawable(0)))
        } catch (e: Throwable) { }
        val sv = v<android.widget.ScrollView>(R.id.scrollWeather)
        val hdr = v<android.view.View>(R.id.hdrWeather)
        sv.setOnScrollChangeListener { _, _, y, _, _ ->
            val hb = hdr.bottom.toFloat().coerceAtLeast(1f)
            val start = hb * 0.45f; val end = hb * 0.85f
            val p = ((y - start) / (end - start)).coerceIn(0f, 1f)
            pin.alpha = p
            pin.translationY = (p - 1f) * dp(28)
            pin.visibility = if (p > 0.01f) android.view.View.VISIBLE else android.view.View.GONE
            hdr.alpha = 1f - p
        }
    }

    fun refresh() {
        setupPin()
        v<TextView>(R.id.tvWCity).text = WeatherRepo.cityName(act)
        v<TextView>(R.id.tvWUpd).text = "Cập nhật: " + WeatherRepo.updatedAt(act)
        val w = WeatherRepo.cached(act)
        val hourly = v<LinearLayout>(R.id.llHourly); hourly.removeAllViews()
        val trendCard = v<android.view.View>(R.id.cardTrend)
        val ll = v<LinearLayout>(R.id.llForecast); ll.removeAllViews()
        val info = v<LinearLayout>(R.id.llInfo); info.removeAllViews()
        if (w == null) {
            v<TextView>(R.id.tvWTemp).text = "--°"
            v<TextView>(R.id.tvWNow).text = if (WeatherRepo.lastError(act) != null) "Chưa tải được. Bấm Làm mới" else "Đang tải…"
            v<TextView>(R.id.tvWHiLo).text = ""
            v<ImageView>(R.id.ivWNow).visibility = android.view.View.INVISIBLE
            trendCard.visibility = android.view.View.GONE
            return
        }
        val (txt, icon) = WeatherRepo.desc(w.code, w.isDay, w.wind)
        v<ImageView>(R.id.ivWNow).apply { setImageResource(icon); visibility = android.view.View.VISIBLE }
        v<TextView>(R.id.tvWTemp).text = WeatherRepo.fmt(act, w.temp)
        v<TextView>(R.id.tvWNow).text = txt
        val feels = WeatherRepo.feels(act)
        v<TextView>(R.id.tvWHiLo).text = "Cao ${WeatherRepo.fmt(act, w.max)}  •  Thấp ${WeatherRepo.fmt(act, w.min)}" +
            (if (feels != null) "  •  Cảm giác ${WeatherRepo.fmt(act, feels)}" else "")
        v<TextView>(R.id.tvPinCity).text = WeatherRepo.cityName(act)
        v<TextView>(R.id.tvPinTemp).text = WeatherRepo.fmt(act, w.temp)
        v<TextView>(R.id.tvPinNow).text = txt
        v<ImageView>(R.id.ivPinNow).setImageResource(icon)
        v<TextView>(R.id.tvPinHiLo).text = "Cao ${WeatherRepo.fmt(act, w.max)}  •  Thấp ${WeatherRepo.fmt(act, w.min)}" +
            (if (feels != null) "  •  Cảm giác ${WeatherRepo.fmt(act, feels)}" else "")
        val pop0 = WeatherRepo.forecast(act).firstOrNull()?.pop ?: -1
        v<TextView>(R.id.tvPinRain).text = if (pop0 >= 0) "Mưa $pop0%" else ""

        // ----- dải theo giờ -----
        val hs = WeatherRepo.hourly(act)
        for ((i, h) in hs.withIndex()) {
            val (_, ic) = WeatherRepo.desc(h.code, h.isDay)
            val card = LinearLayout(act).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                also { Themes.applyGlass(it, true) }
                setPadding(dp(2), dp(10), dp(2), dp(10))
                layoutParams = LinearLayout.LayoutParams(dp(60), -2).apply { marginEnd = dp(8) }
            }
            card.addView(TextView(act).apply {
                text = if (i == 0) "Bây giờ" else h.time; textSize = 12f; gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(-1, -2)
                setTextColor(if (i == 0) Color.WHITE else 0xCCFFFFFF.toInt()); if (i == 0) setTypeface(typeface, Typeface.BOLD)
            })
            card.addView(ImageView(act).apply { setImageResource(ic); layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { topMargin = dp(6); bottomMargin = dp(4) } })
            card.addView(TextView(act).apply { text = WeatherRepo.fmt(act, h.temp); textSize = 16f; gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(-1, -2); setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD) })
            card.addView(TextView(act).apply {
                text = if (h.pop > 0) "${h.pop}%" else " "; textSize = 11f; gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(-1, -2); setTextColor(0xFF81D4FA.toInt()); setPadding(0, dp(2), 0, 0)
            })
            hourly.addView(card)
        }
        // ----- biểu đồ 24 giờ -----
        if (hs.size >= 2) {
            trendCard.visibility = android.view.View.VISIBLE
            v<TrendView>(R.id.trendView).setData(hs.map { it.temp.toFloat() }, hs.map { it.pop }, hs.map { it.time })
            val lo = hs.minOf { it.temp }; val hi = hs.maxOf { it.temp }
            v<TextView>(R.id.tvTrendRange).text = "${WeatherRepo.fmt(act, lo)} – ${WeatherRepo.fmt(act, hi)}"
        } else trendCard.visibility = android.view.View.GONE
        v<android.view.View>(R.id.hsHourly).visibility = if (hs.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE

        // ----- thông tin hôm nay -----
        try { buildInfo(info, w) } catch (e: Throwable) { }

        // ----- dự báo 7 ngày -----
        val days = WeatherRepo.forecast(act)
        if (days.isEmpty()) {
            val err = WeatherRepo.lastError(act)
            ll.addView(TextView(act).apply { text = if (err != null) "Chưa tải được dự báo. Bấm Làm mới.\n$err" else "Đang tải dự báo…" })
            return
        }
        val gMin = days.minOf { it.min }; val gMax = days.maxOf { it.max }
        val span = (gMax - gMin).let { if (it < 1.0) 1.0 else it }
        val t = Calendar.getInstance()
        val todayStr = String.format("%04d-%02d-%02d", t.get(Calendar.YEAR), t.get(Calendar.MONTH) + 1, t.get(Calendar.DAY_OF_MONTH))
        for (day in days) {
            val p = day.date.split("-").map { it.toInt() }
            val cal = Calendar.getInstance().apply { clear(); set(p[0], p[1] - 1, p[2], 12, 0) }
            val isToday = day.date == todayStr
            val name = if (isToday) "Hôm nay" else Vn.days[cal.get(Calendar.DAY_OF_WEEK) - 1]
            val (_, ic) = WeatherRepo.desc(day.code, true)
            val row = LinearLayout(act).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                also { Themes.applyGlass(it) }; setPadding(dp(14), dp(8), dp(14), dp(8))
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, 0, 0, dp(8)) }
            }
            val nameBox = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(dp(78), -2) }
            nameBox.addView(TextView(act).apply { text = name; textSize = 15f; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD) })
            nameBox.addView(TextView(act).apply { text = "${p[2]}/${p[1]}"; textSize = 11.5f; setTextColor(0xFFB2EBF2.toInt()) })
            row.addView(nameBox)
            val iconBox = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; layoutParams = LinearLayout.LayoutParams(dp(44), -2) }
            iconBox.addView(ImageView(act).apply { setImageResource(ic); layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)) })
            iconBox.addView(TextView(act).apply { text = if (day.pop > 0) "${day.pop}%" else " "; textSize = 10.5f; gravity = Gravity.CENTER; setTextColor(0xFF81D4FA.toInt()); layoutParams = LinearLayout.LayoutParams(-1, -2) })
            row.addView(iconBox)
            row.addView(TextView(act).apply { text = WeatherRepo.fmt(act, day.min); textSize = 14f; gravity = Gravity.END; setTextColor(0xCCFFFFFF.toInt()); layoutParams = LinearLayout.LayoutParams(dp(40), -2) })
            val a = ((day.min - gMin) / span).toFloat(); val b = ((day.max - gMin) / span).toFloat()
            val now = if (isToday) ((w.temp - gMin) / span).toFloat() else null
            row.addView(RangeBarView(act, a, b, now).apply { layoutParams = LinearLayout.LayoutParams(0, dp(24), 1f).apply { marginStart = dp(8); marginEnd = dp(8) } })
            row.addView(TextView(act).apply { text = WeatherRepo.fmt(act, day.max); textSize = 14f; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD); layoutParams = LinearLayout.LayoutParams(dp(40), -2) })
            ll.addView(row)
        }
    }

    private fun dirName(deg: Int): String {
        val n = arrayOf("Bắc", "Đông Bắc", "Đông", "Đông Nam", "Nam", "Tây Nam", "Tây", "Tây Bắc")
        return n[(((deg % 360) + 360) % 360 / 45.0 + 0.5).toInt() % 8]
    }

    private fun cell(icon: Int, label: String, value: CharSequence, sub: String, tint: Int): LinearLayout {
        val c = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        val head = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(ImageView(act).apply { setImageResource(icon); setColorFilter(tint); layoutParams = LinearLayout.LayoutParams(dp(17), dp(17)).apply { marginEnd = dp(6) } })
        head.addView(TextView(act).apply { text = label; textSize = 12.5f; setTextColor(0xFFD7EBFA.toInt()) })
        c.addView(head)
        c.addView(TextView(act).apply { text = value; textSize = 29f; setTextColor(Color.WHITE); typeface = Typeface.create("sans-serif-light", Typeface.NORMAL); setPadding(0, dp(4), 0, 0); includeFontPadding = false })
        c.addView(TextView(act).apply { text = sub; textSize = 11.5f; setTextColor(0xFFCDDEF0.toInt()); setPadding(0, dp(2), 0, 0) })
        return c
    }

    private fun sunCell(icon: Int, time: String, label: String): LinearLayout {
        val c = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        c.addView(ImageView(act).apply { setImageResource(icon); setColorFilter(0xFFFFD68C.toInt()); layoutParams = LinearLayout.LayoutParams(dp(23), dp(23)) })
        c.addView(TextView(act).apply { text = time; textSize = 26f; setTextColor(Color.WHITE); typeface = Typeface.create("sans-serif-light", Typeface.NORMAL); gravity = Gravity.CENTER; includeFontPadding = false; setPadding(0, dp(3), 0, 0) })
        c.addView(TextView(act).apply { text = label; textSize = 12f; setTextColor(0xFFD7E6F5.toInt()); gravity = Gravity.CENTER; setPadding(0, dp(1), 0, 0) })
        return c
    }

    private fun buildInfo(box: LinearLayout, w: Weather) {
        val tint = 0xFF96D7FF.toInt()
        val card = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            also { Themes.applyGlass(it) }
            setPadding(dp(16), dp(13), dp(16), dp(12))
            layoutParams = LinearLayout.LayoutParams(-1, -2)
        }
        card.addView(TextView(act).apply { text = "THÔNG TIN HÔM NAY"; textSize = 14.5f; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD); letterSpacing = 0.03f })
        val feels = WeatherRepo.feels(act)
        val hum = WeatherRepo.humidity(act)
        val dir = WeatherRepo.windDir(act)
        val pop = WeatherRepo.forecast(act).firstOrNull()?.pop ?: -1
        val windTxt = SpannableString(String.format(java.util.Locale.US, "%.1f", w.wind).replace('.', ',') + " km/h").apply {
            val k = length - 5; setSpan(RelativeSizeSpan(0.42f), k, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        fun row(a: LinearLayout, b: LinearLayout) = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
            addView(a); addView(b)
        }
        card.addView(row(
            cell(R.drawable.ic_i_therm, "Cảm nhận", if (feels != null) WeatherRepo.fmt(act, feels) else "--", "Nhiệt độ cảm nhận", tint),
            cell(R.drawable.ic_i_drop, "Độ ẩm", if (hum != null) "$hum%" else "--", "Độ ẩm tương đối", tint)))
        card.addView(row(
            cell(R.drawable.ic_i_wind, "Gió", windTxt, if (dir != null) "Hướng ${dirName(dir)}" else "Tốc độ gió", tint),
            cell(R.drawable.ic_i_rain, "Khả năng mưa", if (pop >= 0) "$pop%" else "--", "Cao nhất hôm nay", tint)))
        card.addView(android.view.View(act).apply { setBackgroundColor(0x33FFFFFF); layoutParams = LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(11) } })
        card.addView(LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL; layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) }
            addView(sunCell(R.drawable.ic_i_sunrise, WeatherRepo.sunrise(act) ?: "--:--", "Bình minh"))
            addView(sunCell(R.drawable.ic_i_sunset, WeatherRepo.sunset(act) ?: "--:--", "Hoàng hôn"))
        })
        box.addView(card)
        box.addView(TextView(act).apply {
            val t = SpannableString("Dữ liệu: Open-Meteo")
            t.setSpan(android.text.style.ForegroundColorSpan(0xFF96D7FF.toInt()), 8, t.length, 0)
            t.setSpan(android.text.style.UnderlineSpan(), 8, t.length, 0)
            text = t; textSize = 13f; setTextColor(0xFFCDDEF0.toInt()); gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(6)); layoutParams = LinearLayout.LayoutParams(-1, -2)
            setOnClickListener { try { act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://open-meteo.com/"))) } catch (e: Exception) { } }
        })
    }
}
