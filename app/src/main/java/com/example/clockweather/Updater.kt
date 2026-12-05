package com.example.clockweather

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Cập nhật app qua mục Releases trên GitHub: kiểm tra bản mới, tải APK, mở màn hình cài của Android. */
object Updater {
    private const val API = "https://api.github.com/repos/caungoctimban92-sys/ClockWeather/releases/latest"

    class Release(val version: String, val notes: String, val apkUrl: String, val size: Long)

    fun currentVersion(c: Context): String = try {
        c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "0"
    } catch (e: Throwable) { "0" }

    /** So sánh "1.63" với "1.64": âm nếu a cũ hơn b. */
    fun compare(a: String, b: String): Int {
        val x = a.trimStart('v', 'V').split('.', '-').map { it.toIntOrNull() ?: 0 }
        val y = b.trimStart('v', 'V').split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d
        }
        return 0
    }

    /** Gọi trên luồng phụ. Trả về bản mới nhất trên GitHub (có thể bằng bản đang dùng), hoặc ném lỗi nếu mất mạng. */
    fun fetchLatest(): Release {
        val con = (URL(API).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000; readTimeout = 15000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "ClockWeather-App")
        }
        try {
            if (con.responseCode != 200) throw RuntimeException("GitHub trả về mã ${con.responseCode}")
            val j = JSONObject(con.inputStream.bufferedReader().readText())
            val tag = j.optString("tag_name").trimStart('v', 'V')
            var url = ""; var size = 0L
            val assets = j.optJSONArray("assets")
            if (assets != null) for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk", true)) { url = a.optString("browser_download_url"); size = a.optLong("size"); break }
            }
            if (tag.isEmpty() || url.isEmpty()) throw RuntimeException("Bản phát hành chưa có file APK")
            return Release(tag, cleanNotes(j.optString("body")), url, size)
        } finally { con.disconnect() }
    }

    /** Ghi chú bản phát hành: bỏ dòng trống, dòng chỉ ghi số phiên bản, dòng kỹ thuật. */
    private fun cleanNotes(body: String): String = body.lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !Regex("^-?\\s*v?\\d+(\\.\\d+)+$").matches(it) && !it.startsWith("Co-Authored") && !it.startsWith("Claude-Session") && it != "Ban build tu dong" }
        .joinToString("\n") { if (it.startsWith("- ") || it.startsWith("• ")) "• " + it.substring(2) else "• $it" }

    fun onWifi(c: Context): Boolean {
        val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun apkFile(c: Context, version: String): File = File(File(c.cacheDir, "updates").apply { mkdirs() }, "DongHoThoiTiet-v$version.apk")

    /** Tải APK (luồng phụ). progress(0..100). Trả về file đã tải xong. */
    fun download(c: Context, r: Release, progress: (Int) -> Unit): File {
        val out = apkFile(c, r.version)
        if (out.exists() && r.size > 0 && out.length() == r.size) { progress(100); return out }
        File(c.cacheDir, "updates").listFiles()?.forEach { if (it != out) it.delete() }
        val tmp = File(out.path + ".part")
        val con = (URL(r.apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000; readTimeout = 30000; instanceFollowRedirects = true
            setRequestProperty("User-Agent", "ClockWeather-App")
        }
        try {
            if (con.responseCode !in 200..299) throw RuntimeException("Tải thất bại (mã ${con.responseCode})")
            val total = if (con.contentLengthLong > 0) con.contentLengthLong else r.size
            var done = 0L; var last = -1
            con.inputStream.use { inp ->
                tmp.outputStream().use { os ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = inp.read(buf); if (n < 0) break
                        os.write(buf, 0, n); done += n
                        if (total > 0) { val pct = (done * 100 / total).toInt().coerceIn(0, 100); if (pct != last) { last = pct; progress(pct) } }
                    }
                }
            }
            if (total > 0 && done != total) throw RuntimeException("Tải chưa đủ dữ liệu, thử lại nhé")
            if (out.exists()) out.delete()
            tmp.renameTo(out)
            progress(100)
            return out
        } finally { con.disconnect(); if (tmp.exists() && !out.exists()) tmp.delete() }
    }

    /** Android 8+: app cần được phép "cài ứng dụng không rõ nguồn". */
    fun canInstall(c: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || c.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(c: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            c.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Mở màn hình cài đặt APK của hệ thống (người dùng bấm "Cập nhật"). */
    fun install(c: Context, f: File) {
        val uri = FileProvider.getUriForFile(c, "${c.packageName}.files", f)
        c.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}
