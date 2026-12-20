package com.example.clockweather

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

data class City(val name: String, val lat: Double, val lon: Double)
data class Weather(val temp: Double, val max: Double, val min: Double, val code: Int, val isDay: Boolean, val wind: Double = 0.0)
data class Hour(val time: String, val temp: Double, val code: Int, val pop: Int, val isDay: Boolean)
data class Day(val date: String, val max: Double, val min: Double, val code: Int, val pop: Int)

/** Thời tiết: Open-Meteo (chính), MET Norway (dự phòng). Cả hai miễn phí, không cần API key. */
object WeatherRepo {
    /** 34 tỉnh, thành phố trực thuộc Trung ương (theo sắp xếp mới từ 01/07/2025). Tọa độ: trung tâm hành chính. */
    val cities = listOf(
        City("TP. Hồ Chí Minh", 10.78, 106.70), City("Hà Nội", 21.03, 105.85), City("Hải Phòng", 20.84, 106.69),
        City("Đà Nẵng", 16.05, 108.20), City("Cần Thơ", 10.03, 105.78), City("Huế", 16.46, 107.59),
        City("An Giang", 10.01, 105.08), City("Bắc Ninh", 21.19, 106.08), City("Cà Mau", 9.18, 105.15),
        City("Cao Bằng", 22.67, 106.26), City("Đắk Lắk", 12.67, 108.04), City("Điện Biên", 21.39, 103.02),
        City("Đồng Nai", 10.95, 106.82), City("Đồng Tháp", 10.46, 105.63), City("Gia Lai", 13.78, 109.22),
        City("Hà Tĩnh", 18.34, 105.91), City("Hưng Yên", 20.65, 106.05), City("Khánh Hòa", 12.24, 109.19),
        City("Lai Châu", 22.40, 103.46), City("Lâm Đồng", 11.94, 108.44), City("Lạng Sơn", 21.85, 106.76),
        City("Lào Cai", 22.48, 103.97), City("Nghệ An", 18.68, 105.68), City("Ninh Bình", 20.25, 105.97),
        City("Phú Thọ", 21.32, 105.40), City("Quảng Ngãi", 15.12, 108.80), City("Quảng Ninh", 20.95, 107.08),
        City("Quảng Trị", 17.47, 106.62), City("Sơn La", 21.33, 103.91), City("Tây Ninh", 11.31, 106.10),
        City("Thái Nguyên", 21.59, 105.84), City("Thanh Hóa", 19.81, 105.78), City("Tuyên Quang", 21.82, 105.21),
        City("Vĩnh Long", 10.25, 105.97)
    )

    /** Có tọa độ GPS chính xác thì dùng đúng tọa độ đó; không thì dùng tỉnh/thành đã chọn. */
    fun city(c: Context): City {
        if (Prefs.b(c, "gps_coords", false)) {
            val la = Prefs.s(c, "loc_lat", "").toDoubleOrNull(); val lo = Prefs.s(c, "loc_lon", "").toDoubleOrNull()
            if (la != null && lo != null) return City(Prefs.s(c, "loc_name", "Vị trí của tôi"), la, lo)
        }
        return cities[Prefs.i(c, "city", 0).coerceIn(cities.indices)]
    }
    /** Đang dùng GPS và vị trí ở ngoài Việt Nam (vd đi Nhật): không gán vào tỉnh gần nhất của VN. */
    fun abroad(c: Context): Boolean {
        if (!Prefs.b(c, "gps_coords", false)) return false
        if (Prefs.sp(c).contains("loc_abroad")) return Prefs.b(c, "loc_abroad", false)
        // vị trí lưu từ bản cũ (chưa có cờ): tự đoán theo toạ độ
        val la = Prefs.s(c, "loc_lat", "").toDoubleOrNull() ?: return false; val lo = Prefs.s(c, "loc_lon", "").toDoubleOrNull() ?: return false
        return !(la in 8.0..23.6 && lo in 102.0..117.5) || nearest(la, lo).second > 250_000f
    }

    /** Tên tỉnh/thành để hiện cạnh ảnh danh thắng; ở nước ngoài thì là tỉnh/thành phố nơi đó (vd "Tokyo"). */
    fun provinceName(c: Context): String =
        if (abroad(c)) Prefs.s(c, "loc_region", "").ifEmpty { Prefs.s(c, "loc_name", "") }
        else cities[Prefs.i(c, "city", 0).coerceIn(cities.indices)].name

