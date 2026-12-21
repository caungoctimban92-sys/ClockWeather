package com.example.clockweather.tet

import com.example.clockweather.R

/** Dữ liệu mẫu đúng như ảnh giao diện (dùng cho ảnh xem trước và bài thử). */
object TetMock {
    fun sample(year: Int = 2027): TetUiState = TetUiState(
        date = "T2, 21 tháng 12", lunar = "13/11 ÂL",
        temp = "13°C", icon = R.drawable.ic_w_partly, desc = "Ít mây", hiLo = "Thấp 11° · Cao 17°",
        rain = "5%", aqi = "AQI 98",
        week = listOf(
            TetDay("T2", "21", "13/11", true), TetDay("T3", "22", "14", false), TetDay("T4", "23", "15", false),
            TetDay("T5", "24", "16", false), TetDay("T6", "25", "17", false), TetDay("T7", "26", "18", false),
            TetDay("CN", "27", "19", false)),
        events = listOf(
            TetEvent("Ngày thành lập Quân đội nhân dân Việt Nam", "T3 22/12"), TetEvent("Đêm Giáng sinh", "T5 24/12"),
            TetEvent("Giáng sinh", "T6 25/12"), TetEvent("Tết Dương lịch", "T6 1/1")),
        tet = TetEvent("Tết Nguyên Đán $year", "còn 47 ngày"),
        year = year,
        forecast = listOf(
            TetForecast("Nay", R.drawable.ic_w_partly, "11°–17°", "5%"), TetForecast("T2", R.drawable.ic_w_cloud, "9°–17°", "5%"),
            TetForecast("T3", R.drawable.ic_w_sun, "9°–20°", "5%"), TetForecast("T4", R.drawable.ic_w_rain, "14°–20°", "56%")),
        place = "Phường Hoàn Kiếm, Hà Nội"
    )

    /** Chữ dài nhất có thể gặp, để thử không vỡ bố cục. */
    fun longest(): TetUiState = sample().copy(
        date = "T4, 28 tháng 12", lunar = "29/11 ÂL", temp = "-10°C", icon = R.drawable.ic_w_thunder, desc = "Mưa dông rất to",
        hiLo = "Thấp -12° · Cao -10°", rain = "100%", aqi = "AQI 312",
        events = listOf(
            TetEvent("Ngày thành lập Quân đội nhân dân Việt Nam", "T3 22/12"), TetEvent("Ngày Quốc phòng toàn dân", "CN 22/12"),
            TetEvent("Ngày Thầy thuốc Việt Nam kỷ niệm", "T5 27/2"), TetEvent("Giỗ Tổ Hùng Vương", "T2 10/3")),
        tet = TetEvent("Tết Nguyên Đán 2027", "còn 100 ngày"),
        forecast = sample().forecast.map { it.copy(range = "-12°–-10°", rain = "100%") },
        place = "Phường Thủ Dầu Một, TP. Hồ Chí Minh")
}
