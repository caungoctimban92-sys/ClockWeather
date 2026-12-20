package com.example.clockweather

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File

/** Khung "Mã QR nhận tiền" ở tab Đồng hồ: thêm ảnh QR, tự nhận diện ngân hàng / số tài khoản, chạm để phóng to. */
class ClockTools(private val act: MainActivity) {
    private val d = act.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()
    private var cacheKey = ""
    private var cacheBmp: Bitmap? = null

    fun pause() {}
    fun resume() { render() }

    // ---------------- dữ liệu ----------------
    private fun sp() = Prefs.sp(act)
    private fun imgFile() = File(act.filesDir, "qr_img.png")
    private fun qrText() = Prefs.s(act, "qr_text", "")
    private fun hasQr() = qrText().isNotEmpty() || imgFile().exists()
    private fun bankShort() = Prefs.s(act, "qr_bank", "")
    private fun bankFull() = Prefs.s(act, "qr_bankfull", "")
    private fun holder() = Prefs.s(act, "qr_name", "")
    private fun account() = Prefs.s(act, "qr_acc", "")

    private data class Bk(val s: String, val f: String, val code: String, val col: Int)
    private val banks: Map<String, Bk> = mapOf(
        "970436" to Bk("Vietcombank", "NGOẠI THƯƠNG VIỆT NAM", "VCB", 0xFF2E8B57.toInt()),
        "970415" to Bk("VietinBank", "CÔNG THƯƠNG VIỆT NAM", "CTG", 0xFF1F5FA8.toInt()),
        "970418" to Bk("BIDV", "ĐẦU TƯ VÀ PHÁT TRIỂN VIỆT NAM", "BIDV", 0xFF1B7F8C.toInt()),
        "970405" to Bk("Agribank", "NÔNG NGHIỆP VÀ PHÁT TRIỂN NÔNG THÔN VIỆT NAM", "AGR", 0xFFB5373F.toInt()),
        "970407" to Bk("Techcombank", "KỸ THƯƠNG VIỆT NAM", "TCB", 0xFFD0272F.toInt()),
        "970422" to Bk("MB Bank", "QUÂN ĐỘI", "MB", 0xFF3250B5.toInt()),
        "970416" to Bk("ACB", "Á CHÂU", "ACB", 0xFF2A63B8.toInt()),
        "970432" to Bk("VPBank", "VIỆT NAM THỊNH VƯỢNG", "VPB", 0xFF2D9A4A.toInt()),
        "970423" to Bk("TPBank", "TIÊN PHONG", "TPB", 0xFF6A3FB5.toInt()),
        "970403" to Bk("Sacombank", "SÀI GÒN THƯƠNG TÍN", "STB", 0xFF1E6FB8.toInt()),
        "970437" to Bk("HDBank", "PHÁT TRIỂN TP. HỒ CHÍ MINH", "HDB", 0xFFD2402A.toInt()),
        "970441" to Bk("VIB", "QUỐC TẾ VIỆT NAM", "VIB", 0xFF2B7BBF.toInt()),
        "970443" to Bk("SHB", "SÀI GÒN – HÀ NỘI", "SHB", 0xFFE0782B.toInt()),
        "970448" to Bk("OCB", "PHƯƠNG ĐÔNG", "OCB", 0xFF2C9A56.toInt()),
        "970426" to Bk("MSB", "HÀNG HẢI VIỆT NAM", "MSB", 0xFFD2402A.toInt()),
        "970431" to Bk("Eximbank", "XUẤT NHẬP KHẨU VIỆT NAM", "EIB", 0xFF2A6CB8.toInt()),
        "970429" to Bk("SCB", "SÀI GÒN", "SCB", 0xFF2A5FB0.toInt()),
        "970440" to Bk("SeABank", "ĐÔNG NAM Á", "SEA", 0xFFD0472F.toInt()),
        "970454" to Bk("BVBank", "BẢN VIỆT", "BVB", 0xFF2D7E6B.toInt()),
        "970452" to Bk("KienlongBank", "KIÊN LONG", "KLB", 0xFF2A6FB5.toInt()),
        "970449" to Bk("LPBank", "LỘC PHÁT VIỆT NAM", "LPB", 0xFF2F8F54.toInt()),
        "970425" to Bk("ABBank", "AN BÌNH", "ABB", 0xFF2E8B57.toInt()),
        "970428" to Bk("Nam A Bank", "NAM Á", "NAB", 0xFF2C9A56.toInt()),
        "970438" to Bk("BaoViet Bank", "BẢO VIỆT", "BVB", 0xFF2A63B8.toInt()),
        "970419" to Bk("NCB", "QUỐC DÂN", "NCB", 0xFFE0A02B.toInt()),
        "970427" to Bk("VietABank", "VIỆT Á", "VAB", 0xFF2A63B8.toInt()),
        "970430" to Bk("PVcomBank", "ĐẠI CHÚNG VIỆT NAM", "PVC", 0xFF2A63B8.toInt()),
        "970433" to Bk("VietBank", "VIỆT NAM THƯƠNG TÍN", "VBB", 0xFF2D9A4A.toInt())
    )
    private fun bankInfo(): Bk? {
        val n = bankShort().lowercase()
        if (n.isEmpty()) return null
        return banks.values.firstOrNull { it.s.lowercase() == n }
    }