    /** "Phường/Xã, Tỉnh" khi có vị trí GPS; ở nước ngoài là "Quận, Thành phố" của nơi đó; không thì chỉ tên tỉnh/thành. */
    fun cityName(c: Context): String {
        val n = city(c).name
        val prov = provinceName(c)
        return if (Prefs.b(c, "gps_coords", false) && prov.isNotEmpty() && n != prov) "$n, $prov" else n
    }

    /** Chỉ số tỉnh/thành gần nhất và khoảng cách (m) tới trung tâm của nó. */
    fun nearest(lat: Double, lon: Double): Pair<Int, Float> {
        var idx = 0; var bd = Float.MAX_VALUE
        cities.forEachIndexed { i, ct ->
            val r = FloatArray(1); android.location.Location.distanceBetween(lat, lon, ct.lat, ct.lon, r)
            if (r[0] < bd) { bd = r[0]; idx = i }
        }
        return Pair(idx, bd)
    }

    /** Lưu vị trí GPS mới: tỉnh gần nhất, và có phải nước ngoài không (tạm đoán theo khoảng cách, chờ dịch vụ địa chỉ xác nhận). */
    fun savePlace(c: Context, lat: Double, lon: Double) {
        val (idx, dist) = nearest(lat, lon)
        val inBox = lat in 8.0..23.6 && lon in 102.0..117.5
        Prefs.sp(c).edit().putInt("city", idx).putBoolean("gps_coords", true)
            .putString("loc_lat", String.format(Locale.US, "%.5f", lat))
            .putString("loc_lon", String.format(Locale.US, "%.5f", lon))
            .putBoolean("loc_abroad", !inBox || dist > 250_000f)
            .putString("loc_name", if (!inBox || dist > 250_000f) "Vị trí của tôi" else cities[idx].name)
            .putString("loc_region", "").apply()
    }

    /**
     * Gọi trong thread nền: hỏi dịch vụ địa chỉ của máy để có tên phường/quận, tỉnh/thành và nước.
     * Mã nước khác "VN" thì đánh dấu ở nước ngoài. Trả về true nếu có tên mới.
     */
    @Suppress("DEPRECATION")
    fun geocode(c: Context, lat: Double, lon: Double): Boolean {
        return try {
            if (!android.location.Geocoder.isPresent()) return false
            val a = android.location.Geocoder(c, Locale("vi", "VN")).getFromLocation(lat, lon, 1)?.firstOrNull() ?: return false
            val n = listOf(a.subLocality, a.locality, a.subAdminArea, a.adminArea).firstOrNull { !it.isNullOrBlank() } ?: return false
            val ed = Prefs.sp(c).edit().putString("loc_name", n)
            val cc = a.countryCode
            if (!cc.isNullOrBlank()) {
                val ab = !cc.equals("VN", true)
                ed.putBoolean("loc_abroad", ab)
                ed.putString("loc_region", if (ab) (listOf(a.adminArea, a.locality, a.countryName).firstOrNull { !it.isNullOrBlank() && it != n } ?: "") else "")
            }
            ed.apply(); true
        } catch (e: Exception) { false }
    }

    private fun key(c: Context): String { val ct = city(c); return String.format(Locale.US, "%.3f,%.3f", ct.lat, ct.lon) }
    private fun valid(c: Context) = Prefs.sp(c).contains("w_temp") && Prefs.s(c, "w_key", "") == key(c)

    fun cached(c: Context): Weather? {
        if (!valid(c)) return null
        val s = Prefs.sp(c)
        return Weather(s.getFloat("w_temp", 0f).toDouble(), s.getFloat("w_max", 0f).toDouble(),
            s.getFloat("w_min", 0f).toDouble(), s.getInt("w_code", 0), s.getBoolean("w_day", true),
            s.getFloat("w_wind", 0f).toDouble())
    }

