package com.example.clockweather.tet

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent

/** Widget Glance: đọc số liệu thật rồi dựng đủ 5 mức; màn hình chính chọn mức theo ô thật. */
class TetGlanceWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(TetLevel.BREAKPOINTS)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = try { TetRepo.load(context) } catch (e: Throwable) { TetMock.sample() }
        provideContent { TetRoot(state) }
    }
}