    /** Huy hiệu tròn (chữ viết tắt + màu của ngân hàng) đặt trên tên ngân hàng. */
    private val logoRes = mapOf(
        "vietcombank" to "vietcombank", "vietinbank" to "vietinbank", "bidv" to "bidv", "agribank" to "agribank",
        "techcombank" to "techcombank", "mb bank" to "mb_bank", "acb" to "acb", "vpbank" to "vpbank", "tpbank" to "tpbank",
        "sacombank" to "sacombank", "hdbank" to "hdbank", "vib" to "vib", "shb" to "shb", "ocb" to "ocb", "msb" to "msb",
        "eximbank" to "eximbank", "seabank" to "seabank", "bvbank" to "viet_capital_bank", "kienlongbank" to "kienlongbank",
        "nam a bank" to "nam_a_bank", "baoviet bank" to "baoviet_bank", "ncb" to "ncb", "vietabank" to "vietabank",
        "pvcombank" to "pvcombank", "vietbank" to "vietbank"
    )

    private fun hasLogo(): Boolean = try {
        val nm = logoRes[bankShort().lowercase()]
        nm != null && act.resources.getIdentifier("bank_$nm", "drawable", act.packageName) != 0
    } catch (e: Throwable) { false }

    /** Logo thật của ngân hàng (nền trắng bo tròn cho rõ trên kính); không có logo thì dùng huy hiệu chữ. */
    private fun badge(sizeDp: Int): View {
        val bk = bankInfo()
        val resId = try {
            val nm = logoRes[bankShort().lowercase()]
            if (nm != null) act.resources.getIdentifier("bank_$nm", "drawable", act.packageName) else 0
        } catch (e: Throwable) { 0 }
        if (resId != 0) {
            val h = sizeDp
            return FrameLayout(act).apply {
                setPadding(dp(16), dp(8), dp(16), dp(8))
                background = GradientDrawable().apply { setColor(0xF5FFFFFF.toInt()); cornerRadius = dp(16).toFloat(); setStroke(dp(1), 0x99FFFFFF.toInt()) }
                elevation = dp(4).toFloat()
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(12) }
                addView(ImageView(act).apply {
                    setImageResource(resId); scaleType = ImageView.ScaleType.FIT_CENTER; adjustViewBounds = true
                    maxWidth = dp(h * 3); maxHeight = dp(h - 8)
                    layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                })
            }
        }
        val tx = bk?.code ?: "🏦"
        val col = bk?.col ?: 0xFF4A6FA5.toInt()
        return TextView(act).apply {
            text = tx; gravity = Gravity.CENTER; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD)
            textSize = if (tx.length > 3) sizeDp * 0.24f else if (tx.length == 1 || tx == "🏦") sizeDp * 0.46f else sizeDp * 0.30f
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)).apply { gravity = Gravity.CENTER_HORIZONTAL }
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(lighten(col), col)).apply { shape = GradientDrawable.OVAL; setStroke(dp(2), 0xAAFFFFFF.toInt()) }
            elevation = dp(4).toFloat()
        }
    }
    private fun lighten(c: Int): Int {
        fun m(v: Int) = (v + (255 - v) * 0.35f).toInt()
        return Color.rgb(m(Color.red(c)), m(Color.green(c)), m(Color.blue(c)))
    }

    // ---------------- QR: đọc & vẽ ----------------
    private fun tlv(s: String): Map<String, String> {
        val m = LinkedHashMap<String, String>(); var i = 0
        while (i + 4 <= s.length) {
            val t = s.substring(i, i + 2); val l = s.substring(i + 2, i + 4).toIntOrNull() ?: break
            if (i + 4 + l > s.length) break
            m[t] = s.substring(i + 4, i + 4 + l); i += 4 + l
        }
        return m
    }

    private fun tryDecode(b: Bitmap): String? {
        val w = b.width; val h = b.height
        val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
        val src = RGBLuminanceSource(w, h, px)
        val hints = mapOf<DecodeHintType, Any>(DecodeHintType.TRY_HARDER to true, DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.ALSO_INVERTED to true)
        try { return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(src)), hints).text } catch (e: Exception) { }
        try { return QRCodeReader().decode(BinaryBitmap(GlobalHistogramBinarizer(src)), hints).text } catch (e: Exception) { }
        return null
    }

    private fun decodeQr(bm: Bitmap): String? {
        tryDecode(bm)?.let { return it }
        for (s in floatArrayOf(0.6f, 0.4f, 0.75f, 0.25f)) {
            val nw = (bm.width * s).toInt(); val nh = (bm.height * s).toInt()
            if (nw < 80 || nh < 80) continue
            tryDecode(Bitmap.createScaledBitmap(bm, nw, nh, true))?.let { return it }
        }
        return null
    }

    private fun renderQr(text: String): Bitmap? = try {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0,
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 4, EncodeHintType.CHARACTER_SET to "UTF-8"))
        val scale = maxOf(1, 900 / m.width)
        val w = m.width * scale; val h = m.height * scale
        val px = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) px[y * w + x] = if (m.get(x / scale, y / scale)) 0xFF0B0B12.toInt() else Color.WHITE
        Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    } catch (e: Exception) { null }


    /** Kiểm tra mã vẽ lại: (1) nếu là mã EMV/VietQR thì CRC phải khớp, (2) quét thử chính ảnh vừa vẽ phải ra đúng nội dung cũ. */
    private fun crcOk(t: String): Boolean {
        if (!t.startsWith("000201") || t.length < 8 || t[t.length - 8] != '6' || t.substring(t.length - 8, t.length - 4) != "6304") return true
        var crc = 0xFFFF
        for (ch in t.substring(0, t.length - 4)) {
            crc = crc xor (ch.code shl 8)
            repeat(8) { crc = if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1; crc = crc and 0xFFFF }
        }
        return String.format("%04X", crc) == t.substring(t.length - 4).uppercase()
    }
    private fun redrawOk(t: String): Boolean {
        if (!crcOk(t)) return false
        val b = renderQr(t) ?: return false
        return tryDecode(b) == t
    }

    private fun currentBitmap(): Bitmap? {
        val t = qrText()
        val key = if (t.isNotEmpty()) "t:$t" else "f:" + imgFile().lastModified()
        if (key == cacheKey && cacheBmp != null) return cacheBmp
        val b = if (t.isNotEmpty()) renderQr(t) else try { BitmapFactory.decodeFile(imgFile().path) } catch (e: Exception) { null }
        cacheKey = key; cacheBmp = b
        return b
    }

    private fun loadPicked(uri: Uri): Bitmap? = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        act.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        var ss = 1
        while (o.outWidth / ss > 2200 || o.outHeight / ss > 2200) ss *= 2
        act.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = ss }) }
    } catch (e: Exception) { null }

    /** Gọi khi người dùng chọn xong ảnh. */
    fun onPicked(uri: Uri) {
        toast("Đang đọc mã QR…")
        Thread {
            val bm = loadPicked(uri)
            val text = bm?.let { decodeQr(it) }
            act.runOnUiThread {
                if (bm == null) { toast("Không mở được ảnh này"); return@runOnUiThread }
                val e = sp().edit()
                if (text != null && redrawOk(text)) {
                    e.putString("qr_text", text)
                    var bs = ""; var bf = ""; var acc = ""; var nm = ""
                    try {
                        val top = tlv(text)
                        nm = top["59"] ?: ""
                        val v = top["38"]?.let { tlv(it) }?.get("01")?.let { tlv(it) }
                        val bin = v?.get("00"); acc = v?.get("01") ?: ""
                        bin?.let { banks[it] }?.let { bs = it.s; bf = it.f }
                    } catch (ex: Exception) { }
                    e.putString("qr_bank", bs).putString("qr_bankfull", bf).putString("qr_acc", acc).putString("qr_name", nm.uppercase())
                    imgFile().delete()
                    e.apply()
                    toast(if (bs.isNotEmpty()) "Đã nhận diện: $bs" + if (acc.isNotEmpty()) " • $acc" else "" else "Đã đọc mã QR. Hãy nhập tên ngân hàng và chủ tài khoản.")
                } else {
                    try {
                        val k = maxOf(bm.width, bm.height); val sc = if (k > 1400) 1400f / k else 1f
                        val out = if (sc < 1f) Bitmap.createScaledBitmap(bm, (bm.width * sc).toInt(), (bm.height * sc).toInt(), true) else bm
                        imgFile().outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    } catch (ex: Exception) { }
                    e.remove("qr_text").putString("qr_bank", "").putString("qr_bankfull", "").putString("qr_acc", "").putString("qr_name", "").apply()
                    toast(if (text != null) "Mã đọc ra chưa khớp kiểm tra nên app giữ nguyên ảnh gốc của bạn. Hãy nhập thông tin bên dưới." else "Không đọc được mã nên đã lưu ảnh gốc. Hãy nhập thông tin bên dưới.")
                }
                cacheKey = ""; render()
            }
        }.start()
    }

    // ---------------- giao diện ----------------
    private fun tv(t: String, size: Float, color: Int = Color.WHITE, bold: Boolean = false) = TextView(act).apply {
        text = t; textSize = size; setTextColor(color); if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun pill(t: String, color: Int = Color.WHITE, wDp: Int = 0, hDp: Int = 46, size: Float = 14f, click: () -> Unit) = TextView(act).apply {
        text = t; textSize = size; setTextColor(color); gravity = Gravity.CENTER; setTypeface(typeface, Typeface.BOLD)
        layoutParams = (if (wDp > 0) LinearLayout.LayoutParams(dp(wDp), dp(hDp)) else LinearLayout.LayoutParams(0, dp(hDp), 1f)).apply { setMargins(dp(5), dp(4), dp(5), dp(4)) }
        Themes.applyGlass(this, true)
        setOnClickListener { click() }
    }

    fun render() {
        act.findViewById<View>(R.id.llToolsSeg).visibility = View.GONE
        val body = act.findViewById<LinearLayout>(R.id.llToolsBody)
        body.removeAllViews()
        body.addView(tv("Mã QR nhận tiền", 16f, Color.WHITE, true).apply {
            setPadding(dp(4), dp(0), 0, dp(0))
            // giao diện Tết: tiêu đề to, ở giữa (theo ảnh mẫu)
            if (Tet.on) { textSize = 24f; setTextColor(Tet.BROWN); gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(6)); layoutParams = LinearLayout.LayoutParams(-1, -2) }
        })
        if (!hasQr()) empty(body) else filled(body)
    }

    private fun empty(body: LinearLayout) {
        body.addView(tv("Thêm ảnh mã QR ngân hàng để quét nhanh ngay trên màn hình đồng hồ", 12.5f, 0xFFCFE9EE.toInt()).apply { setPadding(dp(4), 0, dp(4), dp(12)) })
        body.addView(LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(210), dp(170)).apply { gravity = Gravity.CENTER_HORIZONTAL }
            background = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(if (Tet.on) 0x22E8C9A0 else 0x14FFFFFF); setStroke(dp(2), if (Tet.on) 0xAAC8955A.toInt() else 0x88FFFFFF.toInt(), dp(8).toFloat(), dp(6).toFloat()) }
            addView(tv("▦", 46f, 0xCCFFFFFF.toInt()).apply { gravity = Gravity.CENTER })
            addView(tv("Chưa có ảnh QR", 13f, 0xCCFFFFFF.toInt()).apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, 0) })
        })
        body.addView(pill("＋ Thêm ảnh mã QR", Color.WHITE, 220, 48, 15f) { act.pickQr.launch("image/*") }.apply {
            (layoutParams as LinearLayout.LayoutParams).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(16) }
        })
        body.addView(tv("Chọn ảnh QR có sẵn trong thư viện ảnh của máy", 12f, 0xFFCFE9EE.toInt()).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(6)) })
    }

    private fun infoRows(box: LinearLayout, big: Boolean) {
        fun row(label: String, value: String, key: String, hint: String, numeric: Boolean) {
            val r = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(6), dp(if (big) 8 else 3), dp(6), dp(if (big) 8 else 3)) }
            r.addView(tv(label, if (big) 14f else 12.5f, 0xFFB2EBF2.toInt(), true).apply { layoutParams = LinearLayout.LayoutParams(dp(if (big) 118 else 108), -2) })
            r.addView(tv(value.ifEmpty { "Chạm để nhập" }, if (big) 16f else 14f, if (value.isEmpty()) 0x88FFFFFF.toInt() else Color.WHITE, value.isNotEmpty()).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
            if (!big) r.setOnClickListener { editField(label.trimEnd(':'), key, value, hint, numeric) }
            box.addView(r)
        }
        val bank = bankFull().ifEmpty { bankShort() }
        row("Ngân hàng:", bank, "qr_bankfull", "Tên ngân hàng", false)
        row("Chủ tài khoản:", holder(), "qr_name", "Tên chủ tài khoản", false)
        row("Số tài khoản:", account(), "qr_acc", "Số tài khoản", true)
    }

    private fun filled(body: LinearLayout) {
        val bmp = currentBitmap()
        val short = bankShort().ifEmpty { bankFull() }
        if (short.isNotEmpty()) body.addView(badge(42).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(4) })
        if (short.isNotEmpty() && !hasLogo()) body.addView(tv(short.uppercase(), 22f, Color.WHITE, true).apply { gravity = Gravity.CENTER; letterSpacing = 0.06f; setPadding(0, dp(6), 0, dp(10)) })
        body.addView(qrBox(bmp, 184).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(8); setOnClickListener { showFull() } })
        body.addView(tv("Chạm vào mã để phóng to", 11f, 0xFFCFE9EE.toInt()).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, dp(2)) })
        infoRows(body, false)
        body.addView(LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(4), 0, 0)
            addView(pill("Đổi ảnh", Color.WHITE, 0, 38, 13f) { act.pickQr.launch("image/*") })
            addView(pill("Xóa", 0xFFFF8A80.toInt(), 0, 38, 13f) { confirmDelete() })
        })
    }

    private fun qrBox(bmp: Bitmap?, sizeDp: Int) = FrameLayout(act).apply {
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)).apply { gravity = Gravity.CENTER_HORIZONTAL }
        background = GradientDrawable().apply { cornerRadius = dp(24).toFloat(); setColor(Color.WHITE) }
        elevation = dp(6).toFloat()
        setPadding(dp(10), dp(10), dp(10), dp(10))
        addView(ImageView(act).apply {
            if (bmp != null) setImageBitmap(bmp)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, FrameLayout.LayoutParams(-1, -1))
    }

    private fun glass(dlg: android.app.Dialog) {
        dlg.window?.setBackgroundDrawable(GradientDrawable().apply { cornerRadius = dp(28).toFloat(); setColor(0xF2182540.toInt()); setStroke(dp(1), 0x55FFFFFF) })
    }

    private fun editField(title: String, key: String, cur: String, hint: String, numeric: Boolean) {
        val et = EditText(act).apply {
            setText(cur); this.hint = hint; setSingleLine(true)
            inputType = if (numeric) InputType.TYPE_CLASS_NUMBER else (InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS)
            setTextColor(Color.WHITE); setHintTextColor(0x80FFFFFF.toInt()); setSelection(text.length)
        }
        val dlg = AlertDialog.Builder(act).setTitle(title).setView(FrameLayout(act).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(et) })
            .setPositiveButton("Lưu") { _, _ ->
                var v = et.text.toString().trim()
                if (key != "qr_acc") v = v.uppercase()
                val e = sp().edit().putString(key, v)
                if (key == "qr_bankfull") e.putString("qr_bank", if (v.isEmpty()) "" else bankShort().ifEmpty { v })
                e.apply(); render()
            }
            .setNegativeButton("Hủy", null).create()
        glass(dlg); dlg.show()
    }

    private fun confirmDelete() {
        val dlg = AlertDialog.Builder(act).setTitle("Xóa mã QR?").setMessage("Ảnh và thông tin tài khoản sẽ bị xóa khỏi app.")
            .setPositiveButton("Xóa") { _, _ ->
                imgFile().delete()
                sp().edit().remove("qr_text").remove("qr_bank").remove("qr_bankfull").remove("qr_name").remove("qr_acc").apply()
                cacheKey = ""; render()
            }.setNegativeButton("Hủy", null).create()
        glass(dlg); dlg.show()
    }

    /** Phóng to: nền kính, đồng hồ lớn phía trên, mã QR lớn, tăng độ sáng màn hình. */
    private fun showFull() {
        val dlg = android.app.Dialog(act, android.R.style.Theme_Black_NoTitleBar)
        val root = FrameLayout(act)
        root.addView(ImageView(act).apply { setImageResource(R.drawable.bg_theme2); scaleType = ImageView.ScaleType.CENTER_CROP }, FrameLayout.LayoutParams(-1, -1))
        val col = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(20)) }
        val sv = android.widget.ScrollView(act).apply { overScrollMode = View.OVER_SCROLL_NEVER; addView(col) }
        root.addView(sv, FrameLayout.LayoutParams(-1, -1))
        col.addView(android.widget.TextClock(act).apply {
            format24Hour = "HH:mm"; format12Hour = "HH:mm"; textSize = 44f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        })
        col.addView(android.widget.TextClock(act).apply {
            format24Hour = "EEEE, d/M/yyyy"; format12Hour = "EEEE, d/M/yyyy"; textSize = 14f; setTextColor(0xFFCFE9EE.toInt()); gravity = Gravity.CENTER
        })
        val card = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(14), dp(18), dp(16))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) }
            Themes.applyGlass(this)
        }
        val short = bankShort().ifEmpty { bankFull() }
        if (short.isNotEmpty()) card.addView(badge(64))
        if (short.isNotEmpty() && !hasLogo()) card.addView(tv(short.uppercase(), 24f, Color.WHITE, true).apply { gravity = Gravity.CENTER; letterSpacing = 0.06f; setPadding(0, dp(4), 0, dp(12)) })
        val side = ((act.resources.displayMetrics.widthPixels / d) - 32 - 36 - 8).toInt().coerceAtMost(320)
        card.addView(qrBox(currentBitmap(), side))
        card.addView(View(act).apply { layoutParams = LinearLayout.LayoutParams(-1, dp(12)) })
        infoRows(card, true)
        col.addView(card)
        col.addView(tv("Chạm bất kỳ đâu để đóng", 12f, 0xFFCFE9EE.toInt()).apply { gravity = Gravity.CENTER; setPadding(0, dp(14), 0, 0) })
        root.setOnClickListener { dlg.dismiss() }
        card.setOnClickListener { dlg.dismiss() }
        dlg.setContentView(root)
        dlg.window?.setLayout(-1, -1)
        dlg.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = 1f } }
        dlg.window?.decorView?.viewTreeObserver?.addOnScrollChangedListener { GlassBackdrop.invalidateAll() }
        dlg.show()
    }

    private fun toast(s: String) = Toast.makeText(act, s, Toast.LENGTH_LONG).show()
}
