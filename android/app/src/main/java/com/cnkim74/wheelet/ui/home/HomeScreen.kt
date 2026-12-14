package com.cnkim74.wheelet.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cnkim74.wheelet.data.LeaseProjection
import com.cnkim74.wheelet.data.Vehicle
import com.cnkim74.wheelet.data.VaultRecord
import com.cnkim74.wheelet.data.YearRecap
import com.cnkim74.wheelet.data.maintenanceChecklist
import com.cnkim74.wheelet.ui.common.BrandLogo
import com.cnkim74.wheelet.ui.common.LoadFailedBanner
import com.cnkim74.wheelet.ui.common.card
import com.cnkim74.wheelet.ui.common.grouped
import com.cnkim74.wheelet.ui.common.recordTime
import com.cnkim74.wheelet.ui.theme.CardBg
import com.cnkim74.wheelet.ui.theme.CardBorder
import com.cnkim74.wheelet.ui.theme.Gold
import com.cnkim74.wheelet.ui.theme.Green
import com.cnkim74.wheelet.ui.theme.Muted
import com.cnkim74.wheelet.ui.theme.Orange
import com.cnkim74.wheelet.ui.theme.Red
import com.cnkim74.wheelet.ui.theme.TextMain

/** 홈 콘텐츠 (상태는 상위 RootScreen이 소유). */
@Composable
fun HomeContent(
    s: HomeUiState,
    modifier: Modifier = Modifier,
    onOpenRecap: () -> Unit = {},
    onRetryRecords: () -> Unit = {},
    onEditVehicle: () -> Unit = {},
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandLogo(size = 38.sp)
            Spacer(Modifier.width(12.dp))
            Text(greeting(), color = Muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))

        if (s.recordsFailed) {
            LoadFailedBanner("기록을 불러오지 못했어요. 연결을 확인해 주세요.", onRetryRecords)
            Spacer(Modifier.height(12.dp))
        }

        s.selected?.let { HeroCard(it) }
        Spacer(Modifier.height(12.dp))
        InsightCard(s.insight, s.insightLoading)
        if (YearRecap.isSeason()) {
            Spacer(Modifier.height(12.dp))
            RecapBanner(onOpenRecap)
        }
        s.selected?.let { v ->
            val p = if (v.isContract) v.leaseProjection() else null
            if (p != null) {
                Spacer(Modifier.height(12.dp))
                LeaseProjectionCard(p, v.leaseOverFeeWon, onEditVehicle)
            } else if (v.isContract && (v.leaseLimitKm ?: 0) > 0) {
                Spacer(Modifier.height(12.dp))
                LeaseSetupHint(onEditVehicle)
            }
        }
        Spacer(Modifier.height(12.dp))
        s.selected?.let { MaintenanceCard(it, s.records) }
        Spacer(Modifier.height(18.dp))

        Text("최근 기록", color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        if (s.records.isEmpty()) {
            Text(if (s.recordsFailed) "—" else "아직 기록이 없어요", color = Muted, fontSize = 12.sp)
        } else {
            s.records.take(5).forEach { RecordRow(it); Spacer(Modifier.height(8.dp)) }
        }
        Spacer(Modifier.height(80.dp))   // FAB에 가리지 않게
    }
}

private fun greeting(): String = when (java.time.LocalTime.now().hour) {
    in 5..10 -> "좋은 아침이에요"
    in 11..16 -> "좋은 오후예요"
    in 17..21 -> "좋은 저녁이에요"
    else -> "안녕하세요"
}

@Composable
private fun HeroCard(v: Vehicle) {
    Column(Modifier.card(radius = 20).padding(2.dp)) {
        val sub = listOfNotNull(v.maker, v.model).joinToString(" ")
        Text(v.name, color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Text(
            listOfNotNull(v.plate, sub.ifEmpty { null }, v.fuelType).joinToString(" · "),
            color = Muted, fontSize = 11.sp
        )
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                InfoRow("누적 주행", "${grouped(v.odometerKm)} km")
                if (v.isContract && (v.leaseLimitKm ?: 0) > 0) {
                    InfoRow("약정 주행", "${grouped(v.leaseDriven)} / ${grouped(v.leaseLimitKm ?: 0)} km")
                }
                if (v.isEv) InfoRow("배터리", "${v.battery}% · 차량 정보 기준")
            }
            if (v.isEv) {
                Spacer(Modifier.width(14.dp))
                BatteryRing(v.battery)
            }
        }
    }
}

