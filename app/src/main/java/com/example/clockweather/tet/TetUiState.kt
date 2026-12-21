package com.example.clockweather.tet

/**
 * Dữ liệu hiển thị của widget Đồng Hồ Tết, tách riêng khỏi giao diện để dễ gắn API thật.
 * Giờ:phút không nằm ở đây vì chạy trực tiếp bằng TextClock (luôn đúng từng phút, không cần cập nhật widget).
 */
data class TetUiState(
    val date: String,              // "CN, 20 tháng 12"
    val lunar: String,             // "12/11 ÂL"
    val temp: String,              // "13°C"
    val icon: Int,                 // ảnh thời tiết 3D có sẵn trong app (R.drawable.ic_w_*)
    val desc: String,              // "Ít mây"
    val hiLo: String,              // "Thấp 11° · Cao 17°"
    val rain: String,              // "5%"
    val aqi: String?,              // "AQI 98" hoặc null khi chưa có số
    val week: List<TetDay>,        // 7 ngày, thứ Hai -> Chủ Nhật
    val events: List<TetEvent>,    // ngày lễ sắp tới (tối đa 4)
    val tet: TetEvent,             // Tết Nguyên Đán gần nhất, kèm số ngày còn lại
    val year: Int,                 // năm hiện trên cụm số vàng (năm của Tết gần nhất)
    val forecast: List<TetForecast>, // 4 ngày: Nay, rồi các thứ tiếp theo
    val place: String = ""       // "Phường Hoàn Kiếm, Hà Nội": phường/xã và tỉnh/thành phố
)

data class TetDay(val dow: String, val day: String, val lunar: String, val today: Boolean)

data class TetEvent(val name: String, val date: String)

data class TetForecast(val label: String, val icon: Int, val range: String, val rain: String)
