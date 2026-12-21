package com.example.clockweather.tet

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.clockweather.ClockWidget
import com.example.clockweather.MainActivity
import com.example.clockweather.R

/*
 * Giao diện Đồng Hồ Tết viết bằng Jetpack Glance. Ba lớp, từ dưới lên:
 *   1. NỀN KÍNH: tetw_g_card (đỏ nâu trong mờ, viền sáng mảnh, bo 20dp; Android 12+ cắt gọn mọi thứ theo góc bo).
 *   2. TRANG TRÍ: ảnh trong suốt đặt vào ô riêng (cành đào góc trên phải, đèn lồng trong lề phải, lì xì, đèn lồng,
 *      cành đào dưới, pháo hoa, cụm số năm + đồng hồ đỏ, dải Chúc Mừng Năm Mới). Ô trang trí không trùng ô chữ.
 *   3. NỘI DUNG: chữ cỡ cố định (đã bù cỡ chữ hệ thống), xếp theo mức TetLevel lấy từ chiều cao ô.
 * Không có hiệu ứng mờ dần giữa hai mức: màn hình chính không cho widget chạy hiệu ứng. Trong khoảng giữa hai mức,
 * phần cao dư chia vào các khoảng trống co giãn (Spacer có weight), nên bố cục không vỡ và không cắt chữ.
 */

// ---------------- màu ----------------
private val GOLD = Color(0xFFF4CF8C)
private val CREAM = Color(0xFFF6E7D8)
private val WHITE = Color(0xFFFFF6EC)
private val SOFT = Color(0xFFDCC3B2)
private val DIM = Color(0xFFC9AE9C)
private val LUNAR_TXT = Color(0xFFFFF0D2)
private val TODAY_TXT = Color(0xFF6B2A12)
private val DATE_GOLD = Color(0xFFE9C489)
private val RAIN_TXT = Color(0xFFCFE6FF)

/** Cỡ chữ theo dp: chia cho tỉ lệ cỡ chữ hệ thống để chữ không phình khi người dùng tăng cỡ chữ (giữ đúng ngưỡng các mức). */
@Composable
private fun dpText(v: Float): TextUnit = (v / LocalContext.current.resources.configuration.fontScale.coerceAtLeast(0.5f)).sp

@Composable
private fun T(text: String, size: Float, color: Color, weight: FontWeight = FontWeight.Normal, modifier: GlanceModifier = GlanceModifier,
              maxLines: Int = 1, align: TextAlign = TextAlign.Start) =
    Text(text, modifier = modifier, maxLines = maxLines,
        style = TextStyle(color = ColorProvider(color), fontSize = dpText(size), fontWeight = weight, textAlign = align))

/** Ảnh trang trí: mô tả rỗng để trình đọc màn hình bỏ qua. */
@Composable
private fun Deco(res: Int, w: Dp, h: Dp, modifier: GlanceModifier = GlanceModifier) =
    Image(ImageProvider(res), contentDescription = "", modifier = modifier.size(w, h), contentScale = ContentScale.Fit)

@Composable private fun VSpace(h: Dp) = Spacer(GlanceModifier.height(h))
@Composable private fun HSpace(w: Dp) = Spacer(GlanceModifier.width(w))
@Composable private fun ColumnScope.Grow() = Spacer(GlanceModifier.defaultWeight())
@Composable private fun RowScope.GrowW() = Spacer(GlanceModifier.defaultWeight())

/** Ghép tên sự kiện cho gọn như ảnh mẫu. */
private fun shortName(n: String, narrow: Boolean): String {
    var s = n.replace("Quân đội nhân dân", "QĐND")
    if (narrow) s = s.replace("Việt Nam", "VN")
    return s
}

private fun refreshAction(ctx: Context): Action =
    actionSendBroadcast(Intent(ctx, ClockWidget::class.java).setAction(ClockWidget.ACTION_REFRESH))

/** Gốc widget: chọn mức theo chiều cao ô hiện tại (LocalSize = kích thước bản Glance đang dựng). */
@Composable
fun TetRoot(s: TetUiState) {
    val level = TetLevel.forHeight(LocalSize.current.height.value)
    TetContent(s, level)
}

