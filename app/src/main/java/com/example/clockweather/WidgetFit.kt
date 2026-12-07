package com.example.clockweather

import android.graphics.Bitmap
import android.util.DisplayMetrics

/**
 * Widget vẽ bằng ảnh nền + chữ/kim đặt theo tỷ lệ (Sơn Thủy, Lịch Tổng Hợp, Đồng hồ Thời Tiết).
 * Giữ đúng tỷ lệ trên mọi máy: trong layout, ảnh nền là ImageView wrap_content + adjustViewBounds (Android tự co
 * ảnh vừa ô THẬT mà không méo), các lớp chữ/kim bám đúng 4 cạnh của ảnh (RelativeLayout align...).
 * Không dựa vào kích thước launcher báo về (vivo báo sai -> trước đây bị dẹt).
 */
object WidgetFit {
    /** Đánh dấu mật độ thấp để kích thước "gốc" của ảnh luôn lớn hơn ô widget -> ảnh luôn được co xuống vừa khít ô. */
    fun big(b: Bitmap): Bitmap { b.density = DisplayMetrics.DENSITY_LOW; return b }
}
