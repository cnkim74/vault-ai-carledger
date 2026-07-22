package com.cnkim74.wheelet.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
fun StatsScreen(records: List<VaultRecord>) {
    val ym = YearMonth.now().toString()   // "2026-07"
    val thisMonth = records.filter { it.occurredAt.startsWith(ym) }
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

        // 이번 달 지출 (큰 카드)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CardBg)
                .border(1.dp, CardBorder, RoundedCornerShape(18.dp)).padding(18.dp)
        ) {
            Text("이번 달 지출", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            Text("₩${grouped(monthTotal)}", color = TextMain, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("${thisMonth.size}건 · 전체 누적 ₩${grouped(allTotal)}", color = Muted, fontSize = 11.sp)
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
