package com.example.clockweather.tet

import androidx.compose.runtime.Composable
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.layout.fillMaxSize

/*
 * Giao diện Đồng Hồ Tết. Glance lo phần co giãn: SizeMode.Responsive gửi đủ 5 bản, màn hình chính chọn bản
 * theo chiều cao ô thật (TetLevel). Mỗi bản là một bố cục RemoteViews (TetViews): ảnh nền Thuong gửi cho đúng
 * mức đó + chữ thật đặt đúng ô trên ảnh. Không thu phóng chữ: cỡ chữ cố định theo dp.
 */
@Composable
fun TetRoot(s: TetUiState) {
    val level = TetLevel.forHeight(LocalSize.current.height.value)
    TetContent(s, level)
}

@Composable
fun TetContent(s: TetUiState, level: TetLevel) {
    val ctx = LocalContext.current
    AndroidRemoteViews(TetViews.build(ctx, s, level), GlanceModifier.fillMaxSize())
}
