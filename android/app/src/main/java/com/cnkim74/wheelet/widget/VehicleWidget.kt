package com.cnkim74.wheelet.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.cnkim74.wheelet.MainActivity
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Gold = ColorProvider(Color(0xFFC8962F))
private val TextMain = ColorProvider(Color(0xFFEDEDED))
private val Muted = ColorProvider(Color(0xFF8A8A8E))
private val Orange = ColorProvider(Color(0xFFE8933A))
private val Bg = Color(0xFF16161A)

private fun grouped(n: Int) = NumberFormat.getInstance(Locale.KOREA).format(n)

/**
 * 홈 화면 위젯 — 선택 차량의 요약 (iOS VehicleWidget 대응).
 * 전기차: 배터리 %(차량 정보에 입력된 값) · 그 외: 누적 주행. 아래에 이번 달 지출과 기준 시각.
 * 주행 가능 거리 추정치(배터리×계수)는 쓰지 않는다.
 */
class VehicleWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetBridge.read(context)
        provideContent { Content(context, snap) }
    }

    @Composable
    private fun Content(context: Context, snap: WidgetSnapshot?) {
        Column(
            GlanceModifier.fillMaxSize().background(Bg).cornerRadius(20.dp).padding(14.dp)
                .clickable(actionStartActivity(android.content.Intent(context, MainActivity::class.java))),
        ) {
            Text("Carage", style = TextStyle(color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold))
            if (snap == null) {
                Spacer(GlanceModifier.height(8.dp))
                Text(
                    "카라지를 열어 차량을 등록하면 여기에 요약이 보여요.",
                    style = TextStyle(color = Muted, fontSize = 12.sp),
                )
                return@Column
            }
            Text(snap.vehicleName, style = TextStyle(color = TextMain, fontSize = 13.sp), maxLines = 1)
            Spacer(GlanceModifier.height(6.dp))

            val showBattery = snap.isEv && snap.battery > 0
            Text(
                if (showBattery) "배터리" else "누적 주행",
                style = TextStyle(color = Muted, fontSize = 11.sp),
            )
            Text(
                if (showBattery) "${snap.battery}%" else "${grouped(snap.odometerKm)} km",
                style = TextStyle(color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Spacer(GlanceModifier.defaultWeight())

            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    snap.spendMonth?.let { "${it}월 지출" } ?: "지출",
                    style = TextStyle(color = Muted, fontSize = 11.sp),
                    modifier = GlanceModifier.defaultWeight(),
                )
                Text(
                    snap.spendWon?.let { "₩${grouped(it)}" } ?: "—",
                    style = TextStyle(color = TextMain, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                )
            }
            val updated = Instant.ofEpochMilli(snap.updatedAtMillis).atZone(ZoneId.systemDefault())
            val stale = System.currentTimeMillis() - snap.updatedAtMillis > 24 * 3600 * 1000L
            Text(
                updated.format(DateTimeFormatter.ofPattern("M/d HH:mm")) + " 기준",
                style = TextStyle(color = if (stale) Orange else Muted, fontSize = 10.sp),
            )
        }
    }
}

class VehicleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = VehicleWidget()
}
