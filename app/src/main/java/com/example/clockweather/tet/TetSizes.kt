package com.example.clockweather.tet

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/**
 * 5 mức của Đồng Hồ Tết và ngưỡng chiều cao (dp) để bật từng mức.
 * Mỗi ngưỡng lớn hơn chiều cao nội dung của mức đó (đã đo trên máy ảo) và có chừa phần dư,
 * nên một mức chỉ hiện khi ô đủ chỗ chứa trọn: không bao giờ cắt nửa dòng chữ.
 * Theo ô máy 1 màn hình phổ biến (rộng ~330 dp): 4x2 ~150, 4x3 ~240, 4x4 ~330, 4x5 ~420, 4x6 ~510 dp.
 */
enum class TetLevel(val label: String, val minHeightDp: Float) {
    L42("4x2", 0f), L43("4x3", 212f), L44("4x4", 312f), L45("4x5", 392f), L46("4x6", 470f);

    companion object {
        fun forHeight(hDp: Float): TetLevel = entries.last { hDp >= it.minHeightDp }

        /**
         * Bộ kích thước đưa cho Glance (SizeMode.Responsive). Android 12+: gửi một lần đủ 5 bản,
         * chính màn hình chính chọn bản theo ô thật đang hiện (không dựa vào số máy báo về).
         * Bề rộng khoá thấp để mức nào cũng vừa ngang; chỉ chiều cao quyết định.
         */
        val BREAKPOINTS: Set<DpSize> = entries.map { DpSize(120.dp, maxOf(1f, it.minHeightDp).dp) }.toSet()
    }
}
