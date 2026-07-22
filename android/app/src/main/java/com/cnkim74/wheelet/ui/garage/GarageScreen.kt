package com.cnkim74.wheelet.ui.garage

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
import androidx.compose.foundation.layout.width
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
import com.cnkim74.wheelet.data.Vehicle
import com.cnkim74.wheelet.ui.common.grouped
import com.cnkim74.wheelet.ui.theme.CardBg
import com.cnkim74.wheelet.ui.theme.CardBorder
import com.cnkim74.wheelet.ui.theme.Gold
import com.cnkim74.wheelet.ui.theme.Ink
import com.cnkim74.wheelet.ui.theme.Muted
import com.cnkim74.wheelet.ui.theme.TextMain

@Composable
fun GarageScreen(
    vehicles: List<Vehicle>,
    selectedId: String?,
    onSelect: (Vehicle) -> Unit,
    onAddNew: () -> Unit,
    onReload: () -> Unit,
    onPremium: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text("차고", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("차량을 눌러 전환해요.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(14.dp))

        vehicles.forEach { v ->
            VehicleCard(v, selected = v.id == selectedId, onClick = { onSelect(v) })
            Spacer(Modifier.height(10.dp))
        }

        Spacer(Modifier.height(4.dp))
        Row(
            Modifier.fillMaxWidth().height(50.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, Gold, RoundedCornerShape(14.dp))
                .clickable { onAddNew() },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("+ 차량 추가", color = Gold, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(18.dp))
        PremiumCard(onClick = onPremium)

        Spacer(Modifier.height(18.dp))
        com.cnkim74.wheelet.ui.tesla.TeslaCard(vehicleId = selectedId, onReload = onReload)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun PremiumCard(onClick: () -> Unit) {
    val premium = com.cnkim74.wheelet.data.Billing.isPremium
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardBg)
            .border(1.dp, Gold, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("👑", fontSize = 20.sp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (premium) "프리미엄 이용 중" else "프리미엄",
                color = Gold, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            )
            Text(
                if (premium) "모든 자동화 기능이 열려 있어요." else "AI 자동입력 · 자동 연동 · 리포트",
                color = Muted, fontSize = 11.sp,
            )
        }
        if (!premium) Text("›", color = Gold, fontSize = 18.sp)
    }
}

@Composable
private fun VehicleCard(v: Vehicle, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardBg)
            .border(if (selected) 2.dp else 1.dp, if (selected) Gold else CardBorder, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(v.name, color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(
                listOfNotNull(v.fuelType, "${grouped(v.odometerKm)} km").joinToString(" · "),
                color = Muted, fontSize = 11.sp,
            )
        }
        if (selected) {
            Text(
                "선택됨", color = Ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Gold)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}