@Composable
fun TetContent(s: TetUiState, level: TetLevel) {
    val ctx = LocalContext.current
    Box(GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.tetw_g_card)).cornerRadius(20.dp)
        .clickable(actionStartActivity<MainActivity>())) {
        // lớp 2: trang trí góc trên phải (cành đào) và đèn lồng nhỏ trong lề phải
        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
            Column(horizontalAlignment = Alignment.End) {
                Deco(R.drawable.tetw_goc_dao, 86.dp, 23.dp, GlanceModifier.padding(end = 6.dp))
                Deco(R.drawable.tetw_denlong, 11.dp, 22.dp, GlanceModifier.padding(end = 2.dp))
            }
        }
        // lớp 3: nội dung. Glance cho mỗi Column/Row tối đa 10 con, nên từng phần được gói trong Column riêng.
        Column(GlanceModifier.fillMaxSize().padding(start = 15.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)) {
            Column(GlanceModifier.fillMaxWidth()) {
                Header(ctx, s)
                if (level >= TetLevel.L43) {
                    VSpace(4.dp); Divider(); VSpace(4.dp)
                    WeekBar(s)
                }
            }
            when (level) {
                TetLevel.L42, TetLevel.L43 -> Grow()
                TetLevel.L44 -> { VSpace(8.dp); Grow(); Middle44(s); Grow() }
                TetLevel.L45 -> { VSpace(8.dp); Grow(); Middle45(s); Grow() }
                TetLevel.L46 -> {
                    Grow(); Banner46(s); Grow()
                    Column(GlanceModifier.fillMaxWidth()) {
                        Events46(s); VSpace(6.dp); Divider(); VSpace(6.dp)
                        ForecastRow(s)
                    }
                }
            }
        }
    }
}

// ---------------- khối đầu ----------------
@Composable
private fun Header(ctx: Context, s: TetUiState) {
    Row(GlanceModifier.fillMaxWidth()) {
        Column {
            AndroidRemoteViews(clockViews(ctx), GlanceModifier.size(112.dp, 50.dp))
            T(s.date, 12f, CREAM, FontWeight.Medium)
            VSpace(6.dp)
            Box(GlanceModifier.background(ImageProvider(R.drawable.tetw_g_lunar)).padding(start = 11.dp, end = 11.dp, top = 2.dp, bottom = 2.dp)) {
                T(s.lunar, 11f, LUNAR_TXT, FontWeight.Bold)
            }
        }
        GrowW()
        // cụm thời tiết: chạm để làm mới dữ liệu
        Column(horizontalAlignment = Alignment.End, modifier = GlanceModifier.clickable(refreshAction(ctx))) {
            VSpace(12.dp) // chừa chỗ cho cành đào góc trên phải
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(ImageProvider(s.icon), contentDescription = s.desc, modifier = GlanceModifier.size(36.dp, 30.dp), contentScale = ContentScale.Fit)
                HSpace(4.dp)
                T(s.temp, 24f, WHITE, FontWeight.Bold)
            }
            VSpace(1.dp)
            T(s.desc, 12.5f, WHITE, FontWeight.Bold)
            VSpace(1.dp)
            T(s.hiLo, 10f, SOFT)
            VSpace(4.dp)
            Row {
                Row(GlanceModifier.background(ImageProvider(R.drawable.tetw_g_pill)).padding(start = 6.dp, end = 7.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Image(ImageProvider(R.drawable.ic_tet_umbrella), contentDescription = "Khả năng mưa", modifier = GlanceModifier.size(10.dp, 10.dp))
                    HSpace(3.dp)
                    T(s.rain, 10f, WHITE, FontWeight.Medium)
                }
                if (s.aqi != null) {
                    HSpace(5.dp)
                    Box(GlanceModifier.background(ImageProvider(R.drawable.tetw_g_pill)).padding(start = 7.dp, end = 7.dp, top = 2.dp, bottom = 2.dp)) {
                        T(s.aqi, 10f, WHITE, FontWeight.Medium)
                    }
                }
            }
        }
    }
}

