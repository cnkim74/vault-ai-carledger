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
    onEdit: (Vehicle) -> Unit = {},
) {
    val premium = com.cnkim74.wheelet.data.Billing.isPremium
    // 두 번째 차량부터 프리미엄 (iOS와 같은 기준)
    val addLocked = !premium && vehicles.isNotEmpty()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text("차고", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("차량을 눌러 전환해요.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(14.dp))

        vehicles.forEach { v ->
            VehicleCard(v, selected = v.id == selectedId, onClick = { onSelect(v) }, onEdit = { onEdit(v) })
            Spacer(Modifier.height(10.dp))
        }

        Spacer(Modifier.height(4.dp))
        Row(
            Modifier.fillMaxWidth().height(50.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, Gold, RoundedCornerShape(14.dp))
                .clickable { if (addLocked) onPremium() else onAddNew() },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (addLocked) "👑 차량 추가 (프리미엄)" else "+ 차량 추가",
                color = Gold, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            )
        }

        Spacer(Modifier.height(18.dp))
        PremiumCard(onClick = onPremium)

        Spacer(Modifier.height(18.dp))
        com.cnkim74.wheelet.ui.tesla.TeslaCard(vehicleId = selectedId, onReload = onReload, onPremium = onPremium)
        Spacer(Modifier.height(18.dp))
        Text("기록 보관 안내", color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            "기록은 서버에 저장되고 이 기기의 익명 계정에 연결돼 있어요. 앱을 지웠다 다시 설치하면 " +
                "Google Play 서비스에 보관된 연결 정보로 같은 계정을 다시 찾아요. 기기를 초기화하거나 " +
                "Google Play 서비스 데이터를 지우면 연결을 되찾지 못할 수 있어요.",
            color = Muted, fontSize = 11.sp, lineHeight = 16.sp,
        )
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
                if (premium) "차량 여러 대와 테슬라 연동을 쓸 수 있어요." else "차량 여러 대 · 테슬라 충전 이력 가져오기",
                color = Muted, fontSize = 11.sp,
            )
        }
        if (!premium) Text("›", color = Gold, fontSize = 18.sp)
    }
}

@Composable
private fun VehicleCard(v: Vehicle, selected: Boolean, onClick: () -> Unit, onEdit: () -> Unit) {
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
                listOfNotNull(
                    v.fuelType, "${grouped(v.odometerKm)} km",
                    com.cnkim74.wheelet.data.ownershipLabel(v.ownership),
                ).joinToString(" · "),
                color = Muted, fontSize = 11.sp,
            )
            if (v.isContract && (v.leaseLimitKm ?: 0) > 0) {
                Text(
                    "약정 ${grouped(v.leaseLimitKm ?: 0)} km" +
                        (v.leaseOverFeeWon?.let { " · 초과 km당 ${grouped(it)}원" } ?: "") +
                        (v.contractEnd?.let { " · ${it.take(10)} 만료" } ?: ""),
                    color = Muted, fontSize = 11.sp,
                )
            }
        }
        Text(
            "수정", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable { onEdit() }
                .padding(horizontal = 10.dp, vertical = 5.dp),
        )
        Spacer(Modifier.width(4.dp))
        if (selected) {
            Text(
                "선택됨", color = Ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Gold)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}
