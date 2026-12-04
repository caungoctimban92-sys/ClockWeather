package com.example.clockweather

/** Thông tin ngày theo lịch âm: can chi, trực, sao hoàng đạo, việc nên làm / nên tránh (bản tham khảo, tính bằng công thức). */
object DayInfo {
    private val CAN = arrayOf("Giáp", "Ất", "Bính", "Đinh", "Mậu", "Kỷ", "Canh", "Tân", "Nhâm", "Quý")
    private val CHI = arrayOf("Tý", "Sửu", "Dần", "Mão", "Thìn", "Tỵ", "Ngọ", "Mùi", "Thân", "Dậu", "Tuất", "Hợi")
    private val TRUC = arrayOf("Kiến", "Trừ", "Mãn", "Bình", "Định", "Chấp", "Phá", "Nguy", "Thành", "Thu", "Khai", "Bế")
    private val STAR = arrayOf("Thanh Long", "Minh Đường", "Thiên Hình", "Chu Tước", "Kim Quỹ", "Kim Đường",
        "Bạch Hổ", "Ngọc Đường", "Thiên Lao", "Huyền Vũ", "Tư Mệnh", "Câu Trận")
    private val GOOD_STAR = setOf(0, 1, 4, 5, 7, 10)

    private val GOOD = arrayOf(
        "Xuất hành, Giá thú, Nhậm chức",          // Kiến
        "Cúng tế, Dọn dẹp, Chữa bệnh",            // Trừ
        "Cầu tài, Xuất hành, Giao dịch",          // Mãn
        "Sửa chữa nhỏ, Việc thường ngày",         // Bình
        "Cưới hỏi, Ký kết, Nhập học, Mua bán",    // Định
        "Xây cất nhỏ, Tu sửa, Cúng lễ",           // Chấp
        "Phá dỡ, Chữa bệnh",                      // Phá
        "Cúng lễ, Cầu an",                        // Nguy
        "Khai trương, Cưới hỏi, Xuất hành, Nhập học, Ký kết", // Thành
        "Thu hoạch, Cầu tài, Thu nợ",             // Thu
        "Khai trương, Xuất hành, Cưới hỏi, Động thổ, Nhập học", // Khai
        ""                                        // Bế
    )
    private val BAD = arrayOf(
        "Động thổ, Đào giếng, An táng",
        "Cưới hỏi, Xuất hành",
        "An táng, Động thổ",
        "Khai trương, Xuất hành xa",
        "Kiện tụng, Xuất hành xa",
        "Xuất hành, Chuyển nhà, Khai trương",
        "Khai trương, Cưới hỏi, Xuất hành, Động thổ",
        "Leo núi, Đi thuyền, Xuất hành, Khai trương",
        "Kiện tụng, Tranh chấp",
        "An táng, Xuất hành",
        "An táng",
        "Khai trương, Cưới hỏi, Xuất hành, Động thổ"
    )
    private val TRUC_SCORE = intArrayOf(0, 1, 1, 0, 1, 0, -1, -1, 1, 0, 1, -1)

    data class Info(
        val dayCanChi: String, val monthCanChi: String, val truc: String,
        val star: String, val hoangDao: Boolean, val rating: String,
        val good: String, val bad: String
    )

    private fun dayChi(jdn: Int) = (jdn + 1) % 12

    /** Chỉ số tháng theo tiết khí (0 = tháng Dần, bắt đầu từ Lập xuân 315°). */
    private fun termMonth(jdn: Int): Int {
        val deg = LunarCalendar.sunDeg(jdn)
        return (((deg - 315 + 360) % 360) / 30).toInt().coerceIn(0, 11)
    }

    private fun trucIndex(jdn: Int): Int {
        val mIdx = termMonth(jdn)
        // ngày vào tiết (đổi tháng) lấy trực của ngày hôm trước
        if (termMonth(jdn - 1) != mIdx) {
            val pm = termMonth(jdn - 1)
            return ((dayChi(jdn - 1) - (2 + pm) % 12) + 12) % 12
        }
        return ((dayChi(jdn) - (2 + mIdx) % 12) + 12) % 12
    }

    fun of(d: Int, m: Int, y: Int, l: LunarCalendar.Lunar): Info {
        val jdn = LunarCalendar.julian(d, m, y)
        val dayCC = "${CAN[(jdn + 9) % 10]} ${CHI[dayChi(jdn)]}"
        val monthCan = ((l.year * 12 + l.month + 3) % 10 + 10) % 10
        val monthChi = (l.month + 1) % 12
        val monthCC = "${CAN[monthCan]} ${CHI[monthChi]}"

        val ti = trucIndex(jdn)
        // sao hoàng đạo: Thanh Long khởi ở chi tùy tháng âm (1,7 Tý; 2,8 Dần; 3,9 Thìn; 4,10 Ngọ; 5,11 Thân; 6,12 Tuất)
        val startChi = ((l.month - 1) % 6) * 2
        val si = ((dayChi(jdn) - startChi) + 12) % 12
        val hoang = si in GOOD_STAR

        val score = (if (hoang) 1 else -1) + TRUC_SCORE[ti]
        val rating = when { score >= 2 -> "Ngày tốt"; score <= -2 -> "Ngày xấu"; else -> "Bình thường" }
        val good = GOOD[ti].ifEmpty { "Không có" }
        return Info(dayCC, monthCC, TRUC[ti], STAR[si], hoang, rating, good, BAD[ti])
    }
}
