package com.cnkim74.wheelet.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cnkim74.wheelet.data.VaultRecord
import com.cnkim74.wheelet.ui.common.grouped
import com.cnkim74.wheelet.ui.common.kindLabel
import com.cnkim74.wheelet.ui.theme.CardBg
import com.cnkim74.wheelet.ui.theme.CardBorder
import com.cnkim74.wheelet.ui.theme.Gold
import com.cnkim74.wheelet.ui.theme.Muted
import com.cnkim74.wheelet.ui.theme.TextMain
import java.time.YearMonth

@Composable
fun StatsScreen(
    records: List<VaultRecord>,
    failed: Boolean = false,
    onRetry: () -> Unit = {},
    onOpenRecap: () -> Unit = {},
) {
    // 서버 시각은 UTC라 문자열 앞부분으로 달을 고르면 월초·월말 9시간이 어긋난다 → 기기 시간대로 비교
    val ym = YearMonth.now()
    val thisMonth = records.filter { r -> r.occurredLocal?.let { YearMonth.from(it) == ym } == true }
    val monthTotal = thisMonth.mapNotNull { it.amountWon }.sum()
    val allTotal = records.mapNotNull { it.amountWon }.sum()

    // 종류별 지출 합계 (전체)
    val byKind = records
        .filter { it.amountWon != null }
        .groupBy { it.kind }
        .mapValues { e -> e.value.sumOf { it.amountWon ?: 0 } }
        .toList()
        .sortedByDescending { it.second }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text("통계", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))

        if (failed) {
            com.cnkim74.wheelet.ui.common.LoadFailedBanner("기록을 불러오지 못해 지출을 계산할 수 없어요.", onRetry)
            Spacer(Modifier.height(14.dp))
        }

        // 이번 달 지출 (큰 카드)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardBg)
                .border(1.dp, CardBorder, RoundedCornerShape(18.dp)).padding(18.dp)
        ) {
            Text("${ym.monthValue}월 지출", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            Text(if (failed && records.isEmpty()) "—" else "₩${grouped(monthTotal)}",
                color = TextMain, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("${thisMonth.size}건 · 불러온 기록 누적 ₩${grouped(allTotal)}", color = Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(12.dp))

        // 연간 결산 진입 (상시)
        val recapYear = com.cnkim74.wheelet.data.YearRecap.featuredYear()
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBg)
                .border(1.dp, Gold.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .clickable { onOpenRecap() }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("$recapYear 내 차 결산", color = Gold, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("한 해 지출·주행·충전을 카드 한 장으로", color = Muted, fontSize = 11.sp)
            }
            Text("›", color = Gold, fontSize = 20.sp)
        }
        Spacer(Modifier.height(18.dp))

        Text("종류별 지출", color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        if (byKind.isEmpty()) {
            Text("지출 기록이 아직 없어요", color = Muted, fontSize = 12.sp)
        } else {
            val max = byKind.first().second.coerceAtLeast(1)
            byKind.forEach { (kind, sum) ->
                KindBar(kindLabel(kind), sum, sum.toFloat() / max)
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun KindBar(label: String, won: Int, fraction: Float) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextMain, fontSize = 13.sp)
            Text("₩${grouped(won)}", color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(6.dp))
        // 막대
        Row(
            Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(CardBg)
        ) {
            Spacer(
                Modifier.fillMaxWidth(fraction.coerceIn(0.02f, 1f)).height(8.dp)
                    .clip(RoundedCornerShape(4.dp)).background(Gold)
            )
        }
    }
}