/** Giờ:phút chạy trực tiếp: TextClock trong RemoteViews nhúng vào Glance; chạm mở ứng dụng đồng hồ. */
private fun clockViews(ctx: Context): RemoteViews {
    val rv = RemoteViews(ctx.packageName, R.layout.tet_clock)
    ClockWidget.bindClock(ctx, rv, R.id.tetTime)
    return rv
}

@Composable
private fun Divider() =
    Image(ImageProvider(R.drawable.tetw_div_knot), contentDescription = "", modifier = GlanceModifier.fillMaxWidth().height(9.dp), contentScale = ContentScale.Fit)

// ---------------- thanh tuần ----------------
@Composable
private fun WeekBar(s: TetUiState) {
    Row(GlanceModifier.fillMaxWidth().background(ImageProvider(R.drawable.tetw_g_week)).padding(3.dp)) {
        s.week.forEach { d ->
            var m = GlanceModifier.defaultWeight().padding(top = 3.dp, bottom = 3.dp)
            if (d.today) m = GlanceModifier.defaultWeight().background(ImageProvider(R.drawable.tetw_g_today)).padding(top = 3.dp, bottom = 3.dp)
            Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
                T(d.dow, 9.5f, if (d.today) TODAY_TXT else SOFT, FontWeight.Medium)
                T(d.day, 15f, if (d.today) TODAY_TXT else WHITE, FontWeight.Bold)
                T(d.lunar, 8f, if (d.today) TODAY_TXT else DIM)
            }
        }
    }
}

// ---------------- cụm số năm + đồng hồ đỏ ----------------
/** Số năm vàng: chữ số thứ hai (số 0) thay bằng đồng hồ đỏ, như ảnh mẫu. */
private fun digitRes(ch: Char): Int = when (ch) {
    '0' -> R.drawable.tetw_so_0; '1' -> R.drawable.tetw_so_1; '2' -> R.drawable.tetw_so_2; '3' -> R.drawable.tetw_so_3
    '4' -> R.drawable.tetw_so_4; '5' -> R.drawable.tetw_so_5; '6' -> R.drawable.tetw_so_6; '7' -> R.drawable.tetw_so_7
    '8' -> R.drawable.tetw_so_8; else -> R.drawable.tetw_so_9
}

@Composable
private fun Digit(ch: Char, h: Dp) = Deco(digitRes(ch), h * 0.74f, h)

@Composable
private fun YearClock(h: Dp) = Deco(R.drawable.tetw_dongho, h * 1.08f, h * 1.08f)

/** "20" trên, "26" dưới (đồng hồ thay số 0). */
@Composable
private fun YearStack(year: Int, h: Dp) {
    val y = year.toString().padStart(4, '0')
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Digit(y[0], h); if (y[1] == '0') YearClock(h) else Digit(y[1], h)
        }
        Row { Digit(y[2], h); Digit(y[3], h) }
    }
}

// 4x4: cụm số bên trái, sự kiện bên phải, lì xì góc dưới phải
@Composable
private fun Middle44(s: TetUiState) {
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        YearStack(s.year, 40.dp)
        HSpace(10.dp)
        Column(GlanceModifier.defaultWeight()) { EventsTwoLine(s.events.take(4), narrow = true) }
        Column(GlanceModifier.width(30.dp).height(100.dp), verticalAlignment = Alignment.Bottom, horizontalAlignment = Alignment.End) {
            Deco(R.drawable.tetw_lixi_mai, 30.dp, 30.dp)
        }
    }
}

// 4x5: cụm số có pháo hoa + dải Chúc Mừng Năm Mới + cành đào dưới; sự kiện (thêm Tết Nguyên Đán); đèn lồng góc dưới phải
@Composable
private fun Middle45(s: TetUiState) {
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Deco(R.drawable.tetw_phaohoa, 26.dp, 26.dp)
                    HSpace(56.dp)
                    Deco(R.drawable.tetw_phaohoa, 22.dp, 22.dp)
                }
                YearStack(s.year, 40.dp)
            }
            VSpace(2.dp)
            Deco(R.drawable.tetw_ruybang, 104.dp, 18.dp)
            VSpace(4.dp)
            Deco(R.drawable.tetw_canh_dao, 96.dp, 26.dp)
        }
        HSpace(10.dp)
        Column(GlanceModifier.defaultWeight()) { EventsTwoLine(s.events.take(4) + s.tet, narrow = true) }
        Column(GlanceModifier.width(28.dp).height(150.dp), verticalAlignment = Alignment.Bottom, horizontalAlignment = Alignment.End) {
            Deco(R.drawable.tetw_denlong_mai, 28.dp, 34.dp)
        }
    }
}