@Composable
private fun BatteryRing(pct: Int) {
    val color = when {
        pct >= 20 -> Green
        pct >= 10 -> Gold
        else -> Red
    }
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(74.dp)) {
        Canvas(Modifier.size(74.dp)) {
            val stroke = 7.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = Color(0x14FFFFFF), startAngle = -90f, sweepAngle = 360f, useCenter = false,
                topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke)
            )
            drawArc(
                color = color, startAngle = -90f, sweepAngle = 360f * pct / 100f, useCenter = false,
                topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
        Text("$pct%", color = color, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun InsightCard(tip: String?, loading: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0x1FC8962F))
            .border(1.dp, Color(0x59C8962F), RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("AI 인사이트", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                if (loading) {
                    Spacer(Modifier.width(6.dp))
                    CircularProgressIndicator(color = Gold, strokeWidth = 2.dp, modifier = Modifier.size(12.dp))
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                tip ?: "차량과 기록을 바탕으로 관리 팁을 보여드려요.",
                color = TextMain, fontSize = 13.sp, lineHeight = 18.sp
            )
        }
    }
}

/** 12월·1월에만 보이는 결산 진입 배너 */
@Composable
private fun RecapBanner(onClick: () -> Unit) {
    val year = YearRecap.featuredYear()
    Row(
        Modifier.card(border = Gold.copy(alpha = 0.45f)).clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("$year 내 차 결산", color = Gold, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("한 해 지출과 주행을 한 장으로 정리했어요", color = Muted, fontSize = 11.sp)
        }
        Text("›", color = Gold, fontSize = 20.sp)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Muted, fontSize = 13.sp)
        Text(value, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun RecordRow(r: VaultRecord) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CardBg)
            .border(1.dp, CardBorder, RoundedCornerShape(14.dp))
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(r.title, color = TextMain, fontSize = 13.sp)
            Text(recordTime(r), color = Muted, fontSize = 11.sp)
        }
        r.amountWon?.let {
            Text("₩${grouped(it)}", color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun MaintenanceCard(v: Vehicle, records: List<VaultRecord>) {
    val items = maintenanceChecklist(v, records).take(6)
    Column(Modifier.card()) {
        Text("정비 체크", color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        items.forEach { m ->
            val (right, color) = when {
                m.remainingKm != null && m.remainingKm < 0 ->
                    "${grouped(-m.remainingKm)}km 초과" to Red
                m.remainingKm != null ->
                    "${grouped(m.remainingKm)}km 남음" to Green
                m.lastDate != null -> "최근 ${m.lastDate}" to Green
                else -> "기록 없음" to Muted
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(m.name, color = TextMain, fontSize = 12.5.sp)
                Text(right, color = color, fontSize = 11.sp)
            }
        }
    }
}

/** 약정거리는 있는데 계약 기간이 없어 예측을 못 할 때 */
@Composable
private fun LeaseSetupHint(onEdit: () -> Unit) {
    Column(Modifier.card().clickable { onEdit() }) {
        Text("약정거리 예측", color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            "계약 시작일과 종료일을 입력하면 만료 시 예상 주행과 대응 가이드를 볼 수 있어요. (차고 → 차량 정보 수정)",
            color = Muted, fontSize = 11.5.sp, lineHeight = 16.sp,
        )
    }
}

/** 계약서 기반 약정거리 초과 예측 + 대응 가이드 (iOS leaseProjectionCard + leaseGuide) */
@Composable
private fun LeaseProjectionCard(p: LeaseProjection, fee: Int?, onEdit: () -> Unit) {
    val over = p.overageKm > 0
    val accent = if (over) Orange else Green
    val paceOver = p.paceRatioPct > 100
    val paceColor = if (paceOver) Orange else Green
    Column(Modifier.card(border = accent.copy(alpha = 0.3f))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("약정거리 예측", color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f))
            Text(if (p.isOverPace) "빠른 페이스" else "여유 페이스", color = paceColor, fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text("오늘 기준 적정 대비 ", color = Muted, fontSize = 11.sp)
            Text("${p.paceRatioPct}%", color = paceColor, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(
                if (paceOver) " · ${p.paceRatioPct - 100}% 빠름" else " · 여유",
                color = paceColor, fontSize = 11.sp,
            )
        }
        Spacer(Modifier.height(8.dp))
        LeaseBar(p)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("오늘 적정 ${grouped(p.allowedToDateKm)}km · 현재 ${grouped(p.drivenKm)}km",
                color = Muted, fontSize = 10.5.sp, modifier = Modifier.weight(1f))
            Text("하루 ${Math.round(p.dailyPaceKm)}/${p.allowedDailyKm}km", color = Muted, fontSize = 10.5.sp)
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("만료 시 예상 ${grouped(p.projectedTotalKm)}km / 약정 ${grouped(p.limitKm)}km",
                color = TextMain.copy(alpha = 0.8f), fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text(
                if (over) "초과 +${grouped(p.overageKm)}km" else "여유 ${grouped(-p.overageKm)}km",
                color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = CardBorder)
        Spacer(Modifier.height(10.dp))
        LeaseGuide(p, fee, onEdit)
    }
}

/** 진도 막대: 현재 주행 / 만료 시 예상, 약정 100% 지점 표시 */
@Composable
private fun LeaseBar(p: LeaseProjection) {
    val scaleMax = maxOf(p.limitKm, p.projectedTotalKm).coerceAtLeast(1).toFloat()
    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
        val h = size.height
        val r = androidx.compose.ui.geometry.CornerRadius(h / 2, h / 2)
        drawRoundRect(Color(0x14FFFFFF), cornerRadius = r)
        val projW = size.width * (p.projectedTotalKm / scaleMax)
        val limitX = size.width * (p.limitKm / scaleMax)
        drawRoundRect(Gold.copy(alpha = 0.28f), size = Size(minOf(projW, limitX), h), cornerRadius = r)
        if (projW > limitX) {
            drawRect(Red.copy(alpha = 0.55f), topLeft = Offset(limitX, 0f), size = Size(projW - limitX, h))
        }
        drawRoundRect(Gold, size = Size(size.width * (p.drivenKm / scaleMax), h), cornerRadius = r)
        drawLine(Color.White.copy(alpha = 0.8f), Offset(limitX, -2f), Offset(limitX, h + 2f), strokeWidth = 2f)
    }
    Row(Modifier.fillMaxWidth().padding(top = 3.dp)) {
        Text("0", color = Muted, fontSize = 9.sp, modifier = Modifier.weight(1f))
        Row(Modifier.weight(2f), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(RoundedCornerShape(2.dp)).background(Gold))
            Text(" 현재   ", color = Muted, fontSize = 9.sp)
            Box(Modifier.size(7.dp).clip(RoundedCornerShape(2.dp)).background(Gold.copy(alpha = 0.28f)))
            Text(" 만료 예상", color = Muted, fontSize = 9.sp)
        }
        Text("약정 100%", color = if (p.overageKm > 0) Red else Muted, fontSize = 9.sp)
    }
}

@Composable
private fun LeaseGuide(p: LeaseProjection, fee: Int?, onEdit: () -> Unit) {
    val (label, color) = when (p.guideLevel) {
        LeaseProjection.GuideLevel.ON_TRACK -> "여유 있음" to Green
        LeaseProjection.GuideLevel.WATCH -> "주의" to Orange
        LeaseProjection.GuideLevel.OVER -> "초과 예상" to Orange
        LeaseProjection.GuideLevel.EXCEEDED -> "약정 초과" to Red
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("약정 대응", color = TextMain, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f))
        Text(label, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
    Spacer(Modifier.height(6.dp))
    if (p.guideLevel != LeaseProjection.GuideLevel.ON_TRACK) {
        val daily = p.targetDailyKm
        val monthly = p.targetMonthlyKm
        if (daily != null && monthly != null) {
            Text("앞으로 하루 ${grouped(daily)}km, 월 ${grouped(monthly)}km로 달리면 약정 안에 들어와요.",
                color = TextMain, fontSize = 12.sp, lineHeight = 17.sp)
        }
        p.monthlyReductionKm?.let {
            Text("지금보다 한 달에 약 ${grouped(it)}km 줄이면 돼요.", color = TextMain.copy(alpha = 0.75f),
                fontSize = 11.5.sp)
        }
        val cost = fee?.let { p.estimatedOverFeeWon(it) }
        if (cost != null) {
            Text("예상 초과 비용 약 ${grouped(cost)}원", color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        } else if (fee == null) {
            Text("km당 초과 요금을 입력하면 예상 비용을 볼 수 있어요. (차고 → 차량 정보 수정)",
                color = Muted, fontSize = 11.sp, modifier = Modifier.clickable { onEdit() })
        }
        Spacer(Modifier.height(4.dp))
    }
    p.guideSteps(hasFee = fee != null).forEach { step ->
        Row(Modifier.padding(top = 2.dp)) {
            Text("·  ", color = Muted, fontSize = 11.sp)
            Text(step, color = Muted, fontSize = 11.sp, lineHeight = 15.sp)
        }
    }
}