    fun forecast(c: Context): List<Day> {
        if (!valid(c)) return emptyList()
        return try {
            val a = JSONArray(Prefs.s(c, "w_daily", "[]"))
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Day(o.getString("d"), o.getDouble("x"), o.getDouble("n"), o.getInt("c"), o.optInt("p", -1))
            }
        } catch (e: Exception) { emptyList() }
    }

    /** 24 giờ tới (từ giờ hiện tại). Rỗng nếu nguồn dự phòng không có dữ liệu theo giờ. */
    fun hourly(c: Context): List<Hour> {
        if (!valid(c)) return emptyList()
        return try {
            val a = JSONArray(Prefs.s(c, "w_hourly", "[]"))
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Hour(o.getString("t"), o.getDouble("T"), o.getInt("c"), o.optInt("p", -1), o.optInt("d", 1) == 1)
            }
        } catch (e: Exception) { emptyList() }
    }

    /** Nhiệt độ cảm giác (null nếu không có). */
    fun humidity(c: Context): Int? = if (valid(c) && Prefs.sp(c).contains("w_hum")) Prefs.sp(c).getInt("w_hum", 0) else null
    fun windDir(c: Context): Int? = if (valid(c) && Prefs.sp(c).contains("w_wdir")) Prefs.sp(c).getInt("w_wdir", 0) else null
    fun sunrise(c: Context): String? = if (valid(c)) Prefs.s(c, "w_sunrise", "").ifEmpty { null } else null
    fun sunset(c: Context): String? = if (valid(c)) Prefs.s(c, "w_sunset", "").ifEmpty { null } else null

    fun feels(c: Context): Double? = if (valid(c) && Prefs.sp(c).contains("w_feels")) Prefs.sp(c).getFloat("w_feels", 0f).toDouble() else null

    fun updatedAt(c: Context): String {
        val t = Prefs.sp(c).getLong("w_time", 0L)
        return if (t == 0L) "--:--" else SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(t))
    }

    /** Lý do lỗi của lần tải gần nhất (null nếu thành công). */
    fun lastError(c: Context): String? = Prefs.s(c, "w_err", "").ifEmpty { null }

    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10000; conn.readTimeout = 10000
            conn.setRequestProperty("User-Agent", "ClockWeatherApp/1.0 (Android)")
            conn.setRequestProperty("Accept", "application/json")
            val code = conn.responseCode
            if (code != 200) throw RuntimeException("HTTP $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally { conn.disconnect() }
    }

    private fun save(c: Context, w: Weather, daily: JSONArray) {
        Prefs.sp(c).edit().putFloat("w_temp", w.temp.toFloat()).putFloat("w_max", w.max.toFloat())
            .putFloat("w_min", w.min.toFloat()).putInt("w_code", w.code).putBoolean("w_day", w.isDay).putFloat("w_wind", w.wind.toFloat())
            .putString("w_key", key(c)).putString("w_daily", daily.toString())
            .putLong("w_time", System.currentTimeMillis()).remove("w_err").remove("w_hourly").remove("w_feels").remove("w_hum").remove("w_wdir").remove("w_sunrise").remove("w_sunset").apply()
    }

    private fun fetchOpenMeteo(c: Context, ct: City) {
        val j = JSONObject(get("https://api.open-meteo.com/v1/forecast?latitude=${ct.lat}&longitude=${ct.lon}" +
            "&current=temperature_2m,apparent_temperature,weather_code,is_day,wind_speed_10m,precipitation,cloud_cover,shortwave_radiation,relative_humidity_2m,wind_direction_10m" +
            "&hourly=temperature_2m,weather_code,precipitation_probability,precipitation,cloud_cover,is_day" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset" +
            "&timezone=auto&forecast_days=7"))
        val cur = j.getJSONObject("current"); val d = j.getJSONObject("daily")
        val times = d.getJSONArray("time"); val hi = d.getJSONArray("temperature_2m_max")
        val lo = d.getJSONArray("temperature_2m_min"); val cd = d.getJSONArray("weather_code")
        val pp = d.optJSONArray("precipitation_probability_max")
        val arr = JSONArray()
        for (i in 0 until times.length()) arr.put(JSONObject().put("d", times.getString(i))
            .put("x", hi.getDouble(i)).put("n", lo.getDouble(i)).put("c", cd.getInt(i)).put("p", pp?.optInt(i, -1) ?: -1))
        // Mô hình dự báo hay báo "mưa phùn" oan. Chỉ tin là có mưa khi có lượng mưa thật VÀ trời thật sự nhiều mây / không nắng.
        var code = cur.getInt("weather_code")
        val isDay = cur.optInt("is_day", 1) == 1
        val rainy = code in 51..67 || code in 80..82
        if (rainy) {
            val pr = cur.optDouble("precipitation", 0.0)
            val cc = cur.optDouble("cloud_cover", 100.0)
            val rad = cur.optDouble("shortwave_radiation", 0.0)
            val hum = cur.optDouble("relative_humidity_2m", 0.0)
            val sunny = isDay && (cc < 70 || rad > 250)          // đang có nắng / ít mây
            // trời u ám + ẩm (đêm hoặc mây dày): mưa nhỏ là thật, tin luôn dù lượng mưa rất ít
            val damp = !sunny && cc >= 85 && hum >= 88
            val tooLight = pr < (if (code in 51..57) 0.3 else 0.1) // lượng mưa quá nhỏ (mm/giờ)
            if (!damp && (tooLight || (sunny && pr < 1.5))) code = if (cc < 20) 0 else if (cc < 60) 2 else 3
        } else if (code in 1..3 || code == 45 || code == 48) {
            // mô hình báo "nhiều mây" nhưng đang có mưa thật (lượng mưa đo được, mây kín, độ ẩm cao) → mưa nhỏ
            val pr = cur.optDouble("precipitation", 0.0)
            val cc = cur.optDouble("cloud_cover", 0.0)
            val hum = cur.optDouble("relative_humidity_2m", 0.0)
            if (pr >= 0.1 && cc >= 80 && hum >= 85) code = if (pr >= 0.5) 61 else 53
        }
        save(c, Weather(cur.getDouble("temperature_2m"), hi.getDouble(0), lo.getDouble(0),
            code, cur.optInt("is_day", 1) == 1, cur.optDouble("wind_speed_10m", 0.0)), arr)

        // dự báo theo giờ: 24 giờ kể từ giờ hiện tại
        val ed = Prefs.sp(c).edit()
        if (cur.has("apparent_temperature")) ed.putFloat("w_feels", cur.getDouble("apparent_temperature").toFloat())
        if (cur.has("relative_humidity_2m")) ed.putInt("w_hum", cur.getInt("relative_humidity_2m"))
        if (cur.has("wind_direction_10m")) ed.putInt("w_wdir", cur.getInt("wind_direction_10m"))
        try {
            d.optJSONArray("sunrise")?.optString(0, "")?.takeIf { it.length >= 5 }?.let { ed.putString("w_sunrise", it.takeLast(5)) }
            d.optJSONArray("sunset")?.optString(0, "")?.takeIf { it.length >= 5 }?.let { ed.putString("w_sunset", it.takeLast(5)) }
        } catch (e: Exception) { }
        try {
            val h = j.getJSONObject("hourly")
            val ht = h.getJSONArray("time"); val hT = h.getJSONArray("temperature_2m"); val hc = h.getJSONArray("weather_code")
            val hp = h.optJSONArray("precipitation_probability"); val hr = h.optJSONArray("precipitation")
            val hcl = h.optJSONArray("cloud_cover"); val hd = h.optJSONArray("is_day")
            val nowHour = cur.optString("time", "").take(13) + ":00"
            var start = 0
            while (start < ht.length() && ht.getString(start) < nowHour) start++
            val ha = JSONArray()
            for (i in start until minOf(ht.length(), start + 24)) {
                var cd2 = hc.getInt(i)
                val day2 = (hd?.optInt(i, 1) ?: 1) == 1
                if ((cd2 in 51..67 || cd2 in 80..82) && (hr?.optDouble(i, 1.0) ?: 1.0) < 0.3) {
                    val cc = hcl?.optDouble(i, 100.0) ?: 100.0
                    cd2 = if (cc < 20) 0 else if (cc < 60) 2 else 3
                }
                ha.put(JSONObject().put("t", ht.getString(i).takeLast(5)).put("T", hT.getDouble(i)).put("c", cd2)
                    .put("p", hp?.optInt(i, -1) ?: -1).put("d", if (day2) 1 else 0))
            }
            ed.putString("w_hourly", ha.toString())
        } catch (e: Exception) { }
        ed.apply()
    }

    private fun metCode(sym: String): Int {
        val s = sym.substringBefore("_")
        return when {
            s.contains("thunder") -> 95
            s == "clearsky" -> 0
            s == "fair" -> 1
            s == "partlycloudy" -> 2
            s == "cloudy" -> 3
            s == "fog" -> 45
            s.contains("snow") -> 73
            s.contains("sleet") -> 67
            s.startsWith("heavyrain") -> 65
            s.startsWith("lightrain") -> 61
            s.contains("rain") -> 63
            else -> 3
        }
    }

    /** Dự phòng khi Open-Meteo không truy cập được. Giờ địa phương = UTC+7 (Việt Nam). */
    private fun fetchMet(c: Context, ct: City) {
        val j = JSONObject(get(String.format(Locale.US,
            "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=%.4f&lon=%.4f", ct.lat, ct.lon)))
        val ts = j.getJSONObject("properties").getJSONArray("timeseries")
        val inFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val outDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val outHour = SimpleDateFormat("HH", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

        class Acc(var max: Double, var min: Double, var code: Int, var bestGap: Int)
        val days = LinkedHashMap<String, Acc>()
        var curT = 0.0; var curCode = 0; var curDay = true; var curWind = 0.0
        for (i in 0 until ts.length()) {
            val e = ts.getJSONObject(i); val data = e.getJSONObject("data")
            val det = data.getJSONObject("instant").getJSONObject("details")
            val t = det.getDouble("air_temperature")
            val sym = data.optJSONObject("next_1_hours")?.optJSONObject("summary")?.optString("symbol_code", "")
                ?.ifEmpty { null }
                ?: data.optJSONObject("next_6_hours")?.optJSONObject("summary")?.optString("symbol_code", "")
                ?: ""
            if (i == 0) { curT = t; curCode = metCode(sym); curDay = !sym.endsWith("_night"); curWind = det.optDouble("wind_speed", 0.0) * 3.6 }
            val local = Date(inFmt.parse(e.getString("time"))!!.time + 7 * 3600_000L)
            val dk = outDate.format(local); val hr = outHour.format(local).toInt()
            val a = days.getOrPut(dk) { Acc(t, t, 3, 99) }
            if (t > a.max) a.max = t
            if (t < a.min) a.min = t
            val gap = Math.abs(hr - 12)
            if (sym.isNotEmpty() && gap < a.bestGap) { a.bestGap = gap; a.code = metCode(sym) }
        }
        val arr = JSONArray()
        var n = 0
        for ((d, a) in days) {
            if (n++ >= 7) break
            arr.put(JSONObject().put("d", d).put("x", a.max).put("n", a.min).put("c", a.code).put("p", -1))
        }
        val first = days.values.first()
        save(c, Weather(curT, first.max, first.min, curCode, curDay, curWind), arr)
    }

    /** Widget chạy nền: cập nhật vị trí từ vị trí gần nhất của máy (cần quyền vị trí chạy nền). */
    @android.annotation.SuppressLint("MissingPermission")
    fun refreshLocation(c: Context) {
        try {
            if (!Prefs.b(c, "gps_auto", true)) return
            fun ok(p: String) = androidx.core.content.ContextCompat.checkSelfPermission(c, p) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!ok(android.Manifest.permission.ACCESS_COARSE_LOCATION) && !ok(android.Manifest.permission.ACCESS_FINE_LOCATION)) return
            if (android.os.Build.VERSION.SDK_INT >= 29 && !ok(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION)) return
            val lm = c.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
            var best: android.location.Location? = null
            for (p in lm.getProviders(true)) {
                val l = try { lm.getLastKnownLocation(p) } catch (e: Exception) { null } ?: continue
                if (best == null || l.time > best!!.time) best = l
            }
            val b = best ?: return
            if (System.currentTimeMillis() - b.time > 6 * 3600_000L) return
            val ola = Prefs.s(c, "loc_lat", "").toDoubleOrNull(); val olo = Prefs.s(c, "loc_lon", "").toDoubleOrNull()
            if (ola != null && olo != null) {
                val r = FloatArray(1); android.location.Location.distanceBetween(ola, olo, b.latitude, b.longitude, r)
                if (r[0] < 300f) return
            }
            // đi xa (vd sang nước khác): cập nhật cả tỉnh gần nhất, nước ngoài hay không và tên nơi ở
            savePlace(c, b.latitude, b.longitude)
            geocode(c, b.latitude, b.longitude)
        } catch (e: Exception) { }
    }

    /** Chỉ số chất lượng không khí (US AQI) hiện tại từ Open-Meteo, cho widget Đồng Hồ Tết. Lỗi mạng thì giữ số cũ. */
    private fun fetchAqi(c: Context, ct: City) {
        try {
            val j = JSONObject(get("https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${ct.lat}&longitude=${ct.lon}&current=us_aqi&timezone=auto"))
            val v = j.getJSONObject("current").optDouble("us_aqi", Double.NaN)
            if (!v.isNaN()) Prefs.sp(c).edit().putInt("w_aqi", v.roundToInt()).putString("w_aqi_key", key(c)).apply()
        } catch (e: Exception) { }
    }

    /** AQI đã lưu cho đúng vị trí đang dùng; null nếu chưa có. */
    fun aqi(c: Context): Int? = if (Prefs.sp(c).contains("w_aqi") && Prefs.s(c, "w_aqi_key", "") == key(c)) Prefs.i(c, "w_aqi", 0) else null

    /** Gọi trong thread nền. Thử Open-Meteo 2 lần, rồi MET Norway. Lỗi -> trả về dữ liệu cache. */
    fun fetch(c: Context): Weather? {
        val ct = city(c)
        var err = ""
        for (attempt in 1..2) {
            try { fetchOpenMeteo(c, ct); fetchAqi(c, ct); return cached(c) }
            catch (e: Exception) { err = e.javaClass.simpleName + ": " + (e.message ?: "").take(60) }
        }
        try { fetchMet(c, ct); fetchAqi(c, ct); return cached(c) }
        catch (e: Exception) { err += " | " + e.javaClass.simpleName + ": " + (e.message ?: "").take(60) }
        Prefs.sp(c).edit().putString("w_err", err).apply()
        return cached(c)
    }

    private fun rainIcon(isDay: Boolean, heavy: Boolean) =
        if (!isDay) R.drawable.ic_w_night_rain else if (heavy) R.drawable.ic_w_rain_heavy else R.drawable.ic_w_rain

    private fun snowIcon(isDay: Boolean) = if (isDay) R.drawable.ic_w_snow else R.drawable.ic_w_night_snow

    /** Đêm gần rằm (âm lịch 12..18) thì dùng icon trăng tròn. */
    private fun moonFull(): Boolean {
        val c = Calendar.getInstance()
        val l = LunarCalendar.convert(c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR))
        return l.day in 12..18
    }

    /** (mô tả, icon 3D) theo mã thời tiết, ban ngày / ban đêm và tốc độ gió (km/h). */
    fun desc(code: Int, isDay: Boolean = true, wind: Double = 0.0): Pair<String, Int> {
        if (wind >= 35.0 && code in 0..3) return "Có gió" to R.drawable.ic_w_wind
        return when (code) {
            0 -> if (isDay) "Nắng" to R.drawable.ic_w_sun
                 else if (moonFull()) "Trăng sáng" to R.drawable.ic_w_night_full
                 else "Trời quang" to R.drawable.ic_w_night_clear
            1, 2 -> if (isDay) "Ít mây" to R.drawable.ic_w_partly else "Ít mây" to R.drawable.ic_w_night_partly
            3 -> "Nhiều mây" to R.drawable.ic_w_cloud
            45, 48 -> "Sương mù" to R.drawable.ic_w_fog
            in 51..57 -> "Mưa phùn" to rainIcon(isDay, false)
            61, 63 -> "Mưa" to rainIcon(isDay, false)
            65 -> "Mưa to" to rainIcon(isDay, true)
            66, 67 -> "Mưa tuyết" to R.drawable.ic_w_sleet
            in 71..77 -> "Tuyết" to snowIcon(isDay)
            80, 81 -> "Mưa rào" to rainIcon(isDay, false)
            82 -> "Mưa rào to" to rainIcon(isDay, true)
            85, 86 -> "Tuyết rơi" to snowIcon(isDay)
            95 -> "Sấm chớp" to R.drawable.ic_w_thunder
            96, 99 -> "Giông bão" to R.drawable.ic_w_severe
            else -> "Có mây" to R.drawable.ic_w_partly
        }
    }

    fun fmt(c: Context, t: Double): String =
        if (Prefs.b(c, "unitF", false)) "${(t * 9 / 5 + 32).roundToInt()}°" else "${t.roundToInt()}°"
}