@Composable
private fun EventsTwoLine(list: List<TetEvent>, narrow: Boolean) = Column(GlanceModifier.fillMaxWidth()) {
    list.forEachIndexed { i, e ->
        if (i > 0) VSpace(4.dp)
        Row(GlanceModifier.fillMaxWidth()) {
            Image(ImageProvider(R.drawable.tetw_g_bar), contentDescription = "", modifier = GlanceModifier.size(2.5.dp, 24.dp), contentScale = ContentScale.FillBounds)
            HSpace(7.dp)
            Column(GlanceModifier.defaultWeight()) {
                T(shortName(e.name, narrow), 11f, WHITE, FontWeight.Bold)
                VSpace(1.dp)
                T("• " + e.date, 9f, DATE_GOLD)
            }
        }
    }
}

// 4x6: dải ngang "2026" + Chúc Mừng Năm Mới, sự kiện 1 dòng, 4 thẻ dự báo
@Composable
private fun Banner46(s: TetUiState) {
    val y = s.year.toString().padStart(4, '0')
    Column(GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(GlanceModifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Deco(R.drawable.tetw_phaohoa, 34.dp, 34.dp); GrowW()
                Deco(R.drawable.tetw_goc_dao, 56.dp, 16.dp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Digit(y[0], 46.dp); if (y[1] == '0') YearClock(46.dp) else Digit(y[1], 46.dp); Digit(y[2], 46.dp); Digit(y[3], 46.dp)
            }
        }
        VSpace(3.dp)
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Deco(R.drawable.tetw_lapl, 12.dp, 12.dp); GrowW()
            Deco(R.drawable.tetw_ruybang, 168.dp, 28.dp); GrowW()
            Deco(R.drawable.tetw_denlong, 15.dp, 28.dp)
        }
    }
}

@Composable
private fun Events46(s: TetUiState) = Column(GlanceModifier.fillMaxWidth()) {
    s.events.take(4).forEachIndexed { i, e ->
        if (i > 0) VSpace(6.dp)
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(ImageProvider(R.drawable.tetw_g_bar), contentDescription = "", modifier = GlanceModifier.size(2.5.dp, 13.dp), contentScale = ContentScale.FillBounds)
            HSpace(7.dp)
            T(shortName(e.name, false), 11.5f, WHITE, FontWeight.Medium, GlanceModifier.defaultWeight())
            HSpace(6.dp)
            T("• " + e.date, 10f, DATE_GOLD)
        }
    }
}

@Composable
private fun ForecastRow(s: TetUiState) {
    Row(GlanceModifier.fillMaxWidth()) {
        s.forecast.take(4).forEachIndexed { i, f ->
            if (i > 0) HSpace(6.dp)
            Column(GlanceModifier.defaultWeight().background(ImageProvider(R.drawable.tetw_g_fc)).padding(top = 5.dp, bottom = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                T(f.label, 11f, WHITE, FontWeight.Bold)
                VSpace(2.dp)
                Image(ImageProvider(f.icon), contentDescription = "", modifier = GlanceModifier.size(30.dp, 24.dp), contentScale = ContentScale.Fit)
                VSpace(2.dp)
                T(f.range, 10.5f, WHITE, FontWeight.Bold)
                VSpace(1.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(ImageProvider(R.drawable.ic_tet_umbrella), contentDescription = "", modifier = GlanceModifier.size(8.dp, 8.dp))
                    HSpace(2.dp)
                    T(f.rain, 9f, RAIN_TXT)
                }
            }
        }
    }
}
